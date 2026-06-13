package com.tainted.bff.auth;

import reactor.core.publisher.Mono;

/** Bearer 토큰을 auth-user 에 위임 검증. 호출 실패/비활성은 inactive 로 귀결. */
public interface TokenVerifier {
    Mono<VerificationResult> verify(String token);
}
