package com.tainted.bff.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ServerWebInputException;

@RestControllerAdvice
public class GatewayExceptionHandler {

    /** 다운스트림이 4xx/5xx 를 돌려준 경우, 해당 상태로 problem+json 변환. */
    @ExceptionHandler(WebClientResponseException.class)
    public ProblemDetail handleDownstream(WebClientResponseException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(ex.getStatusCode());
        pd.setTitle("Downstream error");
        pd.setDetail("downstream returned " + ex.getStatusCode().value());
        return pd;
    }

    /** 필수 헤더/입력 누락(예: X-User-Id) → 400. */
    @ExceptionHandler(ServerWebInputException.class)
    public ProblemDetail handleInput(ServerWebInputException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Invalid request");
        pd.setDetail(ex.getReason());
        return pd;
    }
}
