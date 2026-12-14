package edu.css3008.purchase.handler;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Username and password. Login is the only call that sends a password.")
public record LoginRequest(
        @Schema(example = "aliya", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String username,

        @Schema(example = "requester-dev", format = "password", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "must not be blank")
        String password) {

    /** Keeps the password out of any accidental log line. */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=<hidden>]";
    }
}
