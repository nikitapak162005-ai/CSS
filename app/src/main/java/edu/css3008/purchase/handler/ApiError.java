package edu.css3008.purchase.handler;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The body of every failed call")
public record ApiError(
        @Schema(example = "VALIDATION") String code,
        @Schema(example = "title must not be blank") String message,
        @Schema(example = "8f3c1a2e") String correlationId) {
}
