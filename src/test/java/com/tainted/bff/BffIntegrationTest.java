package com.tainted.bff;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.restassured.RestAssured;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.github.tomakehurst.wiremock.client.WireMock;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
// 명시적 단일 임포트가 와일드카드(WireMock.equalTo)보다 우선 → RestAssured 본문 단언은 Hamcrest equalTo 사용.
import static org.hamcrest.Matchers.equalTo;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BffIntegrationTest {

    static WireMockServer wireMock;

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();

        // auth-user: token 'good' -> active true, 그 외 -> active false.
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .withRequestBody(matchingJsonPath("$.token", WireMock.equalTo("good")))
                .willReturn(okJson(
                        "{\"active\":true,\"userId\":\"user-1\",\"socialProvider\":\"kakao\"}")));
        wireMock.stubFor(post(urlEqualTo("/internal/auth/verify"))
                .withRequestBody(matchingJsonPath("$.token", WireMock.equalTo("bad")))
                .willReturn(okJson(
                        "{\"active\":false,\"userId\":null,\"socialProvider\":null}")));

        // diary 상세 + mindgraph 그래프 (합성 대상).
        wireMock.stubFor(get(urlEqualTo("/internal/diaries/d1"))
                .willReturn(okJson(
                        "{\"id\":\"d1\",\"userId\":\"user-1\",\"primaryEmotion\":\"calm\"}")));
        wireMock.stubFor(get(urlEqualTo("/internal/graphs/diary/d1"))
                .willReturn(okJson(
                        "{\"diaryId\":\"d1\",\"nodeCount\":3}")));

        // community 패스스루: 외부 /api/v1/community/posts -> 내부 /internal/posts.
        wireMock.stubFor(get(urlEqualTo("/internal/posts"))
                .willReturn(okJson(
                        "[{\"id\":\"p1\",\"title\":\"길을잃은갈매기\",\"category\":\"career\"}]")));
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void downstreamUrls(DynamicPropertyRegistry r) {
        // 하나의 WireMock 으로 모든 다운스트림을 경로 기반 스텁 처리.
        String base = "http://localhost:" + wireMock.port();
        r.add("services.authuser.url", () -> base);
        r.add("services.diary.url", () -> base);
        r.add("services.mindgraph.url", () -> base);
        r.add("services.counseling.url", () -> base);
        r.add("services.community.url", () -> base);
        r.add("services.analytics.url", () -> base);
    }

    @LocalServerPort
    int port;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    void compositeDiaryDetailMergesDiaryAndGraph() {
        given().header("Authorization", "Bearer good")
                .when().get("/api/v1/diaries/d1")
                .then().statusCode(200)
                .body("diary.id", equalTo("d1"))
                .body("diary.primaryEmotion", equalTo("calm"))
                .body("graph.diaryId", equalTo("d1"))
                .body("graph.nodeCount", equalTo(3));
    }

    @Test
    void protectedRouteWithBadTokenReturns401ProblemJson() {
        given().header("Authorization", "Bearer bad")
                .when().get("/api/v1/diaries/d1")
                .then().statusCode(401)
                .contentType("application/problem+json")
                .body("title", equalTo("Unauthorized"));
    }

    @Test
    void missingTokenReturns401() {
        given().when().get("/api/v1/diaries/d1")
                .then().statusCode(401)
                .contentType("application/problem+json");
    }

    @Test
    void passthroughCommunityRouteForwardsStubbedBody() {
        given().header("Authorization", "Bearer good")
                .when().get("/api/v1/community/posts")
                .then().statusCode(200)
                .body("[0].id", equalTo("p1"))
                .body("[0].title", equalTo("길을잃은갈매기"));
    }
}
