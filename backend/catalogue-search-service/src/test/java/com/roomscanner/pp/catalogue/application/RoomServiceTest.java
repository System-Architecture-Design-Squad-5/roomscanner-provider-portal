package com.roomscanner.pp.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomscanner.pp.catalogue.application.dto.BranchRequests;
import com.roomscanner.pp.catalogue.application.dto.BranchResponse;
import com.roomscanner.pp.catalogue.application.dto.RoomRequests;
import com.roomscanner.pp.catalogue.application.dto.RoomResponse;
import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.domain.Room;
import com.roomscanner.pp.catalogue.domain.RoomIdentity;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.catalogue.integration.RoomEventPublisher;
import com.roomscanner.pp.catalogue.integration.RoomEvents;
import com.roomscanner.pp.catalogue.repository.BranchRepository;
import com.roomscanner.pp.catalogue.repository.RoomIdentityRepository;
import com.roomscanner.pp.catalogue.repository.RoomRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** RoomService branch and room rules, without a database. */
class RoomServiceTest {

    private final UUID provider = UUID.randomUUID();
    private final List<String> shardsUsed = new ArrayList<>();
    private BranchRepository repository;
    private RoomRepository rooms;
    private RoomIdentityRepository identities;
    private RoomEventPublisher events;
    private RoomService service;

    @BeforeEach
    void setUp() {
        repository = mock(BranchRepository.class);
        rooms = mock(RoomRepository.class);
        identities = mock(RoomIdentityRepository.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        events = mock(RoomEventPublisher.class);
        service = new RoomService(repository, rooms, identities, tx, events);
    }

    @Test
    void createSavesInTheCountryShardWithItsTimeZone() {
        when(repository.save(any())).thenAnswer(inv -> {
            shardsUsed.add(ShardContext.current());
            return inv.getArgument(0);
        });

        BranchResponse created = service.createBranch(provider, create("vn", "  Hoi An "));

        assertThat(shardsUsed).containsExactly("shard_vn");
        assertThat(created.location().country()).isEqualTo("VN");
        assertThat(created.location().city()).isEqualTo("Hoi An");
        assertThat(created.location().timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
    }

    @Test
    void listOpensOnlyTheRequestedShard() {
        when(repository.findByProviderIdAndArchivedFalseOrderByBranchNameAsc(provider)).thenAnswer(inv -> {
            shardsUsed.add(ShardContext.current());
            return List.of();
        });

        service.listBranches(provider, "SG");

        assertThat(shardsUsed).containsExactly("shard_sg");
    }

    @Test
    void countryOutsideTheSubRegionIsRejected() {
        assertError(() -> service.createBranch(provider, create("TH", "Bangkok")), CommonErrorCode.VALIDATION_ERROR);
        assertError(() -> service.listBranches(provider, null), CommonErrorCode.VALIDATION_ERROR);
        verify(repository, never()).save(any());
    }

    @Test
    void singaporeBranchMustBeInSingapore() {
        assertError(() -> service.createBranch(provider, create("SG", "Johor Bahru")),
                CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    void anotherProvidersBranchCannotBeReadOrEdited() {
        Branch someoneElses = new Branch(UUID.randomUUID(), UUID.randomUUID(), "VN");
        when(repository.findByBranchIdAndArchivedFalse(someoneElses.getBranchId()))
                .thenReturn(Optional.of(someoneElses));
        BranchRequests.Update rename = new BranchRequests.Update("Mine now", null, null, null, null, null, null);

        assertError(() -> service.getBranch(provider, "VN", someoneElses.getBranchId()), CommonErrorCode.FORBIDDEN);
        assertError(() -> service.updateBranch(provider, "VN", someoneElses.getBranchId(), rename),
                CommonErrorCode.FORBIDDEN);
        verify(repository, never()).save(any());
    }

    @Test
    void unknownOrArchivedBranchIsNotFound() {
        when(repository.findByBranchIdAndArchivedFalse(any())).thenReturn(Optional.empty());

        assertError(() -> service.getBranch(provider, "VN", UUID.randomUUID()), CommonErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void createRoomSavesItsIdentityAndTheRoomInTheBranchShard() {
        Branch mine = branchOf(provider);
        when(rooms.save(any())).thenAnswer(inv -> {
            shardsUsed.add(ShardContext.current());
            return inv.getArgument(0);
        });

        RoomResponse created = service.createRoom(provider, "VN", mine.getBranchId(),
                createRoom(Money.usd(4500), List.of(Amenity.PETS_ALLOWED, Amenity.FREE_WIFI, Amenity.FREE_WIFI)));

        assertThat(shardsUsed).containsExactly("shard_vn");
        verify(identities).save(any(RoomIdentity.class));
        assertThat(created.branchId()).isEqualTo(mine.getBranchId());
        assertThat(created.pricePerNight()).isEqualTo(Money.usd(4500));
        assertThat(created.amenities()).containsExactly(Amenity.FREE_WIFI, Amenity.PETS_ALLOWED);
    }

    @Test
    void roomsInAnotherProvidersBranchCannotBeCreatedReadOrEdited() {
        Branch theirs = branchOf(UUID.randomUUID());
        Room theirRoom = new Room(UUID.randomUUID(), theirs.getBranchId(), "VN");
        when(rooms.findById(theirRoom.getRoomId())).thenReturn(Optional.of(theirRoom));
        RoomRequests.Update rename = new RoomRequests.Update("Mine now", null, null, null, null, null, null, null,
                null);

        assertError(() -> service.createRoom(provider, "VN", theirs.getBranchId(), createRoom(Money.usd(1), null)),
                CommonErrorCode.FORBIDDEN);
        assertError(() -> service.listRooms(provider, "VN", theirs.getBranchId()), CommonErrorCode.FORBIDDEN);
        assertError(() -> service.getRoom(provider, "VN", theirRoom.getRoomId()), CommonErrorCode.FORBIDDEN);
        assertError(() -> service.updateRoom(provider, "VN", theirRoom.getRoomId(), rename),
                CommonErrorCode.FORBIDDEN);
        verify(rooms, never()).save(any());
        verify(identities, never()).save(any());
    }

    @Test
    void roomPriceMustBeInUsd() {
        Branch mine = branchOf(provider);

        assertError(() -> service.createRoom(provider, "VN", mine.getBranchId(),
                createRoom(new Money(1_000_000, "VND"), null)), CommonErrorCode.VALIDATION_ERROR);
        verify(rooms, never()).save(any());
    }

    @Test
    void unknownRoomOrRoomOfAnArchivedBranchIsNotFound() {
        Room orphan = new Room(UUID.randomUUID(), UUID.randomUUID(), "VN");
        when(rooms.findById(orphan.getRoomId())).thenReturn(Optional.of(orphan));
        when(repository.findByBranchIdAndArchivedFalse(orphan.getBranchId())).thenReturn(Optional.empty());

        assertError(() -> service.getRoom(provider, "VN", UUID.randomUUID()), CommonErrorCode.RESOURCE_NOT_FOUND);
        assertError(() -> service.getRoom(provider, "VN", orphan.getRoomId()), CommonErrorCode.RESOURCE_NOT_FOUND);
        assertError(() -> service.createRoom(provider, "VN", UUID.randomUUID(), createRoom(Money.usd(1), null)),
                CommonErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void updateChangesOnlyTheFieldsSentAndReplacesTheAmenities() {
        Branch mine = branchOf(provider);
        Room room = new Room(UUID.randomUUID(), mine.getBranchId(), "VN");
        room.setName("Bunk Dorm");
        room.setTotalQuantity(6);
        room.setAmenities(List.of(Amenity.FREE_WIFI, Amenity.KITCHEN));
        when(rooms.findById(room.getRoomId())).thenReturn(Optional.of(room));
        when(rooms.save(any())).thenAnswer(inv -> inv.getArgument(0));

        RoomResponse updated = service.updateRoom(provider, "VN", room.getRoomId(),
                new RoomRequests.Update(null, null, null, 8, null, null, null, null, List.of(Amenity.KITCHEN)));

        assertThat(updated.name()).isEqualTo("Bunk Dorm");
        assertThat(updated.totalQuantity()).isEqualTo(8);
        assertThat(updated.amenities()).containsExactly(Amenity.KITCHEN);
    }

    @Test
    void savedChangesAreAnnouncedWithTheirFullState() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Branch mine = branchOf(provider);
        when(rooms.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.createBranch(provider, create("VN", "Hoi An"));
        RoomResponse room = service.createRoom(provider, "VN", mine.getBranchId(),
                createRoom(Money.usd(4500), List.of(Amenity.KITCHEN)));

        ArgumentCaptor<RoomEvents.BranchPayload> branchEvent = ArgumentCaptor.forClass(RoomEvents.BranchPayload.class);
        verify(events).branchCreated(branchEvent.capture());
        assertThat(branchEvent.getValue().providerId()).isEqualTo(provider);
        assertThat(branchEvent.getValue().timeZone()).isEqualTo("Asia/Ho_Chi_Minh");

        ArgumentCaptor<RoomEvents.RoomPayload> roomEvent = ArgumentCaptor.forClass(RoomEvents.RoomPayload.class);
        verify(events).roomCreated(roomEvent.capture());
        assertThat(roomEvent.getValue().roomId()).isEqualTo(room.roomId());
        assertThat(roomEvent.getValue().branchId()).isEqualTo(mine.getBranchId());
        assertThat(roomEvent.getValue().providerId()).isEqualTo(provider);
        assertThat(roomEvent.getValue().country()).isEqualTo("VN");
        assertThat(roomEvent.getValue().amenities()).containsExactly(Amenity.KITCHEN);
    }

    @Test
    void rejectedChangesAreNotAnnounced() {
        Branch theirs = branchOf(UUID.randomUUID());

        assertError(() -> service.createRoom(provider, "VN", theirs.getBranchId(), createRoom(Money.usd(1), null)),
                CommonErrorCode.FORBIDDEN);
        assertError(() -> service.createBranch(provider, create("TH", "Bangkok")), CommonErrorCode.VALIDATION_ERROR);
        org.mockito.Mockito.verifyNoInteractions(events);
    }

    private Branch branchOf(UUID owner) {
        Branch branch = new Branch(UUID.randomUUID(), owner, "VN");
        when(repository.findByBranchIdAndArchivedFalse(branch.getBranchId())).thenReturn(Optional.of(branch));
        return branch;
    }

    private static RoomRequests.Create createRoom(Money price, List<Amenity> amenities) {
        return new RoomRequests.Create("Deluxe Double", RoomType.DOUBLE_BED, 2, 5, price, "River view",
                new BigDecimal("24.5"), 1, amenities);
    }

    private static void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(expected);
    }

    private static BranchRequests.Create create(String country, String city) {
        return new BranchRequests.Create("Riverside", null, "12 Nguyen Phuc Chu", city, country, "+84901234567",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
    }
}
