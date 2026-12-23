package com.roomscanner.pp.common.architecture.fixture.feature.registration;

import org.springframework.data.repository.Repository;

/** A Spring Data repository in a feature package. */
public interface SignupRepository extends Repository<Object, Long> {

    long count();
}
