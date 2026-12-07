package com.roomscanner.pp.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"EUREKA_USER=eureka", "EUREKA_PASSWORD=test-password"})
@ActiveProfiles("test")
class DiscoveryServerTest {

    @Autowired
    TestRestTemplate rest;

    @Test
    void dashboardNeedsThePassword() {
        assertThat(rest.getForEntity("/", String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(rest.withBasicAuth("eureka", "wrong").getForEntity("/", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(rest.withBasicAuth("eureka", "test-password").getForEntity("/", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void clientsCanRegisterWithBasicAuthAndNoCsrfToken() {
        String body = """
                {"instance":{"instanceId":"localhost:test-service:9999","hostName":"localhost","app":"TEST-SERVICE",
                "ipAddr":"127.0.0.1","status":"UP","port":{"$":9999,"@enabled":"true"},
                "dataCenterInfo":{"@class":"com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo","name":"MyOwn"}}}""";
        var headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        var response = rest.withBasicAuth("eureka", "test-password").postForEntity("/eureka/apps/TEST-SERVICE",
                new org.springframework.http.HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void healthIsPublic() {
        assertThat(rest.getForEntity("/actuator/health", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
