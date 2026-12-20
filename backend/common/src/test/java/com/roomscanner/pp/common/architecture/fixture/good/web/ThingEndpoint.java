package com.roomscanner.pp.common.architecture.fixture.good.web;

import com.roomscanner.pp.common.architecture.fixture.good.application.ThingService;

public class ThingEndpoint {
    private final ThingService service = new ThingService();

    public String get() {
        return service.name();
    }
}
