package edu.css3008.purchase.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Prepares the HTTP client for the outbound approval port. Building it opens no connection.
 * Lab 6 adds the adapter that makes the real call.
 */
@Configuration
@EnableConfigurationProperties(DownstreamProperties.class)
public class DownstreamConfiguration {
    @Bean
    public RestClient approvalRestClient(RestClient.Builder builder, DownstreamProperties downstream) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(downstream.timeout());
        requestFactory.setReadTimeout(downstream.timeout());
        return builder.baseUrl(downstream.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();
    }
}
