package com.roomscanner.pp.catalogue.web;

import com.roomscanner.pp.catalogue.application.RoomService;
import com.roomscanner.pp.catalogue.application.dto.BranchRequests;
import com.roomscanner.pp.catalogue.application.dto.BranchResponse;
import com.roomscanner.pp.catalogue.application.dto.RoomRequests;
import com.roomscanner.pp.catalogue.application.dto.RoomResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * RoomController (component diagram T45): branches under {@code /branches/**}, a branch's rooms under
 * {@code /branches/{branchId}/rooms} and single rooms under {@code /rooms/**}, the paths the contract uses
 * (PP-01). Every request names its country (body or {@code ?country=}), so the service opens one shard only. The gateway checks the access token and sets {@code X-Provider-Id}, removing any value the
 * client sends, so the provider ID never comes from the request body.
 */
@RestController
class RoomController {

    private static final String PROVIDER = "X-Provider-Id";

    private final RoomService rooms;

    RoomController(RoomService rooms) {
        this.rooms = rooms;
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    BranchResponse createBranch(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                @Valid @RequestBody BranchRequests.Create request) {
        return rooms.createBranch(provider(providerId), request);
    }

    @GetMapping("/branches")
    List<BranchResponse> listBranches(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                      @RequestParam(required = false) String country) {
        return rooms.listBranches(provider(providerId), country);
    }

    @GetMapping("/branches/{branchId}")
    BranchResponse getBranch(@RequestHeader(value = PROVIDER, required = false) String providerId,
                             @PathVariable UUID branchId,
                             @RequestParam(required = false) String country) {
        return rooms.getBranch(provider(providerId), country, branchId);
    }

    @PatchMapping("/branches/{branchId}")
    BranchResponse updateBranch(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                @PathVariable UUID branchId,
                                @RequestParam(required = false) String country,
                                @Valid @RequestBody BranchRequests.Update request) {
        return rooms.updateBranch(provider(providerId), country, branchId, request);
    }

    @PostMapping("/branches/{branchId}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    RoomResponse createRoom(@RequestHeader(value = PROVIDER, required = false) String providerId,
                            @PathVariable UUID branchId,
                            @RequestParam(required = false) String country,
                            @Valid @RequestBody RoomRequests.Create request) {
        return rooms.createRoom(provider(providerId), country, branchId, request);
    }

    @GetMapping("/branches/{branchId}/rooms")
    List<RoomResponse> listRooms(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                 @PathVariable UUID branchId,
                                 @RequestParam(required = false) String country) {
        return rooms.listRooms(provider(providerId), country, branchId);
    }

    @GetMapping("/rooms/{roomId}")
    RoomResponse getRoom(@RequestHeader(value = PROVIDER, required = false) String providerId,
                         @PathVariable UUID roomId,
                         @RequestParam(required = false) String country) {
        return rooms.getRoom(provider(providerId), country, roomId);
    }

    @PatchMapping("/rooms/{roomId}")
    RoomResponse updateRoom(@RequestHeader(value = PROVIDER, required = false) String providerId,
                            @PathVariable UUID roomId,
                            @RequestParam(required = false) String country,
                            @Valid @RequestBody RoomRequests.Update request) {
        return rooms.updateRoom(provider(providerId), country, roomId, request);
    }

    private static UUID provider(String header) {
        if (header != null && !header.isBlank()) {
            try {
                return UUID.fromString(header.trim());
            } catch (IllegalArgumentException ignored) {
                // falls through to 401
            }
        }
        throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to manage branches and rooms");
    }
}
