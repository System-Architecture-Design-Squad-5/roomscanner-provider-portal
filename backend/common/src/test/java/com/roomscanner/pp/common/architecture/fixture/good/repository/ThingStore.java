package com.roomscanner.pp.common.architecture.fixture.good.repository;

import com.roomscanner.pp.common.architecture.fixture.good.domain.Thing;

public class ThingStore {
    public Thing find() {
        return new Thing();
    }
}
