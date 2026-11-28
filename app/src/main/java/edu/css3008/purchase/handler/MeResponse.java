package edu.css3008.purchase.handler;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "The user and authorities taken from the checked token")
public record MeResponse(
        @Schema(example = "aliya") String username,
        @Schema(example = "[\"ROLE_REQUESTER\"]") List<String> authorities) {
}
