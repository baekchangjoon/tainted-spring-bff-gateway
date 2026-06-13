package com.tainted.bff.auth;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AuthGatewayFilterTest {

    private final TokenVerifier good = token ->
            Mono.just(new VerificationResult(true, "user-1", "kakao"));
    private final TokenVerifier bad = token ->
            Mono.just(VerificationResult.inactive());

    private GatewayFilterChain capturing(AtomicReference<ServerWebExchange> captured) {
        return exchange -> {
            captured.set(exchange);
            return Mono.empty();
        };
    }

    @Test
    void publicAuthPathBypassesVerification() {
        AuthGlobalFilter filter = new AuthGlobalFilter(token -> {
            throw new AssertionError("public path must not verify");
        });
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login"));

        StepVerifier.create(filter.filter(exchange, capturing(captured)))
                .verifyComplete();
        assertNotNull(captured.get(), "public path forwarded");
    }

    @Test
    void validTokenForwardsWithUserIdHeader() {
        AuthGlobalFilter filter = new AuthGlobalFilter(good);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer good"));

        StepVerifier.create(filter.filter(exchange, capturing(captured)))
                .verifyComplete();
        assertEquals("user-1",
                captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void inactiveTokenRejectedWith401() {
        AuthGlobalFilter filter = new AuthGlobalFilter(bad);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void missingTokenRejectedWith401() {
        AuthGlobalFilter filter = new AuthGlobalFilter(good);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }
}
