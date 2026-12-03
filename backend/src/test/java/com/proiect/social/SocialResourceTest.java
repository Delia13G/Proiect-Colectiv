package com.proiect.social;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.hasSize;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.RegisterRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.common.LensType;
import com.proiect.dating.DatingPreference;
import com.proiect.media.MediaAsset;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class SocialResourceTest {

    @BeforeEach
    @Transactional
    public void cleanup() {
        MediaAsset.deleteAll();
        PasswordResetToken.deleteAll();
        ProfilePhoto.deleteAll();
        Lens.deleteAll();
        DatingPreference.deleteAll();
        Profile.deleteAll();
        User.deleteAll();
    }

    @Test
    public void testExploreHaversineDistanceFiltering() {
        // Register User 1
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest("user1", "User", "One", "user1@example.com", "user1@stud.ubbcluj.ro", "0721000001", "Password123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        // Register User 2 (Nearby)
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest("user2", "User", "Two", "user2@example.com", "user2@stud.ubbcluj.ro", "0721000002", "Password123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        // Register User 3 (Far away)
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest("user3", "User", "Three", "user3@example.com", "user3@stud.ubbcluj.ro", "0721000003", "Password123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        // Set coordinates for profiles in transaction
        setProfileCoordinates();

        // Login as User 1
        String token1 = given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest("user1@example.com", "Password123!", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract().path("token");

        // Explore with maxDistanceKm = 10 -> Should include User 2 (approx 2 km away), exclude User 3 (approx 100+ km away)
        given()
            .header("Authorization", "Bearer " + token1)
        .when()
            .get("/api/social/explore?maxDistanceKm=10.0")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].username", is("user2"));
    }

    @Transactional
    public void setProfileCoordinates() {
        User u1 = User.find("email", "user1@example.com").firstResult();
        User u2 = User.find("email", "user2@example.com").firstResult();
        User u3 = User.find("email", "user3@example.com").firstResult();

        // User 1 at Cluj-Napoca center (46.7712, 23.5936)
        u1.latitude = 46.7712;
        u1.longitude = 23.5936;
        u1.persist();

        // User 2 nearby (approx 2 km away: 46.7850, 23.6000)
        u2.latitude = 46.7850;
        u2.longitude = 23.6000;
        u2.persist();

        // User 3 far away (e.g. Bucharest: 44.4268, 26.1025)
        u3.latitude = 44.4268;
        u3.longitude = 26.1025;
        u3.persist();
    }
}
