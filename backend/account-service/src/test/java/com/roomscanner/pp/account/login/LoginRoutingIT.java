package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.account.registration.LocalRegistration;
import com.roomscanner.pp.account.registration.RegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class LoginRoutingIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    RegistrationService registration;

    @Autowired
    LoginDirectory directory;

    @ParameterizedTest
    @CsvSource({"' HOTEL@EXAMPLE.COM ', +6501234567, 0", "' ALPHA@EXAMPLE.COM ', +6501234568, 1"})
    void emailAndPhoneUseTheLocationRecordedByRegistration(String email, String phone, int shardNo) {
        var pending = registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                "Provider42!", "Provider42!"));
        var expected = new LoginLocation(pending.providerId(), shardNo);

        assertThat(directory.find(LocalLoginIdentifier.parse(email).orElseThrow())).contains(expected);
        assertThat(directory.find(LocalLoginIdentifier.parse(" " + phone + " ").orElseThrow())).contains(expected);
    }

    @Test
    void returnsEmptyWhenTheGlobalDirectoryHasNoMapping() {
        assertThat(directory.find(LocalLoginIdentifier.parse("missing@example.com").orElseThrow())).isEmpty();
    }
}
