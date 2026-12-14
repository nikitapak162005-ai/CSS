package edu.css3008.purchase.handler;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A signed access token for the Authorization: Bearer header")
public record TokenResponse(
        @Schema(example = "eyJhbGciOiJIUzI1NiJ9...") String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(example = "900", description = "Lifetime in seconds") long expiresIn) {

    @Override
    public String toString() {
        return "TokenResponse[accessToken=<hidden>, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
