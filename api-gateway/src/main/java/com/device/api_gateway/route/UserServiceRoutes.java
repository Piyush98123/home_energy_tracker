package com.device.api_gateway.route;

import org.springframework.cloud.gateway.server.mvc.filter.CircuitBreakerFilterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import java.net.URI;

import static org.springframework.cloud.gateway.server.mvc.filter.FilterFunctions.setPath;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;

@Configuration
public class UserServiceRoutes {

    @Value("${services.user.url:http://localhost:8080}")
    private String userServiceUrl;

    @Bean
    public RouterFunction<ServerResponse> userRoutes(){
        return route("user-service").route(RequestPredicates.path("/api/v1/user/**"),http())
                .before(uri(userServiceUrl))
                .filter(CircuitBreakerFilterFunctions.circuitBreaker(
                        "userServiceCircuitBreaker",
                        URI.create("forward:/userFallbackRoute")
                        ))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> userFallbackRoute(){
        return route("userFallbackRoute").route(RequestPredicates.path("/userFallbackRoute"),
                request -> ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).body("User service is down"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> userServiceApiDocsRoute(){
        return GatewayRouterFunctions.route("user-service-api-docs")
                .route(RequestPredicates.path("/docs/user-service/v3/api-docs"), http())
                .before(uri(userServiceUrl))
                .filter(setPath("/v3/api-docs")).build();
    }
}
