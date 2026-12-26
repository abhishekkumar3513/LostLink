package com.lostlink.operations;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE+10)
class RequestLog extends OncePerRequestFilter {
    private static final Logger log=LoggerFactory.getLogger(RequestLog.class);

    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,
                                             FilterChain chain) throws ServletException,IOException {
        String id=UUID.randomUUID().toString();
        response.setHeader("X-Request-Id",id);
        long start=System.nanoTime();
        try (var ignored=MDC.putCloseable("requestId",id)) {
            boolean failed=true;
            try {
                chain.doFilter(request,response);
                failed=false;
            } finally {
                int status=failed?500:response.getStatus();
                var route=request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                if (status>=400 || request.getRequestURI().startsWith("/api/")) {
                    (status>=500?log.atError():status>=400?log.atWarn():log.atInfo())
                            .addKeyValue("route",route==null?"unmapped":route.toString())
                            .addKeyValue("status",status)
                            .addKeyValue("durationMs",(System.nanoTime()-start)/1000000)
                            .log("HTTP request");
                }
            }
        }
    }
}
