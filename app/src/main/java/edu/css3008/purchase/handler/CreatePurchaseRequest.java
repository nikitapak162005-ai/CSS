package edu.css3008.purchase.handler;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Data needed to create a purchase request in DRAFT")
public record CreatePurchaseRequest(
        @Schema(example = "PR-19", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String businessKey,

        @Schema(example = "Monitors for room 3", maxLength = 120, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        @Size(max = 120, message = "size must be between {min} and {max}")
        String title) {
}
