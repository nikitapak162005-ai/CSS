package edu.css3008.purchase.handler;

import edu.css3008.purchase.domain.PurchaseRequest;
import edu.css3008.purchase.domain.RequestId;
import edu.css3008.purchase.dto.RegisterRequest;
import edu.css3008.purchase.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/purchase-requests")
@Tag(name = "Purchase requests")
public class PurchaseRequestController {
    private final RegistrationService registration;

    public PurchaseRequestController(RegistrationService registration) {
        this.registration = registration;
    }

    @PostMapping
    @Operation(summary = "Create a purchase request in DRAFT")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created. Location is the GET URL.",
                    content = @Content(schema = @Schema(implementation = PurchaseRequestResponse.class))),
            @ApiResponse(responseCode = "400", description = "Business key or title is blank, or title is too long",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Business key already stored",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<PurchaseRequestResponse> create(@Valid @RequestBody CreatePurchaseRequest body) {
        PurchaseRequest created = registration.register(
                new RegisterRequest(RequestId.newId(), body.businessKey(), body.title()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(created.id().value())
                .toUri();
        return ResponseEntity.created(location).body(PurchaseRequestResponse.from(created));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read one purchase request by its UUID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The purchase request",
                    content = @Content(schema = @Schema(implementation = PurchaseRequestResponse.class))),
            @ApiResponse(responseCode = "400", description = "The id is not a UUID",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "No purchase request has this UUID",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public PurchaseRequestResponse get(@PathVariable UUID id) {
        return PurchaseRequestResponse.from(registration.require(new RequestId(id)));
    }
}
