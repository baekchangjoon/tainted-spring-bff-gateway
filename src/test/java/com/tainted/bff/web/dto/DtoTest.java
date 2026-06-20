package com.tainted.bff.web.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 응답 DTO 레코드의 접근자/동등성 단위 검증. */
class DtoTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void diaryDetailResponseExposesNestedBodies() throws Exception {
        JsonNode diary = MAPPER.readTree("{\"id\":\"d1\"}");
        JsonNode graph = MAPPER.readTree("{\"nodeCount\":2}");

        DiaryDetailResponse resp = new DiaryDetailResponse(diary, graph);

        assertSame(diary, resp.diary());
        assertSame(graph, resp.graph());
        assertEquals(new DiaryDetailResponse(diary, graph), resp);
    }

    @Test
    void moodTrendsResponseExposesUserIdAndTrends() throws Exception {
        JsonNode trends = MAPPER.readTree("{\"avg\":0.5}");

        MoodTrendsResponse resp = new MoodTrendsResponse("user-1", trends);

        assertEquals("user-1", resp.userId());
        assertSame(trends, resp.trends());
        assertTrue(resp.toString().contains("user-1"));
    }
}
