package com.roomscanner.pp.catalogue.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Branch endpoints of RoomController against a real PostgreSQL with both shards (PP-ROOM-S01). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RoomControllerIT {

    private static final String PROVIDER = "X-Provider-Id";

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("CATALOGUE_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("CATALOGUE_DB_USER", POSTGRES::getUsername);
        registry.add("CATALOGUE_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void providerCreatesBranchesAndListsEachCountrySeparately() throws Exception {
        String provider = UUID.randomUUID().toString();
        create(provider, branch("Saigon Central", "Ho Chi Minh City", "VN")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.location.timeZone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.providerId").doesNotExist());
        create(provider, branch("Hanoi Old Quarter", "Hanoi", "VN")).andExpect(status().isCreated());
        create(provider, branch("Marina Stay", "singapore", "SG")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.location.city").value("Singapore"));

        mvc.perform(get("/branches").param("country", "VN").header(PROVIDER, provider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].branchName").value("Hanoi Old Quarter"))
                .andExpect(jsonPath("$[1].branchName").value("Saigon Central"));
        mvc.perform(get("/branches").param("country", "SG").header(PROVIDER, provider))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/branches").param("country", "VN").header(PROVIDER, UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void ownerReadsAndEditsTheBranchAndOthersCannot() throws Exception {
        String owner = UUID.randomUUID().toString();
        String body = create(owner, branch("Old Name", "Da Nang", "VN"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.branchId");

        mvc.perform(get("/branches/" + id).param("country", "VN").header(PROVIDER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branchName").value("Old Name"));
        mvc.perform(patch("/branches/" + id).param("country", "VN").header(PROVIDER, owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"branchName\":\"New Name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branchName").value("New Name"))
                .andExpect(jsonPath("$.location.city").value("Da Nang"));

        mvc.perform(patch("/branches/" + id).param("country", "VN").header(PROVIDER, UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"branchName\":\"Stolen\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        // Wrong country → looked up in the other shard only → not found
        mvc.perform(get("/branches/" + id).param("country", "SG").header(PROVIDER, owner))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String provider = UUID.randomUUID().toString();
        create(provider, branch("Bangkok Inn", "Bangkok", "TH"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        create(provider, branch("", "Hoi An", "VN"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/branches").header(PROVIDER, provider))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("country"));
        mvc.perform(post("/branches").contentType(MediaType.APPLICATION_JSON)
                        .content(branch("No Header", "Hoi An", "VN")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/branches/" + UUID.randomUUID()).param("country", "VN").header(PROVIDER, provider))
                .andExpect(status().isNotFound());
    }

    private ResultActions create(String provider, String json) throws Exception {
        return mvc.perform(post("/branches").header(PROVIDER, provider)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String branch(String name, String city, String country) {
        return """
                {"branchName":"%s","addressLine":"1 Main Street","city":"%s","country":"%s",
                 "branchPhone":"+84901234567","checkInTime":"14:00","checkOutTime":"12:00"}
                """.formatted(name, city, country);
    }
}
