package com.tomato.live.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI tomatoLiveOpenApi() {
        final String schemeName = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("Tomato Live — Smart Food Delivery & Real-Time Tracking API")
                        .version("1.1.0")
                        .description("""
                                Production-grade REST & Server-Sent Events (SSE) API for **Tomato Live**.
                                
                                ### Key Capabilities
                                - **JWT Authentication & RBAC**: Customer, Restaurant, Rider, and Admin roles.
                                - **Idempotent Order Engine**: `Idempotency-Key` deduplication and strict order state machine (`PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED` + pre-pickup cancellation).
                                - **Spatial Rider Management & Async Dispatch**: Redis GEO proximity search, 5s location pings, 60s offline detection, 30s offer timeouts, and pessimistic-lock assignment.
                                - **HMAC-SHA256 Payment Webhooks**: Constant-time `X-Signature` verification and event-ID replay protection.
                                - **Live SSE Tracking & Grounded AI Support**: Real-time rider GPS + Haversine ETA stream and DB-grounded delay classification.
                                """)
                        .contact(new Contact()
                                .name("Tomato Live Engineering")
                                .url("https://github.com/Shikshita999/tomato-live-backend"))
                        .license(new License().name("MIT License").url("https://opensource.org/licenses/MIT")))
                .externalDocs(new ExternalDocumentation()
                        .description("GitHub Repository & Architecture Docs")
                        .url("https://github.com/Shikshita999/tomato-live-backend"))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local Backend Server")
                ))
                .tags(List.of(
                        new Tag().name("Authentication").description("Registration, JWT login, and current identity"),
                        new Tag().name("Catalog").description("Restaurant discovery and menu management"),
                        new Tag().name("Orders").description("Idempotent order placement, state machine transitions, and history"),
                        new Tag().name("Riders").description("5-second GPS pings, active offers, and atomic offer acceptance"),
                        new Tag().name("Live Tracking").description("Real-time Server-Sent Events (SSE) tracking and ETA"),
                        new Tag().name("Payments").description("HMAC-SHA256 signed payment webhook ingestion"),
                        new Tag().name("AI Support").description("Grounded order status and delay-reason assistant"),
                        new Tag().name("Profile").description("Authenticated user profile and coordinates"),
                        new Tag().name("Admin").description("Platform-wide operations overview and fleet monitoring"),
                        new Tag().name("Evaluation Simulator").description("Test actor seeding and DB invariant auditing")
                ))
                .addSecurityItem(new SecurityRequirement().addList(schemeName))
                .components(new Components()
                        .addSecuritySchemes(schemeName, new SecurityScheme()
                                .name(schemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Paste JWT token obtained from /api/auth/login or /api/auth/register")));
    }
}
