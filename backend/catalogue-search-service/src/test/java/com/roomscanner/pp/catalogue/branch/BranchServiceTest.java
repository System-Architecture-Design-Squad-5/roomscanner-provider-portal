package com.roomscanner.pp.catalogue.branch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** The branch rules, without a database. */
class BranchServiceTest {

    private final UUID provider = UUID.randomUUID();
    private BranchRepository repository;
    private BranchService service;

    @BeforeEach
    void setUp() {
        repository = mock(BranchRepository.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        service = new BranchService(repository, tx);
    }

    @Test
    void createSavesInTheCountryShardWithItsTimeZone() {
        AtomicReference<String> shardUsed = new AtomicReference<>();
        when(repository.save(any())).thenAnswer(inv -> {
            shardUsed.set(ShardContext.current());
            return inv.getArgument(0);
        });

        BranchResponse created = service.create(provider, create("vn", "  Hoi An "));

        assertThat(shardUsed.get()).isEqualTo("shard_vn");
        assertThat(created.providerId()).isEqualTo(provider);
        assertThat(created.location().country()).isEqualTo("VN");
        assertThat(created.location().city()).isEqualTo("Hoi An");
        assertThat(created.location().timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
    }

    @Test
    void countryOutsideTheSubRegionIsRejected() {
        assertThatThrownBy(() -> service.create(provider, create("TH", "Bangkok")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_ERROR);
        verify(repository, never()).save(any());
    }

    @Test
    void singaporeBranchMustBeInSingapore() {
        assertThatThrownBy(() -> service.create(provider, create("SG", "Johor Bahru")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    void anotherProvidersBranchCannotBeEdited() {
        Branch someoneElses = new Branch(UUID.randomUUID(), UUID.randomUUID(), "VN");
        when(repository.findById(someoneElses.getBranchId())).thenReturn(Optional.of(someoneElses));

        BranchRequests.Update rename = new BranchRequests.Update("Mine now", null, null, null, null, null, null);

        assertThatThrownBy(() -> service.update(provider, someoneElses.getBranchId(), rename))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        verify(repository, never()).save(any());
    }

    @Test
    void unknownBranchIsNotFound() {
        when(repository.findById(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(provider, UUID.randomUUID()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode())
                .isEqualTo(CommonErrorCode.RESOURCE_NOT_FOUND);
    }

    private static BranchRequests.Create create(String country, String city) {
        return new BranchRequests.Create("Riverside", null, "12 Nguyen Phuc Chu", city, country, "+84901234567",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
    }
}
