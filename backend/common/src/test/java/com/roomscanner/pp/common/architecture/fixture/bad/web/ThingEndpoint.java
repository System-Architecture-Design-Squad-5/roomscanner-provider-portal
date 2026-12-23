package com.roomscanner.pp.common.architecture.fixture.bad.web;

import com.roomscanner.pp.common.architecture.fixture.bad.domain.Thing;
import com.roomscanner.pp.common.architecture.fixture.bad.repository.ThingStore;
import org.springframework.web.bind.annotation.RestController;

/** Violations: the interface layer uses data access directly and returns an entity. */
@RestController
public class ThingEndpoint {
    private final ThingStore store = new ThingStore();

    public Thing get() {
        return store.find();
    }
}
