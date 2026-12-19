package com.roomscanner.pp.catalogue.application;

import com.roomscanner.pp.catalogue.application.dto.BranchRequests;
import com.roomscanner.pp.catalogue.application.dto.BranchResponse;
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.domain.BranchCountry;
import com.roomscanner.pp.catalogue.repository.BranchRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * RoomService (component diagram T45): creates and updates branches (PP-ROOM-S01); rooms and archive follow in
 * #195/#239. Every request names its country, so each call opens exactly one shard (report §4.2, BE-M07).
 *
 * <p>Transactions use {@link TransactionTemplate} rather than {@code @Transactional}: the shard must be chosen
 * before the transaction takes its connection, and the shard is only known inside these methods.
 */
@Service
public class RoomService {

    private final BranchRepository branches;
    private final TransactionTemplate tx;

    public RoomService(BranchRepository branches, TransactionTemplate tx) {
        this.branches = branches;
        this.tx = tx;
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

        return BranchResponse.of(ShardContext.call(country.shard(), () -> branches.save(branch)));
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
                .orElseThrow(() -> notFound(branchId));
        checkOwner(providerId, branch);
        return BranchResponse.of(branch);
    }

    public BranchResponse updateBranch(UUID providerId, String countryCode, UUID branchId,
                                       BranchRequests.Update request) {
        BranchCountry country = country(countryCode);
        String city = request.city() == null ? null : checkCity(country, request.city());

        Branch saved = ShardContext.call(country.shard(), () -> tx.execute(status -> {
            Branch branch = branches.findByBranchIdAndArchivedFalse(branchId).orElseThrow(() -> notFound(branchId));
            checkOwner(providerId, branch);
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
        return BranchResponse.of(saved);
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

    private static void checkOwner(UUID providerId, Branch branch) {
        if (!branch.getProviderId().equals(providerId)) {
            throw new ApiException(CommonErrorCode.FORBIDDEN, "This branch belongs to another provider");
        }
    }

    private static ApiException notFound(UUID branchId) {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Branch " + branchId + " not found");
    }

    private static ApiException invalid(String field, String issue) {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, field + " " + issue,
                List.of(new ErrorDetail(field, issue)));
    }
}
