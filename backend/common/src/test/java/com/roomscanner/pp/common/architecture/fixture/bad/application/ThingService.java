package com.roomscanner.pp.common.architecture.fixture.bad.application;

import com.roomscanner.pp.common.architecture.fixture.bad.web.ThingEndpoint;

/** Violation: the application layer depends on the interface layer. */
public class ThingService {
    public String name(ThingEndpoint caller) {
        return caller.toString();
    }
}
