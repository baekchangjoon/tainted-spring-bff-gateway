package com.tainted.bff.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    WebClient authUserWebClient(WebClient.Builder builder,
                                @Value("${services.authuser.url}") String url) {
        return builder.baseUrl(url).build();
    }

    @Bean
    WebClient diaryWebClient(WebClient.Builder builder,
                             @Value("${services.diary.url}") String url) {
        return builder.baseUrl(url).build();
    }

    @Bean
    WebClient mindgraphWebClient(WebClient.Builder builder,
                                 @Value("${services.mindgraph.url}") String url) {
        return builder.baseUrl(url).build();
    }

    @Bean
    WebClient analyticsWebClient(WebClient.Builder builder,
                                 @Value("${services.analytics.url}") String url) {
        return builder.baseUrl(url).build();
    }
}
