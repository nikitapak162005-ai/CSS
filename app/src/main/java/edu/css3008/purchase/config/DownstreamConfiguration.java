package edu.css3008.purchase.config;

import edu.css3008.purchase.client.BudgetApprovalClient;
import edu.css3008.purchase.domain.ApprovalGateway;
import org.slf4j.MDC;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Builds the observed HTTP client from the configured address and duration.
 */
@Configuration
@EnableConfigurationProperties(DownstreamProperties.class)
public class DownstreamConfiguration {
    @Bean
    public RestClient approvalRestClient(RestClient.Builder builder, DownstreamProperties downstream) {
        return buildClient(builder, downstream);
    }

    @Bean
    public ApprovalGateway approvalGateway(RestClient approvalRestClient) {
        return new BudgetApprovalClient(approvalRestClient);
    }

    public static RestClient buildClient(RestClient.Builder builder, DownstreamProperties downstream) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(downstream.timeout());
        requestFactory.setReadTimeout(downstream.timeout());
        return builder.baseUrl(downstream.baseUrl().toString())
                .requestFactory(requestFactory)
                .requestInterceptor((request, body, execution) -> {
                    String id = MDC.get("correlationId");
                    if (id != null && !id.isBlank()) {
                        request.getHeaders().set("X-Correlation-Id", id);
                    }
                    return execution.execute(request, body);
                })
                .build();
    }
}
