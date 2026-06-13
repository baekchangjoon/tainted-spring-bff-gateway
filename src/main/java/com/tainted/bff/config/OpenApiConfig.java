package com.tainted.bff.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI bffOpenApi() {
        return new OpenAPI().info(new Info()
                .title("bff-gateway API")
                .version("0.1.0")
                .description("외부 진입점: 패스스루 라우팅 + diary/mindgraph/analytics 집계"));
    }
}
