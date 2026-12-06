package com.roomscanner.pp.common.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Takes the trace ID from the {@value TraceContext#HEADER} header (set by the gateway) or starts a new one,
 * puts it in the MDC for the request and echoes it in the response header.
 */
public class TraceIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UUID traceId = TraceContext.parse(request.getHeader(TraceContext.HEADER));
        if (traceId == null) {
            traceId = UUID.randomUUID();
        }
        TraceContext.set(traceId);
        response.setHeader(TraceContext.HEADER, traceId.toString());
        try {
            chain.doFilter(request, response);
        } finally {
            TraceContext.clear();
        }
    }
}
