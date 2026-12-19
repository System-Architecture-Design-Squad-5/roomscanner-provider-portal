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
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.repository.BranchRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorCode;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** RoomService branch rules, without a database. */
class RoomServiceTest {

    private final UUID provider = UUID.randomUUID();
    private final List<String> shardsUsed = new ArrayList<>();
    private BranchRepository repository;
    private RoomService service;

    @BeforeEach
    void setUp() {
        repository = mock(BranchRepository.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        service = new RoomService(repository, tx);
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
