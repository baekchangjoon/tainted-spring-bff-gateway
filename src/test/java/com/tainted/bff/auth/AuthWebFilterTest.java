package com.tainted.bff.auth;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AuthWebFilter} 단위 검증: /api/v1/** 보호 + 인프라(actuator) 통과 분기.
 */
class AuthWebFilterTest {

    private final TokenVerifier good = token ->
            Mono.just(new VerificationResult(true, "user-1", "kakao"));
    private final TokenVerifier bad = token ->
            Mono.just(VerificationResult.inactive());

    private WebFilterChain capturing(AtomicReference<ServerWebExchange> captured) {
        return exchange -> {
            captured.set(exchange);
            return Mono.empty();
        };
    }

    @Test
    void nonApiPathBypassesVerificationEntirely() {
        AuthWebFilter filter = new AuthWebFilter(token -> {
            throw new AssertionError("infra path must not verify");
        });
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health"));

        StepVerifier.create(filter.filter(exchange, capturing(captured)))
                .verifyComplete();
        assertNotNull(captured.get(), "actuator path forwarded without auth");
    }

    @Test
    void apiPathWithValidTokenForwardsWithUserIdHeader() {
        AuthWebFilter filter = new AuthWebFilter(good);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/diaries/d1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer good"));

        StepVerifier.create(filter.filter(exchange, capturing(captured)))
                .verifyComplete();
        assertEquals("user-1",
                captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void apiPathWithMissingTokenRejectedWith401() {
        AuthWebFilter filter = new AuthWebFilter(good);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/diaries/d1"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void apiPathWithInactiveTokenRejectedWith401() {
        AuthWebFilter filter = new AuthWebFilter(bad);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/me/mood-trends")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void publicAuthApiPathBypassesVerification() {
        AuthWebFilter filter = new AuthWebFilter(token -> {
            throw new AssertionError("public auth path must not verify");
        });
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login"));

        StepVerifier.create(filter.filter(exchange, capturing(captured)))
                .verifyComplete();
        assertNotNull(captured.get(), "public /api/v1/auth/ path forwarded");
    }
}
