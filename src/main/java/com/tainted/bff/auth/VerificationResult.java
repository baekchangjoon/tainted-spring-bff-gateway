package com.tainted.bff.auth;

/** auth-user introspection 응답 매핑. active=false 면 userId/socialProvider 는 null. */
public record VerificationResult(boolean active, String userId, String socialProvider) {

    public static VerificationResult inactive() {
        return new VerificationResult(false, null, null);
    }
}
