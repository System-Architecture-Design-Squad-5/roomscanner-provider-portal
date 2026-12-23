package com.roomscanner.pp.common.architecture.fixture.good.web;

import com.roomscanner.pp.common.architecture.fixture.good.application.ThingService;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ThingEndpoint {
    private final ThingService service = new ThingService();

    public String get() {
        return service.name();
    }
}
