package edu.css3008.purchase.handler;

import edu.css3008.purchase.domain.PurchaseRequest;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "A stored purchase request")
public record PurchaseRequestResponse(
        @Schema(example = "7c2a91b0-4e18-4c55-b0d2-11aa6e904c77") UUID id,
        @Schema(example = "PR-19") String businessKey,
        @Schema(example = "DRAFT", allowableValues = {"DRAFT", "APPROVED", "ORDERED"}) String status,
        @Schema(example = "Monitors for room 3") String title) {

    public static PurchaseRequestResponse from(PurchaseRequest request) {
        return new PurchaseRequestResponse(request.id().value(), request.businessKey(),
                request.status().code(), request.title());
    }
}
