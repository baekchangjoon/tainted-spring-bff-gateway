package com.tainted.bff.web;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.tainted.bff.web.dto.DiaryDetailResponse;
import com.tainted.bff.web.dto.MoodTrendsResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CompositeController} 단위 검증: diary+graph 합성, mood-trends 매핑.
 * 실제 WebClient + WireMock 다운스트림으로 zip/map 로직을 그대로 통과시킨다.
 */
class CompositeControllerTest {

    private WireMockServer wireMock;
    private CompositeController controller;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        String base = "http://localhost:" + wireMock.port();
        WebClient diary = WebClient.builder().baseUrl(base).build();
        WebClient mindgraph = WebClient.builder().baseUrl(base).build();
        WebClient analytics = WebClient.builder().baseUrl(base).build();
        controller = new CompositeController(diary, mindgraph, analytics);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void diaryDetailZipsDiaryAndGraphBodies() {
        wireMock.stubFor(get(urlEqualTo("/internal/diaries/d1"))
                .willReturn(okJson("{\"id\":\"d1\",\"primaryEmotion\":\"calm\"}")));
        wireMock.stubFor(get(urlEqualTo("/internal/graphs/diary/d1"))
                .willReturn(okJson("{\"diaryId\":\"d1\",\"nodeCount\":3}")));

        StepVerifier.create(controller.diaryDetail("d1"))
                .assertNext((DiaryDetailResponse resp) -> {
                    assertEquals("d1", resp.diary().get("id").asText());
                    assertEquals("calm", resp.diary().get("primaryEmotion").asText());
                    assertEquals("d1", resp.graph().get("diaryId").asText());
                    assertEquals(3, resp.graph().get("nodeCount").asInt());
                })
                .verifyComplete();
    }

    @Test
    void moodTrendsWrapsAnalyticsBodyWithUserId() {
        wireMock.stubFor(get(urlEqualTo("/internal/analytics/mood/user-1"))
                .willReturn(okJson("{\"window\":\"7d\",\"avg\":0.42}")));

        StepVerifier.create(controller.moodTrends("user-1"))
                .assertNext((MoodTrendsResponse resp) -> {
                    assertEquals("user-1", resp.userId());
                    assertEquals("7d", resp.trends().get("window").asText());
                    assertEquals(0.42, resp.trends().get("avg").asDouble(), 1e-9);
                })
                .verifyComplete();
    }

    @Test
    void diaryDetailPropagatesDownstreamErrorAsError() {
        wireMock.stubFor(get(urlEqualTo("/internal/diaries/missing"))
                .willReturn(aResponse().withStatus(404)));
        wireMock.stubFor(get(urlEqualTo("/internal/graphs/diary/missing"))
                .willReturn(okJson("{\"diaryId\":\"missing\",\"nodeCount\":0}")));

        StepVerifier.create(controller.diaryDetail("missing"))
                .expectError()
                .verify();
    }
}
