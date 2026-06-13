package com.tainted.bff.web.dto;

import com.fasterxml.jackson.databind.JsonNode;

/** diary + mindgraph 집계 응답. 다운스트림 본문을 그대로 중첩. */
public record DiaryDetailResponse(JsonNode diary, JsonNode graph) {}
