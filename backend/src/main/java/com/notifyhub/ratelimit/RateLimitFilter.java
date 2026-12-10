package com.notifyhub.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.notifyhub.common.ApiError;
import com.notifyhub.config.RateLimitProperties;
import com.notifyhub.security.TenantPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limits each authenticated tenant. Runs right after the API-key filter, so the tenant is known. */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RedisTokenBucket bucket;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RedisTokenBucket bucket, RateLimitProperties properties, ObjectMapper objectMapper) {
        this.bucket = bucket;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || !request.getRequestURI().startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof TenantPrincipal tenant) {
            RedisTokenBucket.Result result = bucket.tryConsume(
                    "ratelimit:" + tenant.tenantId(), properties.capacity(), properties.refillPerSecond());
            response.setHeader("X-RateLimit-Limit", String.valueOf(properties.capacity()));
            if (!result.allowed()) {
                long retryAfterSeconds = Math.max(1, (result.retryAfterMillis() + 999) / 1000);
                response.setStatus(429);
                response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(),
                        new ApiError("RATE_LIMITED",
                                "Too many requests. Retry after " + retryAfterSeconds + " seconds.",
                                null, Instant.now(), request.getRequestURI()));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
