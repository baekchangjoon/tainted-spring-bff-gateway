package com.tainted.bff.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.tainted.bff.web.dto.DiaryDetailResponse;
import com.tainted.bff.web.dto.MoodTrendsResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@RestController
public class CompositeController {

    private final WebClient diaryWebClient;
    private final WebClient mindgraphWebClient;
    private final WebClient analyticsWebClient;

    public CompositeController(WebClient diaryWebClient,
                               WebClient mindgraphWebClient,
                               WebClient analyticsWebClient) {
        this.diaryWebClient = diaryWebClient;
        this.mindgraphWebClient = mindgraphWebClient;
        this.analyticsWebClient = analyticsWebClient;
    }

    /** diary 상세 + 마음 그래프 집계. AuthGlobalFilter 통과 후 호출됨. */
    @GetMapping("/api/v1/diaries/{id}")
    public Mono<DiaryDetailResponse> diaryDetail(@PathVariable String id) {
        Mono<JsonNode> diary = diaryWebClient.get()
                .uri("/internal/diaries/{id}", id)
                .retrieve()
                .bodyToMono(JsonNode.class);
        Mono<JsonNode> graph = mindgraphWebClient.get()
                .uri("/internal/graphs/diary/{id}", id)
                .retrieve()
                .bodyToMono(JsonNode.class);
        return Mono.zip(diary, graph)
                .map(t -> new DiaryDetailResponse(t.getT1(), t.getT2()));
    }

    /** 무드 추이. userId 는 AuthGlobalFilter 가 검증해 붙인 X-User-Id 헤더에서 취득. */
    @GetMapping("/api/v1/me/mood-trends")
    public Mono<MoodTrendsResponse> moodTrends(@RequestHeader("X-User-Id") String userId) {
        return analyticsWebClient.get()
                .uri("/internal/analytics/mood/{userId}", userId)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(trends -> new MoodTrendsResponse(userId, trends));
    }
}
