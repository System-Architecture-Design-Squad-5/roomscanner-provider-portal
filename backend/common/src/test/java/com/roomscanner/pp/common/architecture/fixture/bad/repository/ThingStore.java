package com.roomscanner.pp.common.architecture.fixture.bad.repository;

import com.roomscanner.pp.common.architecture.fixture.bad.domain.Thing;

public class ThingStore {
    public Thing find() {
        return new Thing();
    }
}
