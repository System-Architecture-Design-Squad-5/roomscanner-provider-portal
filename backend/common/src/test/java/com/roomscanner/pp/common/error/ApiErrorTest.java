package com.roomscanner.pp.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.support.TestJson;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApiErrorTest {

    private final ObjectMapper mapper = TestJson.envelopeJson().mapper();

    @Test
    void matchesTheContractErrorBodyIncludingOperationFields() throws Exception {
        ApiError error = ApiError.of(CommonErrorCode.VALIDATION_ERROR, "Requested room quantity (4) must not exceed 3.",
                List.of(new ErrorDetail("quantity", "must be <= adults + children")),
                "0b6f8f4c-5a5e-4c55-8a39-31b2f1b9b0a7", Instant.parse("2026-11-20T11:00:00Z"))
                .with("refundRequiredByPayer", true);

        JsonNode json = mapper.readTree(mapper.writeValueAsString(new ErrorBody(error)));

        assertThat(json.toString()).isEqualTo("""
                {"error":{"code":"VALIDATION_ERROR","httpStatus":400,\
                "message":"Requested room quantity (4) must not exceed 3.",\
                "details":[{"field":"quantity","issue":"must be <= adults + children"}],\
                "requestId":"0b6f8f4c-5a5e-4c55-8a39-31b2f1b9b0a7","timestamp":"2026-11-20T11:00:00Z",\
                "refundRequiredByPayer":true}}""");

        ApiError back = mapper.treeToValue(json, ErrorBody.class).error();
        assertThat(back.getCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(back.getExtensions()).containsEntry("refundRequiredByPayer", true);
    }

    @Test
    void onlyServerOverloadAndTimeoutAreRetryable() {
        assertThat(CommonErrorCode.SERVICE_UNAVAILABLE.retryable()).isTrue();
        assertThat(CommonErrorCode.UPSTREAM_TIMEOUT.retryable()).isTrue();
        assertThat(CommonErrorCode.STATE_CONFLICT.retryable()).isFalse();
        assertThat(CommonErrorCode.INTERNAL_ERROR.retryable()).isFalse();
    }
}
