package com.roomscanner.pp.catalogue.application;

import com.roomscanner.pp.catalogue.application.dto.BranchRequests;
import com.roomscanner.pp.catalogue.application.dto.BranchResponse;
import com.roomscanner.pp.catalogue.application.dto.RoomRequests;
import com.roomscanner.pp.catalogue.application.dto.RoomResponse;
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.domain.BranchCountry;
import com.roomscanner.pp.catalogue.domain.Room;
import com.roomscanner.pp.catalogue.domain.RoomIdentity;
import com.roomscanner.pp.catalogue.integration.RoomEventPublisher;
import com.roomscanner.pp.catalogue.integration.RoomEvents;
import com.roomscanner.pp.catalogue.repository.BranchRepository;
import com.roomscanner.pp.catalogue.repository.RoomIdentityRepository;
import com.roomscanner.pp.catalogue.repository.RoomRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * RoomService (component diagram T45): creates, lists and updates branches (PP-ROOM-S01) and their room listings
 * (PP-ROOM-S02, S03, M01); archive follows in #239. Every request names its country, so each call opens exactly one
 * shard (report §4.2, BE-M07). A room belongs to the provider who owns its branch. After each change commits, the
 * {@link RoomEventPublisher} announces it on {@code pp.room.events.v1} for the services that keep a copy.
 *
 * <p>Transactions use {@link TransactionTemplate} rather than {@code @Transactional}: the shard must be chosen
 * before the transaction takes its connection, and the shard is only known inside these methods.
 */
@Service
public class RoomService {

    private final BranchRepository branches;
    private final RoomRepository rooms;
    private final RoomIdentityRepository roomIdentities;
    private final TransactionTemplate tx;
    private final RoomEventPublisher events;

    public RoomService(BranchRepository branches, RoomRepository rooms, RoomIdentityRepository roomIdentities,
                       TransactionTemplate tx, RoomEventPublisher events) {
        this.branches = branches;
        this.rooms = rooms;
        this.roomIdentities = roomIdentities;
        this.tx = tx;
        this.events = events;
    }

    /** A saved room: what the API returns and what the event carries, both read inside the transaction. */
    private record SavedRoom(RoomResponse response, RoomEvents.RoomPayload event) {
    }

    public BranchResponse createBranch(UUID providerId, BranchRequests.Create request) {
        BranchCountry country = country(request.country());
        String city = checkCity(country, request.city());

        Branch branch = new Branch(UUID.randomUUID(), providerId, country.name());
        branch.setBranchName(request.branchName().trim());
        branch.setDescription(request.description());
        branch.setAddressLine(request.addressLine().trim());
        branch.setCity(city);
        branch.setTimeZone(country.timeZone());
        branch.setBranchPhone(request.branchPhone());
        branch.setCheckInTime(request.checkInTime());
        branch.setCheckOutTime(request.checkOutTime());

        Branch saved = ShardContext.call(country.shard(), () -> branches.save(branch));
        events.branchCreated(RoomEvents.BranchPayload.of(saved));
        return BranchResponse.of(saved);
    }

    /** The provider's active branches in one country, by name. */
    public List<BranchResponse> listBranches(UUID providerId, String countryCode) {
        BranchCountry country = country(countryCode);
        return ShardContext.call(country.shard(),
                        () -> branches.findByProviderIdAndArchivedFalseOrderByBranchNameAsc(providerId))
                .stream().map(BranchResponse::of).toList();
    }

    public BranchResponse getBranch(UUID providerId, String countryCode, UUID branchId) {
        BranchCountry country = country(countryCode);
        Branch branch = ShardContext.call(country.shard(), () -> branches.findByBranchIdAndArchivedFalse(branchId))
                .orElseThrow(() -> branchNotFound(branchId));
        checkOwner(providerId, branch, "branch");
        return BranchResponse.of(branch);
    }

    public BranchResponse updateBranch(UUID providerId, String countryCode, UUID branchId,
                                       BranchRequests.Update request) {
        BranchCountry country = country(countryCode);
        String city = request.city() == null ? null : checkCity(country, request.city());

        Branch saved = ShardContext.call(country.shard(), () -> tx.execute(status -> {
            Branch branch = ownedBranch(providerId, branchId);
            if (request.branchName() != null) {
                branch.setBranchName(request.branchName().trim());
            }
            if (request.description() != null) {
                branch.setDescription(request.description());
            }
            if (request.addressLine() != null) {
                branch.setAddressLine(request.addressLine().trim());
            }
            if (city != null) {
                branch.setCity(city);
            }
            if (request.branchPhone() != null) {
                branch.setBranchPhone(request.branchPhone());
            }
            if (request.checkInTime() != null) {
                branch.setCheckInTime(request.checkInTime());
            }
            if (request.checkOutTime() != null) {
                branch.setCheckOutTime(request.checkOutTime());
            }
            return branches.save(branch);
        }));
        events.branchUpdated(RoomEvents.BranchPayload.of(saved));
        return BranchResponse.of(saved);
    }

    /** Creates a room listing in one of the provider's active branches (PP-ROOM-S02). */
    public RoomResponse createRoom(UUID providerId, String countryCode, UUID branchId, RoomRequests.Create request) {
        BranchCountry country = country(countryCode);
        long priceMinor = usdMinor(request.pricePerNight());

        SavedRoom saved = ShardContext.call(country.shard(), () -> tx.execute(status -> {
            ownedBranch(providerId, branchId);
            UUID roomId = UUID.randomUUID();
            roomIdentities.save(new RoomIdentity(roomId, country.name()));

            Room room = new Room(roomId, branchId, country.name());
            room.setName(request.name().trim());
            room.setRoomType(request.roomType());
            room.setMaxOccupancy(request.maxOccupancy());
            room.setTotalQuantity(request.totalQuantity());
            room.setPricePerNightMinor(priceMinor);
            room.setDescription(request.description().trim());
            room.setSizeSqm(request.sizeSqm());
            room.setBedCount(request.bedCount());
            room.setAmenities(request.amenities() == null ? List.of() : request.amenities());
            return saved(rooms.save(room), providerId);
        }));
        events.roomCreated(saved.event());
        return saved.response();
    }

    /** The rooms of one of the provider's active branches, by name (PP-ROOM-S03). */
    public List<RoomResponse> listRooms(UUID providerId, String countryCode, UUID branchId) {
        BranchCountry country = country(countryCode);
        return ShardContext.call(country.shard(), () -> tx.execute(status -> {
            ownedBranch(providerId, branchId);
            return rooms.findByBranchIdOrderByNameAsc(branchId).stream().map(RoomResponse::of).toList();
        }));
    }

    public RoomResponse getRoom(UUID providerId, String countryCode, UUID roomId) {
        BranchCountry country = country(countryCode);
        return ShardContext.call(country.shard(), () -> tx.execute(
                status -> RoomResponse.of(ownedRoom(providerId, roomId))));
    }

    /** Changes the fields that are sent (PP-ROOM-S03); {@code amenities} replaces the list (PP-ROOM-M01). */
    public RoomResponse updateRoom(UUID providerId, String countryCode, UUID roomId, RoomRequests.Update request) {
        BranchCountry country = country(countryCode);
        Long priceMinor = request.pricePerNight() == null ? null : usdMinor(request.pricePerNight());

        SavedRoom saved = ShardContext.call(country.shard(), () -> tx.execute(status -> {
            Room room = ownedRoom(providerId, roomId);
            if (request.name() != null) {
                room.setName(request.name().trim());
            }
            if (request.roomType() != null) {
                room.setRoomType(request.roomType());
            }
            if (request.maxOccupancy() != null) {
                room.setMaxOccupancy(request.maxOccupancy());
            }
            if (request.totalQuantity() != null) {
                room.setTotalQuantity(request.totalQuantity());
            }
            if (priceMinor != null) {
                room.setPricePerNightMinor(priceMinor);
            }
            if (request.description() != null) {
                room.setDescription(request.description().trim());
            }
            if (request.sizeSqm() != null) {
                room.setSizeSqm(request.sizeSqm());
            }
            if (request.bedCount() != null) {
                room.setBedCount(request.bedCount());
            }
            if (request.amenities() != null) {
                room.setAmenities(request.amenities());
            }
            return saved(rooms.save(room), providerId);
        }));
        events.roomUpdated(saved.event());
        return saved.response();
    }

    private static SavedRoom saved(Room room, UUID providerId) {
        return new SavedRoom(RoomResponse.of(room), RoomEvents.RoomPayload.of(room, providerId));
    }

    /** An active branch of the current shard that the provider owns: else 404, or 403 for another provider's. */
    private Branch ownedBranch(UUID providerId, UUID branchId) {
        Branch branch = branches.findByBranchIdAndArchivedFalse(branchId).orElseThrow(() -> branchNotFound(branchId));
        checkOwner(providerId, branch, "branch");
        return branch;
    }

    /** A room of the current shard whose branch the provider owns. A room of an archived branch is not found. */
    private Room ownedRoom(UUID providerId, UUID roomId) {
        Room room = rooms.findById(roomId).orElseThrow(() -> roomNotFound(roomId));
        Branch branch = branches.findByBranchIdAndArchivedFalse(room.getBranchId())
                .orElseThrow(() -> roomNotFound(roomId));
        checkOwner(providerId, branch, "room");
        return room;
    }

    /** The squad prices everything in USD (02-shared-types {@code Money}). */
    private static long usdMinor(Money price) {
        if (!Money.USD.equals(price.currency())) {
            throw invalid("pricePerNight.currency", "must be USD");
        }
        return price.amountMinor();
    }

    private static BranchCountry country(String code) {
        return BranchCountry.parse(code)
                .orElseThrow(() -> invalid("country", "must be VN or SG (the squad's sub-region)"));
    }

    /** Singapore is a city-state: its only city is Singapore. Vietnamese cities aren't limited to a list. */
    private static String checkCity(BranchCountry country, String city) {
        String trimmed = city.trim();
        if (trimmed.isEmpty()) {
            throw invalid("city", "must not be blank");
        }
        if (country == BranchCountry.SG && !trimmed.equalsIgnoreCase("Singapore")) {
            throw invalid("city", "must be Singapore for a branch in SG");
        }
        return country == BranchCountry.SG ? "Singapore" : trimmed;
    }

    private static void checkOwner(UUID providerId, Branch branch, String what) {
        if (!branch.getProviderId().equals(providerId)) {
            throw new ApiException(CommonErrorCode.FORBIDDEN, "This " + what + " belongs to another provider");
        }
    }

    private static ApiException branchNotFound(UUID branchId) {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Branch " + branchId + " not found");
    }

    private static ApiException roomNotFound(UUID roomId) {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Room " + roomId + " not found");
    }

    private static ApiException invalid(String field, String issue) {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, field + " " + issue,
                List.of(new ErrorDetail(field, issue)));
    }
}
