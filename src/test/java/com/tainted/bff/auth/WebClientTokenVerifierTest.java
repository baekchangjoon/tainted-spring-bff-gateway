package com.tainted.bff.auth;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/**
 * {@link WebClientTokenVerifier} 를 WireMock 다운스트림 대상으로 단위 검증한다.
 * active true/false 매핑, 빈 토큰 단락, 다운스트림 오류/빈 응답의 inactive 폴백을 모두 커버.
 */
class WebClientTokenVerifierTest {

    private WireMockServer wireMock;
    private WebClientTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        WebClient client = WebClient.builder()
                .baseUrl("http://localhost:" + wireMock.port())
                .build();
        verifier = new WebClientTokenVerifier(client);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void activeTokenMapsToActiveResult() {
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .willReturn(okJson(
                        "{\"active\":true,\"userId\":\"user-1\",\"socialProvider\":\"kakao\"}")));

        StepVerifier.create(verifier.verify("good"))
                .assertNext(r -> {
                    org.junit.jupiter.api.Assertions.assertTrue(r.active());
                    org.junit.jupiter.api.Assertions.assertEquals("user-1", r.userId());
                    org.junit.jupiter.api.Assertions.assertEquals("kakao", r.socialProvider());
                })
                .verifyComplete();
    }

    @Test
    void inactiveTokenMapsToInactiveResult() {
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .willReturn(okJson(
                        "{\"active\":false,\"userId\":null,\"socialProvider\":null}")));

        StepVerifier.create(verifier.verify("bad"))
                .assertNext(r -> org.junit.jupiter.api.Assertions.assertFalse(r.active()))
                .verifyComplete();
    }

    @Test
    void blankTokenShortCircuitsToInactiveWithoutCallingDownstream() {
        StepVerifier.create(verifier.verify("   "))
                .assertNext(r -> org.junit.jupiter.api.Assertions.assertFalse(r.active()))
                .verifyComplete();
        wireMock.verify(0, postRequestedFor(urlEqualTo("/internal/auth/verify")));
    }

    @Test
    void nullTokenShortCircuitsToInactive() {
        StepVerifier.create(verifier.verify(null))
                .assertNext(r -> org.junit.jupiter.api.Assertions.assertFalse(r.active()))
                .verifyComplete();
    }

    @Test
    void downstream5xxFallsBackToInactive() {
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .willReturn(aResponse().withStatus(500)));

        StepVerifier.create(verifier.verify("good"))
                .assertNext(r -> org.junit.jupiter.api.Assertions.assertFalse(r.active()))
                .verifyComplete();
    }

    @Test
    void emptyDownstreamBodyFallsBackToInactive() {
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .willReturn(aResponse().withStatus(204)));

        StepVerifier.create(verifier.verify("good"))
                .assertNext(r -> org.junit.jupiter.api.Assertions.assertFalse(r.active()))
                .verifyComplete();
    }
}
