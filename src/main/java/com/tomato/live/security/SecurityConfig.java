package com.tomato.live.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final ObjectMapper objectMapper;
    private final boolean evalPublicEnabled;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          RateLimitFilter rateLimitFilter,
                          ObjectMapper objectMapper,
                          @Value("${app.eval.public-enabled:true}") boolean evalPublicEnabled) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.objectMapper = objectMapper;
        this.evalPublicEnabled = evalPublicEnabled;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, authEx) ->
                    writeJsonError(res, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication token is missing or invalid", req.getRequestURI()))
                .accessDeniedHandler((req, res, accessEx) ->
                    writeJsonError(res, HttpStatus.FORBIDDEN, "FORBIDDEN", "Insufficient role permissions for this resource", req.getRequestURI()))
            )
            .authorizeHttpRequests(auth -> {
                auth.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll();
                auth.requestMatchers(
                        "/api/auth/**",
                        "/api/payments/webhook",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/v3/api-docs/**",
                        "/actuator/health",
                        "/h2-console/**"
                ).permitAll();
                auth.requestMatchers(HttpMethod.GET, "/api/restaurants", "/api/restaurants/*/menu", "/api/dishes/top").permitAll();

                if (evalPublicEnabled) {
                    auth.requestMatchers("/api/eval/**").permitAll();
                } else {
                    auth.requestMatchers("/api/eval/**").hasRole("ADMIN");
                }

                auth.requestMatchers(HttpMethod.POST, "/api/restaurants/*/menu").hasAnyRole("RESTAURANT", "ADMIN")
                    .requestMatchers("/api/admin/**").hasRole("ADMIN")
                    .requestMatchers("/api/profile/**").authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/orders").hasAnyRole("CUSTOMER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/orders/*/status").hasAnyRole("CUSTOMER", "RESTAURANT", "RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/orders/**").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/riders/*").hasAnyRole("RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/riders/*/location").hasAnyRole("RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/riders/*/offers").hasAnyRole("RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/riders/*/offers/*/accept").hasAnyRole("RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/riders/*/offers/*/reject").hasAnyRole("RIDER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/support/ask").hasAnyRole("CUSTOMER", "RESTAURANT", "RIDER", "ADMIN")
                    .anyRequest().authenticated();
            })
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Content-Type", "Authorization"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    private void writeJsonError(HttpServletResponse response,
                                HttpStatus status,
                                String code,
                                String message,
                                String path) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("code", code);
        body.put("message", message);
        body.put("path", path);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
