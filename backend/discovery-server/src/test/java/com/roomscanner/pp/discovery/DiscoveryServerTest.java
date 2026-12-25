package com.roomscanner.pp.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
        String app = "/eureka/apps/TEST-SERVICE";
        var authenticated = rest.withBasicAuth("eureka", "test-password");
        assertThat(authenticated.postForEntity(app, registration("TEST-SERVICE"), String.class).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        var registered = authenticated.getForEntity(app, String.class);
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(registered.getBody()).contains("fixture:TEST-SERVICE:9999");
    }

    @Test
    void missingAndIncorrectCredentialsCannotAddAnInstance() {
        assertRejectedRegistration(rest, "NO-CREDENTIALS");
        assertRejectedRegistration(rest.withBasicAuth("eureka", "wrong"), "BAD-CREDENTIALS");
    }

    private void assertRejectedRegistration(TestRestTemplate caller, String service) {
        String app = "/eureka/apps/" + service;
        assertThat(caller.postForEntity(app, registration(service), String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(rest.withBasicAuth("eureka", "test-password").getForEntity(app, String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static HttpEntity<String> registration(String service) {
        String body = """
                {"instance":{"instanceId":"fixture:%1$s:9999","hostName":"localhost","app":"%1$s",
                "ipAddr":"127.0.0.1","status":"UP","port":{"$":9999,"@enabled":"true"},
                "dataCenterInfo":{"@class":"com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo","name":"MyOwn"}}}"""
                .formatted(service);
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    @Test
    void healthIsPublic() {
        assertThat(rest.getForEntity("/actuator/health", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
