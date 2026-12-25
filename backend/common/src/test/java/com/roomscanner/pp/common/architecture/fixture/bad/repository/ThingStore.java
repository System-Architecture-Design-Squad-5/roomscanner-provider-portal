package com.roomscanner.pp.common.architecture.fixture.bad.repository;

import com.roomscanner.pp.common.architecture.fixture.bad.domain.Thing;
import org.springframework.stereotype.Repository;

@Repository
public class ThingStore {
    public Thing find() {
        return new Thing();
    }
}
