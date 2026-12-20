package com.roomscanner.pp.catalogue.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.roomscanner.pp.catalogue.integration.RoomEventPublisher;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** RoomController against a real PostgreSQL with both shards: branches (PP-ROOM-S01) and rooms (S02, S03, M01). */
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

    /** No broker in this test: RoomEventPublisherKafkaIT covers publishing. */
    @MockitoBean
    RoomEventPublisher events;

    @Test
    void providerCreatesBranchesAndListsEachCountrySeparately() throws Exception {
        String provider = UUID.randomUUID().toString();
        create(provider, branch("Saigon Central", "Ho Chi Minh City", "VN")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.location.timeZone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.checkInTime").value("14:00"))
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

    @Test
    void ownerCreatesListsReadsAndEditsRoomsOfABranch() throws Exception {
        String owner = UUID.randomUUID().toString();
        String branchId = createdBranchId(owner, "VN");

        String body = createRoom(owner, branchId, "VN", room("Deluxe Double", "DOUBLE_BED", 4500,
                "[\"PETS_ALLOWED\",\"FREE_WIFI\"]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.branchId").value(branchId))
                .andExpect(jsonPath("$.pricePerNight.amountMinor").value(4500))
                .andExpect(jsonPath("$.pricePerNight.currency").value("USD"))
                .andExpect(jsonPath("$.amenities[0]").value("FREE_WIFI"))
                .andExpect(jsonPath("$.amenities[1]").value("PETS_ALLOWED"))
                .andReturn().getResponse().getContentAsString();
        String roomId = JsonPath.read(body, "$.roomId");
        createRoom(owner, branchId, "VN", room("Bunk Dorm", "BUNK_BED", 1200, "[]")).andExpect(status().isCreated());

        mvc.perform(get("/branches/" + branchId + "/rooms").param("country", "VN").header(PROVIDER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Bunk Dorm"))
                .andExpect(jsonPath("$[1].name").value("Deluxe Double"));

        mvc.perform(patch("/rooms/" + roomId).param("country", "VN").header(PROVIDER, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalQuantity\":8,\"amenities\":[\"KITCHEN\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(8))
                .andExpect(jsonPath("$.name").value("Deluxe Double"))
                .andExpect(jsonPath("$.amenities.length()").value(1))
                .andExpect(jsonPath("$.amenities[0]").value("KITCHEN"));
        mvc.perform(get("/rooms/" + roomId).param("country", "VN").header(PROVIDER, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(8));
        // Wrong country → looked up in the other shard only → not found
        mvc.perform(get("/rooms/" + roomId).param("country", "SG").header(PROVIDER, owner))
                .andExpect(status().isNotFound());
    }

    @Test
    void anotherProviderCannotTouchTheRoomsOfABranch() throws Exception {
        String owner = UUID.randomUUID().toString();
        String other = UUID.randomUUID().toString();
        String branchId = createdBranchId(owner, "SG");
        String roomId = JsonPath.read(createRoom(owner, branchId, "SG", room("Twin", "SINGLE_TWIN_BED", 9000, "[]"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.roomId");

        createRoom(other, branchId, "SG", room("Sneaky", "DOUBLE_BED", 1, "[]")).andExpect(status().isForbidden());
        mvc.perform(get("/branches/" + branchId + "/rooms").param("country", "SG").header(PROVIDER, other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/rooms/" + roomId).param("country", "SG").header(PROVIDER, other))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/rooms/" + roomId).param("country", "SG").header(PROVIDER, other)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Stolen\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void invalidRoomsAreRejected() throws Exception {
        String owner = UUID.randomUUID().toString();
        String branchId = createdBranchId(owner, "VN");

        createRoom(owner, branchId, "VN", room("Suite", "PENTHOUSE", 4500, "[]"))
                .andExpect(status().isBadRequest());
        createRoom(owner, branchId, "VN", room("Suite", "DOUBLE_BED", 4500, "[\"SAUNA\"]"))
                .andExpect(status().isBadRequest());
        createRoom(owner, branchId, "VN", room("Suite", "DOUBLE_BED", -1, "[]"))
                .andExpect(status().isBadRequest());
        createRoom(owner, branchId, "VN", room("Suite", "DOUBLE_BED", 4500, "[]").replace("\"totalQuantity\":5",
                "\"totalQuantity\":0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("totalQuantity"));
        createRoom(owner, branchId, "VN", room("Suite", "DOUBLE_BED", 4500, "[]").replace("USD", "VND"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("pricePerNight.currency"));
        createRoom(owner, branchId, "SG", room("Suite", "DOUBLE_BED", 4500, "[]"))
                .andExpect(status().isNotFound());
        createRoom(owner, UUID.randomUUID().toString(), "VN", room("Suite", "DOUBLE_BED", 4500, "[]"))
                .andExpect(status().isNotFound());
    }

    private String createdBranchId(String provider, String country) throws Exception {
        String city = country.equals("SG") ? "Singapore" : "Hoi An";
        String body = create(provider, branch("Branch " + country, city, country))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.branchId");
    }

    private ResultActions createRoom(String provider, String branchId, String country, String json)
            throws Exception {
        return mvc.perform(post("/branches/" + branchId + "/rooms").param("country", country)
                .header(PROVIDER, provider).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String room(String name, String roomType, long priceMinor, String amenities) {
        return """
                {"name":"%s","roomType":"%s","maxOccupancy":2,"totalQuantity":5,
                 "pricePerNight":{"amountMinor":%d,"currency":"USD"},"description":"River view",
                 "sizeSqm":24.5,"bedCount":1,"amenities":%s}
                """.formatted(name, roomType, priceMinor, amenities);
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
