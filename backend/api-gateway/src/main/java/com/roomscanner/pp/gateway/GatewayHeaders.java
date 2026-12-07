package com.roomscanner.pp.gateway;

/** Headers the gateway sets for the services. Services trust them because only the gateway is reachable. */
public final class GatewayHeaders {

    /** The authenticated provider's ID, from the access token's {@code sub}. Incoming copies are removed. */
    public static final String PROVIDER_ID = "X-Provider-Id";

    /** Business-flow trace ID, created here if the client did not send one. */
    public static final String TRACE_ID = "X-Trace-Id";

    private GatewayHeaders() {
    }
}
