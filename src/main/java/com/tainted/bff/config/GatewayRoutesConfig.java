package com.tainted.bff.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder,
                               @Value("${services.authuser.url}") String authUserUrl,
                               @Value("${services.community.url}") String communityUrl,
                               @Value("${services.counseling.url}") String counselingUrl,
                               @Value("${services.diary.url}") String diaryUrl) {
        return builder.routes()
                // 공개 라우트: 로그인/게스트. auth 는 AuthGlobalFilter 의 PUBLIC 접두사.
                // /api/v1/auth/** -> auth-user 동일 경로 그대로 전달.
                .route("auth", r -> r.path("/api/v1/auth/**")
                        .uri(authUserUrl))
                // community 패스스루: 외부 /api/v1/community/** -> 내부 /internal/...
                // 단순/명시적 매핑: /api/v1/community/(rest) -> /internal/(rest)
                .route("community", r -> r.path("/api/v1/community/**")
                        .filters(f -> f.rewritePath(
                                "/api/v1/community/(?<seg>.*)", "/internal/${seg}"))
                        .uri(communityUrl))
                // counseling 패스스루: /api/v1/counseling/** -> /internal/counseling/**
                .route("counseling", r -> r.path("/api/v1/counseling/**")
                        .filters(f -> f.rewritePath(
                                "/api/v1/counseling/(?<seg>.*)", "/internal/counseling/${seg}"))
                        .uri(counselingUrl))
                // diary 목록/생성만 라우트(경로에 id 없음). {id} GET 은 CompositeController 가 처리.
                // 정확히 /api/v1/diaries 만 매칭(하위 세그먼트 제외) → 합성 경로와 비충돌.
                .route("diary-list-create", r -> r.path("/api/v1/diaries")
                        .filters(f -> f.rewritePath(
                                "/api/v1/diaries", "/internal/diaries"))
                        .uri(diaryUrl))
                .build();
    }
}
