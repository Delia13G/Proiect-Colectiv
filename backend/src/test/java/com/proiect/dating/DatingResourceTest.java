package com.proiect.dating;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proiect.auth.AuthService;
import com.proiect.auth.LoginRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.auth.RegisterRequest;
import com.proiect.media.MediaAsset;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import static io.restassured.RestAssured.given;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class DatingResourceTest {

    @Inject
    AuthService authService;

    @BeforeEach
    @Transactional
    public void cleanup() {
        DatingMatch.deleteAll();
        DatingSwipe.deleteAll();
        DatingPreference.deleteAll();
        MediaAsset.deleteAll();
        PasswordResetToken.deleteAll();
        ProfilePhoto.deleteAll();
        Lens.deleteAll();
        Profile.deleteAll();
        User.deleteAll();
    }

    private String registerAndLogin(String username, String email, String studentEmail) {
        RegisterRequest reg = new RegisterRequest(
            username,
            "Test",
            "User",
            email,
            studentEmail,
            "0721123456",
            "SecurePass123!"
        );
        given()
            .contentType(ContentType.JSON)
            .body(reg)
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        LoginRequest login = new LoginRequest(email, "SecurePass123!", false);
        return given()
            .contentType(ContentType.JSON)
            .body(login)
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract().path("token");
    }

    @Test
    public void testPutPreferencesForbiddenForNonStudents() {
        String token = registerAndLogin("nonstudent", "nonstudent@example.com", null);

       DatingService.DatingPreferencesDto prefs = new DatingService.DatingPreferencesDto(
        20, 25, 30, java.util.List.of(), true, false, false 
        );

        given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(prefs)
        .when()
            .put("/api/dating/preferences")
        .then()
            .statusCode(403);
    }

    @Test
    public void testDiscoveryExclusions() {
        // User A (current user)
        String tokenA = registerAndLogin("userA", "usera@example.com", "usera@stud.ubbcluj.ro");
        User userA = User.find("email", "usera@example.com").firstResult();

        // User B (paused profile)
        String tokenB = registerAndLogin("userB", "userb@example.com", "userb@stud.ubbcluj.ro");
        User userB = User.find("email", "userb@example.com").firstResult();
        setPaused(userB.id, true);

        // User C (already swiped by A)
        String tokenC = registerAndLogin("userC", "userc@example.com", "userc@stud.ubbcluj.ro");
        User userC = User.find("email", "userc@example.com").firstResult();

        // User D (already matched with A)
        String tokenD = registerAndLogin("userD", "userd@example.com", "userd@stud.ubbcluj.ro");
        User userD = User.find("email", "userd@example.com").firstResult();

        // User E (valid candidate)
        String tokenE = registerAndLogin("userE", "usere@example.com", "usere@stud.ubbcluj.ro");
        User userE = User.find("email", "usere@example.com").firstResult();

        // Setup swipe from A to C
        swipeUser(tokenA, userC.id, "PASS");

        // Setup match between A and D
        createMatch(userA.id, userD.id);

        // Call GET /api/dating/discovery as User A
        List discoveryList = given()
            .header("Authorization", "Bearer " + tokenA)
        .when()
            .get("/api/dating/discovery")
        .then()
            .statusCode(200)
            .extract().as(List.class);

        assertNotNull(discoveryList);
        List<Long> discoveredIds = discoverIds(discoveryList);
        
        assertFalse(discoveredIds.contains(userA.id), "Should exclude self");
        assertFalse(discoveredIds.contains(userB.id), "Should exclude paused profiles");
        assertFalse(discoveredIds.contains(userC.id), "Should exclude swiped profiles");
        assertFalse(discoveredIds.contains(userD.id), "Should exclude matched profiles");
        assertTrue(discoveredIds.contains(userE.id), "Should include valid discovery candidate");
    }

    @Test
    public void testAtomicMatchAndChatCreationOnReciprocalLike() {
        String tokenA = registerAndLogin("matchA", "matcha@example.com", "matcha@stud.ubbcluj.ro");
        User userA = User.find("email", "matcha@example.com").firstResult();

        String tokenB = registerAndLogin("matchB", "matchb@example.com", "matchb@stud.ubbcluj.ro");
        User userB = User.find("email", "matchb@example.com").firstResult();

        // User A likes User B
        var swipeReq = new DatingService.SwipeRequest(userB.id, "LIKE");
        var result1 = given()
            .header("Authorization", "Bearer " + tokenA)
            .contentType(ContentType.JSON)
            .body(swipeReq)
        .when()
            .post("/api/dating/swipes")
        .then()
            .statusCode(200)
            .extract().as(DatingService.SwipeResultDto.class);

        assertFalse(result1.matched());

        // User B likes User A (reciprocal like)
        var swipeReqB = new DatingService.SwipeRequest(userA.id, "LIKE");
        var result2 = given()
            .header("Authorization", "Bearer " + tokenB)
            .contentType(ContentType.JSON)
            .body(swipeReqB)
        .when()
            .post("/api/dating/swipes")
        .then()
            .statusCode(200)
            .extract().as(DatingService.SwipeResultDto.class);

        assertTrue(result2.matched());
        assertNotNull(result2.matchId());
        assertNotNull(result2.chatId());

        // Verify match exists in GET /api/dating/matches for User A
        List matches = given()
            .header("Authorization", "Bearer " + tokenA)
        .when()
            .get("/api/dating/matches")
        .then()
            .statusCode(200)
            .extract().as(List.class);

        assertEquals(1, matches.size());
    }

    @Transactional
    public void setPaused(Long userId, boolean paused) {
        User user = User.findById(userId);
        DatingPreference pref = DatingPreference.find("user", user).firstResult();
        if (pref == null) {
            pref = new DatingPreference();
            pref.user = user;
            pref.minAge = 18;
            pref.maxAge = 35;
            pref.maxDistanceKm = 50;
        }
        pref.isPaused = paused;
        pref.persist();
    }

    @Transactional
    public void swipeUser(String token, Long targetId, String direction) {
        var req = new DatingService.SwipeRequest(targetId, direction);
        given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(req)
        .when()
            .post("/api/dating/swipes")
        .then()
            .statusCode(200);
    }

    @Transactional
    public void createMatch(Long u1, Long u2) {
        DatingMatch match = new DatingMatch();
        match.userOneId = Math.min(u1, u2);
        match.userTwoId = Math.max(u1, u2);
        match.persist();
    }

    @SuppressWarnings("unchecked")
    private List<Long> discoverIds(List discoveryList) {
        List<Long> ids = new java.util.ArrayList<>();
        for (Object obj : discoveryList) {
            if (obj instanceof java.util.Map map) {
                Object idObj = map.get("id");
                if (idObj instanceof Number num) {
                    ids.add(num.longValue());
                }
            }
        }
        return ids;
    }
}
