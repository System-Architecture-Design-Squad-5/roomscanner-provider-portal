package com.roomscanner.pp.catalogue.branch;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Branch rules (PP-ROOM-S01): a provider creates many branches, only in Vietnam or Singapore, and reads or edits
 * only its own. Each branch lives in the shard of its country, so the shard is set here, before any transaction.
 */
@Service
public class BranchService {

    private final BranchRepository branches;
    private final TransactionTemplate tx;

    public BranchService(BranchRepository branches, TransactionTemplate tx) {
        this.branches = branches;
        this.tx = tx;
    }

    public BranchResponse create(UUID providerId, BranchRequests.Create request) {
        BranchCountry country = BranchCountry.parse(request.country())
                .orElseThrow(() -> invalid("country", "must be VN or SG (the squad's sub-region)"));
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

    /** The provider's branches from every shard, by name. */
    public List<BranchResponse> list(UUID providerId) {
        List<Branch> all = new ArrayList<>();
        for (BranchCountry country : BranchCountry.values()) {
            all.addAll(ShardContext.call(country.shard(),
                    () -> branches.findByProviderIdOrderByBranchNameAsc(providerId)));
        }
        all.sort(Comparator.comparing(Branch::getBranchName, String.CASE_INSENSITIVE_ORDER));
        return all.stream().map(BranchResponse::of).toList();
    }

    public BranchResponse get(UUID providerId, UUID branchId) {
        Located found = locate(branchId);
        checkOwner(providerId, found.branch());
        return BranchResponse.of(found.branch());
    }

    public BranchResponse update(UUID providerId, UUID branchId, BranchRequests.Update request) {
        Located found = locate(branchId);
        checkOwner(providerId, found.branch());
        String city = request.city() == null ? null : checkCity(found.country(), request.city());

        Branch saved = ShardContext.call(found.country().shard(), () -> tx.execute(status -> {
            Branch branch = branches.findById(branchId).orElseThrow(() -> notFound(branchId));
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

    /** The branch ID doesn't say which country it is in, so look in each shard (there are two). */
    private Located locate(UUID branchId) {
        for (BranchCountry country : BranchCountry.values()) {
            Optional<Branch> branch = ShardContext.call(country.shard(), () -> branches.findById(branchId));
            if (branch.isPresent()) {
                return new Located(branch.get(), country);
            }
        }
        throw notFound(branchId);
    }

    private record Located(Branch branch, BranchCountry country) {
    }

    private static ApiException notFound(UUID branchId) {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Branch " + branchId + " not found");
    }

    private static ApiException invalid(String field, String issue) {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, field + " " + issue,
                List.of(new ErrorDetail(field, issue)));
    }
}
