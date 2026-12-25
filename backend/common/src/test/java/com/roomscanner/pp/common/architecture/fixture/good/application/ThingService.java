package com.roomscanner.pp.common.architecture.fixture.good.application;

import com.roomscanner.pp.common.architecture.fixture.good.repository.ThingStore;

public class ThingService {
    private final ThingStore store = new ThingStore();

    public String name() {
        return store.find().toString();
    }
}
