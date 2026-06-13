package com.tainted.bff.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * Bearer 토큰 검증 공통 로직. Gateway {@link AuthGlobalFilter}(라우트용)와
 * {@link AuthWebFilter}(합성 컨트롤러 경로 포함 전 요청용)가 공유한다.
 *
 * <p>공개 접두사 {@code /api/v1/auth/} 는 검증을 건너뛰고, 검증 성공 시 {@code X-User-Id}
 * 헤더를 부착해 다음 핸들러로 전달, 실패/누락 시 401 problem+json 으로 응답한다.
 * 추적 헤더(traceparent 등)는 절대 부착하지 않는다.</p>
 */
final class BearerAuthSupport {

    private static final String PUBLIC_PREFIX = "/api/v1/auth/";
    private static final String BEARER = "Bearer ";

    private final TokenVerifier tokenVerifier;

    BearerAuthSupport(TokenVerifier tokenVerifier) {
        this.tokenVerifier = tokenVerifier;
    }

    Mono<Void> authorize(ServerWebExchange exchange,
                         Function<ServerWebExchange, Mono<Void>> next) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith(PUBLIC_PREFIX)) {
            return next.apply(exchange);
        }
        String token = extractBearer(exchange.getRequest());
        if (token == null) {
            return unauthorized(exchange, "missing bearer token");
        }
        return tokenVerifier.verify(token).flatMap(result -> {
            if (!result.active()) {
                return unauthorized(exchange, "invalid or expired token");
            }
            ServerWebExchange mutated = exchange.mutate()
                    .request(r -> r.header("X-User-Id", result.userId()))
                    .build();
            return next.apply(mutated);
        });
    }

    private String extractBearer(ServerHttpRequest request) {
        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER)) {
            return null;
        }
        String token = header.substring(BEARER.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String detail) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        pd.setTitle("Unauthorized");
        pd.setDetail(detail);
        String body = "{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,\"detail\":\""
                + detail + "\"}";
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders()
                .setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return exchange.getResponse()
                .writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
    }
}
