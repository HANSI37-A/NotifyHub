package com.notifyhub.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.notifyhub.ratelimit.RateLimitFilter;
import com.notifyhub.ratelimit.RedisTokenBucket;
import com.notifyhub.security.AdminTokenFilter;
import com.notifyhub.security.ApiKeyAuthFilter;
import com.notifyhub.security.JsonAuthEntryPoint;
import com.notifyhub.tenant.TenantService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   TenantService tenantService,
                                                   NotifyHubProperties properties,
                                                   RateLimitProperties rateLimitProperties,
                                                   RedisTokenBucket tokenBucket,
                                                   ObjectMapper objectMapper,
                                                   JsonAuthEntryPoint entryPoint) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html", "/error").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/v1/**").hasRole("TENANT")
                        .anyRequest().denyAll())
                .addFilterBefore(new ApiKeyAuthFilter(tenantService), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new AdminTokenFilter(properties), UsernamePasswordAuthenticationFilter.class)
                // Must come after the API-key filter: it needs to know which tenant is calling.
                .addFilterAfter(new RateLimitFilter(tokenBucket, rateLimitProperties, objectMapper),
                        ApiKeyAuthFilter.class);
        return http.build();
    }

    /** We never log users in with passwords; this stops Spring creating a default user. */
    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Password login is not supported");
        };
    }
}
