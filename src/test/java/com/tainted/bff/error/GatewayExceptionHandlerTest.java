package com.tainted.bff.error;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ServerWebInputException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GatewayExceptionHandler} 의 두 핸들러를 순수 단위로 검증한다.
 * Spring 컨텍스트 없이 직접 호출 → 상태/제목/본문 매핑만 단언.
 */
class GatewayExceptionHandlerTest {

    private final GatewayExceptionHandler handler = new GatewayExceptionHandler();

    @Test
    void downstream4xxIsMappedToSameStatusProblemDetail() {
        WebClientResponseException ex = WebClientResponseException.create(
                404, "Not Found", null, null, null);

        ProblemDetail pd = handler.handleDownstream(ex);

        assertEquals(404, pd.getStatus());
        assertEquals("Downstream error", pd.getTitle());
        assertEquals("downstream returned 404", pd.getDetail());
    }

    @Test
    void downstream5xxIsMappedToSameStatusProblemDetail() {
        WebClientResponseException ex = WebClientResponseException.create(
                503, "Service Unavailable", null, null, null);

        ProblemDetail pd = handler.handleDownstream(ex);

        assertEquals(503, pd.getStatus());
        assertTrue(pd.getDetail().contains("503"));
    }

    @Test
    void inputExceptionIsMappedTo400WithReason() {
        ServerWebInputException ex = new ServerWebInputException("missing X-User-Id header");

        ProblemDetail pd = handler.handleInput(ex);

        assertEquals(HttpStatus.BAD_REQUEST.value(), pd.getStatus());
        assertEquals("Invalid request", pd.getTitle());
        assertTrue(pd.getDetail().contains("missing X-User-Id header"));
    }
}
