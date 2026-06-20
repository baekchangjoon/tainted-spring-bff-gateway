package com.tainted.bff.auth;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link BearerAuthSupport} 의 헤더 파싱 분기를 {@link AuthGlobalFilter} 를 통해 검증한다.
 * - 비-Bearer 스킴 헤더 → 토큰 누락 취급(401)
 * - "Bearer " 뒤 공백만 → 빈 토큰 취급(401) + problem+json 콘텐츠 타입
 */
class BearerAuthSupportEdgeCasesTest {

    private final TokenVerifier good = token ->
            Mono.just(new VerificationResult(true, "user-1", "kakao"));

    @Test
    void nonBearerSchemeHeaderTreatedAsMissingToken() {
        AuthGlobalFilter filter = new AuthGlobalFilter(token -> {
            throw new AssertionError("must not verify when scheme is not Bearer");
        });
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Basic abcdef"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void bearerWithWhitespaceOnlyTokenTreatedAsMissing() {
        AuthGlobalFilter filter = new AuthGlobalFilter(good);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer    "));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON,
                exchange.getResponse().getHeaders().getContentType());
    }

    @Test
    void unauthorizedResponseUsesProblemJsonContentType() {
        AuthGlobalFilter filter = new AuthGlobalFilter(good);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/community/posts"));

        StepVerifier.create(filter.filter(exchange, e -> Mono.empty()))
                .verifyComplete();
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON,
                exchange.getResponse().getHeaders().getContentType());
    }
}
