package com.roomscanner.pp.common.architecture.fixture.good.repository;

import com.roomscanner.pp.common.architecture.fixture.good.domain.Thing;
import org.springframework.stereotype.Repository;

@Repository
public class ThingStore {
    public Thing find() {
        return new Thing();
    }
}
