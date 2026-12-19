package com.roomscanner.pp.catalogue.branch;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Branch API for the signed-in provider. The gateway checks the access token and sets {@code X-Provider-Id}
 * (it removes any value the client sends), so this header is who the provider is.
 */
@RestController
class BranchController {

    private final BranchService service;

    BranchController(BranchService service) {
        this.service = service;
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    BranchResponse create(@RequestHeader(value = "X-Provider-Id", required = false) String providerId,
                          @Valid @RequestBody BranchRequests.Create request) {
        return service.create(provider(providerId), request);
    }

    @GetMapping("/branches")
    List<BranchResponse> list(@RequestHeader(value = "X-Provider-Id", required = false) String providerId) {
        return service.list(provider(providerId));
    }

    @GetMapping("/branches/{branchId}")
    BranchResponse get(@RequestHeader(value = "X-Provider-Id", required = false) String providerId,
                       @PathVariable UUID branchId) {
        return service.get(provider(providerId), branchId);
    }

    @PatchMapping("/branches/{branchId}")
    BranchResponse update(@RequestHeader(value = "X-Provider-Id", required = false) String providerId,
                          @PathVariable UUID branchId,
                          @Valid @RequestBody BranchRequests.Update request) {
        return service.update(provider(providerId), branchId, request);
    }

    private static UUID provider(String header) {
        if (header == null || header.isBlank()) {
            throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to manage branches");
        }
        try {
            return UUID.fromString(header.trim());
        } catch (IllegalArgumentException e) {
            throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to manage branches");
        }
    }
}
