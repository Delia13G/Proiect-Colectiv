package com.proiect.profile;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.auth.RegisterRequest;
import com.proiect.dating.DatingPreference;
import com.proiect.dating.UserBlock;
import com.proiect.media.MediaAsset;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class ProfileAndLensResourceTest {

    @BeforeEach
    @Transactional
    public void cleanup() {
        UserBlock.deleteAll();
        MediaAsset.deleteAll();
        PasswordResetToken.deleteAll();
        ProfilePhoto.deleteAll();
        Lens.deleteAll();
        DatingPreference.deleteAll();
        Profile.deleteAll();
        User.deleteAll();
    }

    private record TestAccount(Long userId, String token, Long proProfileId) {
    }

    private TestAccount createAndLogin(String username, String email, String studentEmail) {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest(username, "First", "Last", email, studentEmail, null, "SecurePass123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        var loginResp = given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest(email, "SecurePass123!", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract();

        String token = loginResp.path("token");
        Number userIdNum = loginResp.path("userId");
        Long userId = userIdNum.longValue();

        Number proProfileIdNum = given()
            .header("Authorization", "Bearer " + token)
        .when()
            .get("/api/profiles/me/PRO")
        .then()
            .statusCode(200)
            .extract().path("id");

        return new TestAccount(userId, token, proProfileIdNum.longValue());
    }

    @Test
    public void testUnauthenticatedAccessIsRejectedAndLensesNeverLeakPasswordHash() {
        // Bug #2: protected endpoints must reject anonymous callers with 401
        given().when().get("/api/lenses").then().statusCode(401);
        given().when().get("/api/profiles/me").then().statusCode(401);
        given().when().get("/api/users/me").then().statusCode(401);

        TestAccount alice = createAndLogin("alice", "alice@example.com", "alice@stud.ubbcluj.ro");

        // Bug #1 & Bug #4: /api/lenses returns canonical PRO/SOCIAL/DATE DTOs without passwordHash
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/lenses")
        .then()
            .statusCode(200)
            .body("$", hasSize(3))
            .body("lensType", hasItems("PRO", "SOCIAL", "DATE"))
            .body(not(containsString("passwordHash")))
            .body(not(containsString("password")));
    }

    @Test
    public void testCrossUserProfileAndLensMutationsReturnForbidden() {
        TestAccount alice = createAndLogin("alice_owner", "alice.owner@example.com", null);
        TestAccount bob = createAndLogin("bob_attacker", "bob.attacker@example.com", null);

        // Bug #2: Bob must NOT be allowed to mutate Alice's profile session or lenses
        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new SessionStateRequest(alice.proProfileId(), "hacked"))
        .when()
            .put("/api/profiles/active")
        .then()
            .statusCode(403);

        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new LensPreferencesRequest(List.of("PRO")))
        .when()
            .put("/api/profiles/" + alice.proProfileId() + "/lenses")
        .then()
            .statusCode(403);

        // Alice mutating her OWN profile succeeds
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new SessionStateRequest(alice.proProfileId(), "active-workspace"))
        .when()
            .put("/api/profiles/active")
        .then()
            .statusCode(200)
            .body("sessionState", is("active-workspace"));

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new LensPreferencesRequest(List.of("PRO", "SOCIAL")))
        .when()
            .put("/api/profiles/" + alice.proProfileId() + "/lenses")
        .then()
            .statusCode(200)
            .body("lensType", hasItems("PRO", "SOCIAL"))
            .body(not(containsString("passwordHash")));
    }

    @Test
    public void testUserAndMultiLensProfileCrudAndPausedDateVisibility() {
        TestAccount alice = createAndLogin("alice_crud", "alice.crud@example.com", null);
        TestAccount bob = createAndLogin("bob_viewer", "bob.viewer@example.com", null);

        // Update user details
        UpdateUserRequest userUpdate = new UpdateUserRequest(
            null,
            "Alice",
            "Popescu",
            "alice.popescu@stud.utcluj.ro",
            "+40744111222",
            LocalDate.of(2004, 5, 10),
            "/api/media/avatar-1",
            null,
            "Cluj-Napoca",
            46.7712,
            23.6236
        );

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(userUpdate)
        .when()
            .put("/api/users/me")
        .then()
            .statusCode(200)
            .body("firstName", is("Alice"))
            .body("isStudent", is(true))
            .body("university", is("UTCN"))
            .body("city", is("Cluj-Napoca"))
            .body(not(containsString("passwordHash")));

        // Update presence status
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new UpdatePresenceStatusRequest("BUSY"))
        .when()
            .put("/api/users/me/status")
        .then()
            .statusCode(200)
            .body("presenceStatus", is("BUSY"));

        // Update PRO profile with skills, links, photos
        UpdateProfileRequest proUpdate = new UpdateProfileRequest(
            "Backend engineer building Quarkus APIs.",
            "Backend Developer",
            "UTCN CS",
            "Student",
            null,
            "it",
            true,
            false,
            "Currently building",
            "Cliq Multi-Lens API",
            List.of("Java", "Quarkus", "PostgreSQL"),
            List.of("Distributed Systems"),
            List.of("UTCN", "AC"),
            List.of(new ProfileLinkDto("GitHub", "https://github.com/alice")),
            List.of(new UpdateProfileRequest.ProfilePhotoInput(null, "https://example.com/p1.jpg", 0, true))
        );

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(proUpdate)
        .when()
            .put("/api/profiles/me/PRO")
        .then()
            .statusCode(200)
            .body("role", is("Backend Developer"))
            .body("availableForInternship", is(true))
            .body("skills", hasItems("Java", "Quarkus", "PostgreSQL"))
            .body("links", hasSize(1))
            .body("photos", hasSize(1));

        // Bob can view Alice's PRO profile
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/users/" + alice.userId() + "/profile/PRO")
        .then()
            .statusCode(200)
            .body("role", is("Backend Developer"))
            .body("university", is("UTCN"));

        // Alice pauses her DATE profile -> Bob receives 404, Alice still sees it
        UpdateProfileRequest pauseDate = new UpdateProfileRequest(
            null, null, null, null, null, null, null, true, null, null, null, null, null, null, null
        );
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(pauseDate)
        .when()
            .put("/api/profiles/me/DATE")
        .then()
            .statusCode(200)
            .body("isPaused", is(true));

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/users/" + alice.userId() + "/profile/DATE")
        .then()
            .statusCode(404);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/users/" + alice.userId() + "/profile/DATE")
        .then()
            .statusCode(200)
            .body("isPaused", is(true));
    }

    @Test
    public void testUserBlockListEndpoints() {
        given().when().get("/api/users/me/blocks").then().statusCode(401);
        given().when().post("/api/users/blocks/1").then().statusCode(401);
        given().when().delete("/api/users/blocks/1").then().statusCode(401);

        TestAccount alice = createAndLogin("alice_blocker", "alice.blocker@example.com", null);
        TestAccount bob = createAndLogin("bob_blocked", "bob.blocked@example.com", null);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/users/me/blocks")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));

        // Self-block rejected with 400
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/users/blocks/" + alice.userId())
        .then()
            .statusCode(400);

        // Missing user returns 404
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/users/blocks/999999")
        .then()
            .statusCode(404);

        // Block Bob (and verify idempotency)
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/users/blocks/" + bob.userId())
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/users/blocks/" + bob.userId())
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/users/me/blocks")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].userId", is(bob.userId().intValue()))
            .body("[0].username", is("bob_blocked"))
            .body(not(containsString("passwordHash")));

        // Unblock Bob (and verify idempotency)
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/users/blocks/" + bob.userId())
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/users/blocks/" + bob.userId())
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/users/me/blocks")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));
    }
}
