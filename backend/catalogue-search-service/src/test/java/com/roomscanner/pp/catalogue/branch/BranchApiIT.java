do package com.roomscanner.pp.catalogue.branch;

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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The branch endpoints against a real PostgreSQL with both shards (PP-ROOM-S01). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class BranchApiIT {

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
    void providerCreatesBranchesInBothCountriesAndListsOnlyItsOwn() throws Exception {
        String provider = UUID.randomUUID().toString();
        create(provider, branch("Saigon Central", "Ho Chi Minh City", "VN")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.location.timeZone").value("Asia/Ho_Chi_Minh"));
        create(provider, branch("Marina Stay", "singapore", "SG")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.location.city").value("Singapore"));

        mvc.perform(get("/branches").header("X-Provider-Id", provider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].branchName").value("Marina Stay"))
                .andExpect(jsonPath("$[1].branchName").value("Saigon Central"));

        mvc.perform(get("/branches").header("X-Provider-Id", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void ownerEditsTheBranchAndOthersCannot() throws Exception {
        String owner = UUID.randomUUID().toString();
        String body = create(owner, branch("Old Name", "Da Nang", "VN"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.branchId");

        mvc.perform(patch("/branches/" + id).header("X-Provider-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"branchName\":\"New Name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branchName").value("New Name"))
                .andExpect(jsonPath("$.location.city").value("Da Nang"));

        mvc.perform(patch("/branches/" + id).header("X-Provider-Id", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"branchName\":\"Stolen\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String provider = UUID.randomUUID().toString();
        create(provider, branch("Bangkok Inn", "Bangkok", "TH"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        create(provider, branch("", "Hoi An", "VN"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/branches").contentType(MediaType.APPLICATION_JSON)
                        .content(branch("No Header", "Hoi An", "VN")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/branches/" + UUID.randomUUID()).header("X-Provider-Id", provider))
                .andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.ResultActions create(String provider, String json) throws Exception {
        return mvc.perform(post("/branches").header("X-Provider-Id", provider)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String branch(String name, String city, String country) {
        return """
                {"branchName":"%s","addressLine":"1 Main Street","city":"%s","country":"%s",
                 "branchPhone":"+84901234567","checkInTime":"14:00","checkOutTime":"12:00"}
                """.formatted(name, city, country);
    }
}
