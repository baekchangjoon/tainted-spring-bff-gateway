package com.tainted.bff.auth;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Gateway 라우트(패스스루)용 인증 필터. 라우트가 매칭된 요청에만 적용된다.
 *
 * <p>합성 @RestController 경로는 Gateway 라우트가 아니어서 GlobalFilter 가 호출되지 않으므로,
 * 그쪽은 {@link AuthWebFilter} 가 보호한다. 검증 로직은 {@link BearerAuthSupport} 로 공유한다.</p>
 */
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private final BearerAuthSupport support;

    public AuthGlobalFilter(TokenVerifier tokenVerifier) {
        this.support = new BearerAuthSupport(tokenVerifier);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return support.authorize(exchange, chain::filter);
    }

    @Override
    public int getOrder() {
        // 라우팅 필터보다 먼저 실행되도록 높은 우선순위(낮은 값).
        return -1;
    }
}
