package edu.css3008.purchase.client;

import edu.css3008.purchase.domain.ApprovalGateway;
import edu.css3008.purchase.domain.DownstreamRejected;
import edu.css3008.purchase.domain.DownstreamUnavailable;
import edu.css3008.purchase.domain.RequestId;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.Objects;

/**
 * Performs one required budget check before a request can be approved.
 */
public final class BudgetApprovalClient implements ApprovalGateway {
    private final RestClient client;

    public BudgetApprovalClient(RestClient client) {
        this.client = Objects.requireNonNull(client, "Rest client must not be null");
    }

    @Override
    public void requestApproval(RequestId id) {
        Objects.requireNonNull(id, "Request ID must not be null");
        try {
            ResponseEntity<Void> response = client.post()
                    .uri("/budget-checks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("requestId", id.value()))
                    .retrieve()
                    .toBodilessEntity();
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new DownstreamRejected(
                        "Budget approval service returned unexpected HTTP " + response.getStatusCode().value());
            }
        } catch (ResourceAccessException failure) {
            throw new DownstreamUnavailable("Budget approval service is unavailable", failure);
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            if (status == 429 || status >= 500) {
                throw new DownstreamUnavailable("Budget approval service returned HTTP " + status, failure);
            }
            throw new DownstreamRejected("Budget approval service rejected the request with HTTP " + status, failure);
        }
    }
}
