package com.lostlink.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableScheduling
class SecurityConfig {
    @Bean
    BCryptPasswordEncoder passwords() { return new BCryptPasswordEncoder(12); }

    @Bean
    SecretKey signingKey(@Value("${lostlink.secret}") String hex) {
        byte[] key = HexFormat.of().parseHex(hex);
        if (key.length < 32) throw new IllegalArgumentException("JWT_SECRET needs 32 random bytes in hex");
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder encoder(SecretKey key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("lostlink"));
        return decoder;
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, Accounts accounts, TokenStore tokens,
                              @Value("${lostlink.origins}") List<String> origins,
                              @Value("${METRICS_SECRET:}") String metricsKey,
                              @Value("${WORKER_SECRET:}") String workerKey,
                              @Value("${lostlink.secure}") boolean secure) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "PATCH", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN", "Idempotency-Key"));
        cors.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookieCustomizer(cookie -> cookie.httpOnly(true).sameSite("Strict").secure(secure).path("/"));

        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .cors(c -> c.configurationSource(source))
                .csrf(c -> c.csrfTokenRepository(csrf))
                .addFilterBefore(new AuthThrottle(), CsrfFilter.class)
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus").access((auth,ctx) -> {
                            String supplied = ctx.getRequest().getHeader("Authorization");
                            return new org.springframework.security.authorization.AuthorizationDecision(
                                    !metricsKey.isBlank() && supplied != null && java.security.MessageDigest.isEqual(
                                    ("Metrics "+metricsKey).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                    supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                        })
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/internal/jobs/*").access((auth,ctx) -> {
                            String supplied = ctx.getRequest().getHeader("X-Worker-Key");
                            return new org.springframework.security.authorization.AuthorizationDecision(
                                    !workerKey.isBlank() && supplied != null && java.security.MessageDigest.isEqual(
                                    workerKey.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                    supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                        })
                        // WebSocket transport only. SocketConfig authenticates STOMP CONNECT before any subscription.
                        .requestMatchers(HttpMethod.GET, "/ws", "/api/v1/status", "/api/v1/auth/csrf",
                                "/swagger-ui/**",
                                "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/verify", "/api/v1/auth/resend", "/api/v1/auth/refresh",
                                "/api/v1/auth/logout", "/api/v1/auth/password/forgot",
                                "/api/v1/auth/password/reset").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("PLATFORM_ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                    UUID id = UUID.fromString(jwt.getSubject());
                    UUID family = UUID.fromString(jwt.getClaimAsString("sid"));
                    if (!tokens.active(id, family)) throw new InvalidBearerTokenException("Inactive session");
                    var account = accounts.active(id).orElseThrow(() -> new InvalidBearerTokenException("Inactive account"));
                    var authorities = account.roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
                    return new JwtAuthenticationToken(jwt, authorities);
                }))).build();
    }
}
