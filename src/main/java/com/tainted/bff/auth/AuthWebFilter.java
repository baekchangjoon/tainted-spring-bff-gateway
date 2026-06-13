package com.tainted.bff.auth;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * 전 요청에 적용되는 WebFlux 인증 필터. 합성 @RestController 엔드포인트
 * (예: {@code GET /api/v1/diaries/{id}}, {@code /api/v1/me/mood-trends})를 보호한다.
 *
 * <p>이들 경로는 Gateway 라우트가 아니므로 {@link AuthGlobalFilter}(GlobalFilter)가 실행되지 않는다.
 * WebFilter 는 디스패치/라우팅 핸들러보다 앞서 실행되어 컨트롤러 경로도 일관되게 보호한다.
 * 공개 접두사 {@code /api/v1/auth/} 는 통과시킨다. 검증 로직은 {@link BearerAuthSupport} 로 공유한다.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuthWebFilter implements WebFilter {

    private static final String API_PREFIX = "/api/v1/";

    private final BearerAuthSupport support;

    public AuthWebFilter(TokenVerifier tokenVerifier) {
        this.support = new BearerAuthSupport(tokenVerifier);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // API 표면(/api/v1/**)만 보호한다. actuator/health 등 인프라 경로는 통과시킨다
        // (헬스체크가 401 로 막히면 readiness 가 실패하므로). 공개 /api/v1/auth/ 는
        // BearerAuthSupport 가 내부에서 다시 건너뛴다.
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith(API_PREFIX)) {
            return chain.filter(exchange);
        }
        return support.authorize(exchange, chain::filter);
    }
}
