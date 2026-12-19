package com.proiect.common;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.List;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class OpenApiAndCommonTest {

    @Inject
    NotificationPublisher notificationPublisher;

    @Inject
    ChatProvisioningService chatProvisioningService;

    @Inject
    RealtimeEventBus realtimeEventBus;

    @Test
    public void testOpenApiAndSwaggerUiAreAvailable() {
        given()
        .when()
            .get("/q/openapi")
        .then()
            .statusCode(200)
            .body(containsString("Cliq Backend API"))
            .body(containsString("/api/auth/login"))
            .body(containsString("/api/media/upload"));

        given()
        .when()
            .get("/q/swagger-ui")
        .then()
            .statusCode(200);

        given()
        .when()
            .get("/api/test")
        .then()
            .statusCode(200);
    }

    @Test
    public void testHealthEndpointsAreUp() {
        given()
        .when()
            .get("/q/health/live")
        .then()
            .statusCode(200)
            .body("status", is("UP"));

        given()
        .when()
            .get("/q/health/ready")
        .then()
            .statusCode(200)
            .body("status", is("UP"));
    }

    @Test
    public void testStubCdiInterfacesInjectAndExecuteCleanly() {
        assertNotNull(notificationPublisher);
        assertNotNull(chatProvisioningService);
        assertNotNull(realtimeEventBus);

        notificationPublisher.publish(1L, LensType.PRO, "TEST", "Hello", "World", "ref-1");
        assertTrue(chatProvisioningService.ensureDirectChat(LensType.DATE, 1L, 2L, "Hi").isEmpty());
        realtimeEventBus.publishToUsers(List.of(1L, 2L), "PING", LensType.SOCIAL, null, "ok");
    }
}
