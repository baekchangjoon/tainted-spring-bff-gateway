package com.tainted.bff.web.dto;

import com.fasterxml.jackson.databind.JsonNode;

public record MoodTrendsResponse(String userId, JsonNode trends) {}
