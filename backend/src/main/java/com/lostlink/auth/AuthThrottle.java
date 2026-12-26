package com.lostlink.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;

final class AuthThrottle extends OncePerRequestFilter {
    private final Map<String,Integer> requests = new HashMap<>();
    private long minute;

    synchronized boolean allow(String address, String route, long now) {
        if (minute != now) {
            minute = now;
            requests.clear();
        }
        String key = address + "|" + route;
        if (requests.size() >= 10000 && !requests.containsKey(key)) return false;
        int limit = route.endsWith("/refresh") ? 60 : 12;
        return requests.merge(key, 1, Integer::sum) <= limit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if ("POST".equals(request.getMethod()) && path.startsWith("/api/v1/auth/")
                && !allow(request.getRemoteAddr(), path, System.currentTimeMillis() / 60000)) {
            response.setHeader("Retry-After", "60");
            response.setStatus(429);
            return;
        }
        chain.doFilter(request, response);
    }
}
