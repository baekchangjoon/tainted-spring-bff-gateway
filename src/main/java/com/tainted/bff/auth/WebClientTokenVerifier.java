package com.tainted.bff.auth;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

@Component
public class WebClientTokenVerifier implements TokenVerifier {

    private final WebClient authUserWebClient;

    public WebClientTokenVerifier(WebClient authUserWebClient) {
        this.authUserWebClient = authUserWebClient;
    }

    @Override
    public Mono<VerificationResult> verify(String token) {
        if (token == null || token.isBlank()) {
            return Mono.just(VerificationResult.inactive());
        }
        return authUserWebClient.post()
                .uri("/internal/auth/verify")
                .bodyValue(Map.of("token", token))
                .retrieve()
                .bodyToMono(VerificationResult.class)
                // 다운스트림 오류(비2xx/네트워크)는 비활성으로 처리 → 401 로 귀결.
                .onErrorReturn(VerificationResult.inactive())
                .defaultIfEmpty(VerificationResult.inactive());
    }
}
