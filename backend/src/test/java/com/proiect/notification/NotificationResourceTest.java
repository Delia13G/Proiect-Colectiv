package com.proiect.notification;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.auth.RegisterRequest;
import com.proiect.common.LensType;
import com.proiect.common.NoOpNotificationPublisher;
import com.proiect.common.NotificationPublisher;
import com.proiect.dating.DatingPreference;
import com.proiect.media.MediaAsset;
import com.proiect.pro.ProConnection;
import com.proiect.pro.ProOpportunity;
import com.proiect.pro.ProOpportunityApplication;
import com.proiect.pro.ProProject;
import com.proiect.pro.ProProjectMember;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class NotificationResourceTest {

    @Inject
    NotificationPublisher notificationPublisher;

    private record TestUser(Long id, String token) {
    }

    @BeforeEach
    @AfterEach
    @Transactional
    public void cleanup() {
        Notification.deleteAll();
        ProOpportunityApplication.deleteAll();
        ProOpportunity.deleteAll();
        ProProjectMember.deleteAll();
        ProProject.deleteAll();
        ProConnection.deleteAll();
        MediaAsset.deleteAll();
        PasswordResetToken.deleteAll();
        ProfilePhoto.deleteAll();
        Lens.deleteAll();
        DatingPreference.deleteAll();
        Profile.deleteAll();
        User.deleteAll();
    }

    private TestUser registerAndLogin(String username, String email) {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest(username, "First", "Last", email, null, null, "SecurePass123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        var resp = given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest(email, "SecurePass123!", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract();

        Number idNum = resp.path("userId");
        return new TestUser(idNum.longValue(), resp.path("token"));
    }

    @Test
    public void testLiveNotificationPublisherAndCrossLensUnreadAndReadFlows() {
        assertFalse(notificationPublisher instanceof NoOpNotificationPublisher);
        assertInstanceOf(NotificationService.class, notificationPublisher);

        given().when().get("/api/notifications/unread").then().statusCode(401);

        TestUser alice = registerAndLogin("notif_alice", "notif.alice@example.com");
        TestUser bob = registerAndLogin("notif_bob", "notif.bob@example.com");

        notificationPublisher.publish(alice.id(), LensType.DATE, "NEW_MATCH", "It's a match!", "You matched.", "m-1");
        notificationPublisher.publish(alice.id(), LensType.SOCIAL, "SQUAD_JOIN", "Squad update", "Vlad joined.", "s-1");
        notificationPublisher.publish(alice.id(), LensType.SOCIAL, "WAVE", "New wave", "Elena waved.", "s-2");
        notificationPublisher.publish(alice.id(), LensType.PRO, "PITCH", "New pitch 1", "Body 1", "p-1");
        notificationPublisher.publish(alice.id(), LensType.PRO, "PITCH", "New pitch 2", "Body 2", "p-2");
        notificationPublisher.publish(alice.id(), LensType.PRO, "JOB_APP", "New applicant", "Body 3", "p-3");
        notificationPublisher.publish(bob.id(), LensType.PRO, "PITCH", "Bob pitch", "For Bob", "b-1");

        // Verify exact per-lens unread counts for Alice and Bob
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("DATE", is(1))
            .body("SOCIAL", is(2))
            .body("PRO", is(3));

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("DATE", is(0))
            .body("SOCIAL", is(0))
            .body("PRO", is(1));

        // Bodyless POST /api/notifications/mark-read/PRO clears only Alice's PRO notifications
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/notifications/mark-read/PRO")
        .then()
            .statusCode(200)
            .body("DATE", is(1))
            .body("SOCIAL", is(2))
            .body("PRO", is(0));

        // Bob's PRO unread count remains untouched
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("PRO", is(1));

        // List unread SOCIAL notifications for Alice
        Number socialNotifIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", "SOCIAL")
            .queryParam("unreadOnly", true)
        .when()
            .get("/api/notifications")
        .then()
            .statusCode(200)
            .body("items", hasSize(2))
            .body("totalItems", is(2))
            .extract().path("items[0].id");
        Long socialNotifId = socialNotifIdNum.longValue();

        // Bob cannot mark Alice's notification as read -> 403 Forbidden
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .put("/api/notifications/" + socialNotifId + "/read")
        .then()
            .statusCode(403);

        // Alice marks single SOCIAL notification as read -> SOCIAL unread drops from 2 to 1
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .put("/api/notifications/" + socialNotifId + "/read")
        .then()
            .statusCode(200)
            .body("isRead", is(true));

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("DATE", is(1))
            .body("SOCIAL", is(1))
            .body("PRO", is(0));
    }
}
