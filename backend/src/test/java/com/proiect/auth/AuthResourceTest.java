package com.proiect.auth;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.proiect.common.LensType;
import com.proiect.dating.DatingPreference;
import com.proiect.media.MediaAsset;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class AuthResourceTest {

    @Inject
    AuthService authService;

    @Inject
    MockMailbox mailbox;

    @BeforeEach
    @Transactional
    public void cleanup() {
        mailbox.clear();
        MediaAsset.deleteAll();
        PasswordResetToken.deleteAll();
        ProfilePhoto.deleteAll();
        Lens.deleteAll();
        DatingPreference.deleteAll();
        Profile.deleteAll();
        User.deleteAll();
    }

    @Test
    public void testRegisterInitializesAllThreeCanonicalProfilesAndDefaultDatingPreference() {
        RegisterRequest request = new RegisterRequest(
            "student_one",
            "Andreea",
            "Ionescu",
            "Andreea.Test@Example.COM",
            "Andreea.Test@stud.ubbcluj.ro",
            "0721123456",
            "SecurePass123!"
        );

        String body = given()
            .contentType(ContentType.JSON)
            .body(request)
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201)
            .body("email", is("andreea.test@example.com"))
            .body("isStudent", is(true))
            .body("university", is("UBB"))
            .body(not(containsString("passwordHash")))
            .extract().asString();

        assertTrue(body.contains("\"username\":\"student_one\""));

        User saved = User.find("email", "andreea.test@example.com").firstResult();
        assertNotNull(saved);

        List<Profile> profiles = Profile.list("user.id", saved.id);
        assertEquals(3, profiles.size());
        assertTrue(profiles.stream().anyMatch(p -> p.profileType == LensType.PRO));
        assertTrue(profiles.stream().anyMatch(p -> p.profileType == LensType.SOCIAL));
        assertTrue(profiles.stream().anyMatch(p -> p.profileType == LensType.DATE));

        List<Lens> lenses = Lens.list("profile.user.id", saved.id);
        assertEquals(3, lenses.size());

        DatingPreference pref = DatingPreference.find("user.id", saved.id).firstResult();
        assertNotNull(pref);
        assertEquals(18, pref.minAge);
        assertEquals(30, pref.maxAge);
        assertEquals(50, pref.maxDistanceKm);
    }

    @Test
    public void testRegisterFailsForWeakPasswordAndInvalidStudentDomain() {
        RegisterRequest weakPass = new RegisterRequest(
            "weak_user", "weak@gmail.com", null, null, "weakpass"
        );
        given()
            .contentType(ContentType.JSON)
            .body(weakPass)
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(400);

        RegisterRequest invalidStudent = new RegisterRequest(
            "fake_student", "person@gmail.com", "fake@gmail.com", null, "SecurePass123!"
        );
        given()
            .contentType(ContentType.JSON)
            .body(invalidStudent)
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(400);
    }

    @Test
    public void testLoginHandlesMixedCaseEmailWithoutNpeAndSupportsRememberMe() {
        RegisterRequest register = new RegisterRequest(
            "case_user", "MixedCase@Example.com", "mixed@stud.ubbcluj.ro", null, "Parola123!"
        );
        given()
            .contentType(ContentType.JSON)
            .body(register)
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        // Bug #3 regression test: uppercase + leading/trailing whitespace must not throw 500 NPE
        LoginRequest standardLogin = new LoginRequest("  MIXEDCASE@EXAMPLE.COM  ", "Parola123!", false);
        String token = given()
            .contentType(ContentType.JSON)
            .body(standardLogin)
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .body("token", notNullValue())
            .body("isStudent", is(true))
            .body("expiresInSeconds", is(86400))
            .extract().path("token");

        // Remember me = true -> 14 days (1,209,600 seconds)
        LoginRequest rememberLogin = new LoginRequest("mixedcase@example.com", "Parola123!", true);
        given()
            .contentType(ContentType.JSON)
            .body(rememberLogin)
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .body("expiresInSeconds", is(1209600));

        // GET /api/auth/me requires authentication
        given()
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(401);

        given()
            .header("Authorization", "Bearer " + token)
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(200)
            .body("email", is("mixedcase@example.com"))
            .body("isStudent", is(true))
            .body("presenceStatus", is("ONLINE"))
            .body(not(containsString("passwordHash")));

        // Logout transitions presence to OFFLINE
        given()
            .header("Authorization", "Bearer " + token)
        .when()
            .post("/api/auth/logout")
        .then()
            .statusCode(200);

        given()
            .header("Authorization", "Bearer " + token)
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(200)
            .body("presenceStatus", is("OFFLINE"));
    }

    @Test
    public void testForgotResetAndChangePasswordFlows() {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest("reset_user", "reset@example.com", null, null, "InitialPass1!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        // Forgot password endpoint always returns 200 (no email enumeration)
        given()
            .contentType(ContentType.JSON)
            .body(new ForgotPasswordRequest("unknown@example.com"))
        .when()
            .post("/api/auth/forgot-password")
        .then()
            .statusCode(200);

        assertEquals(0, mailbox.getTotalMessagesSent());

        // Registered user receives password reset email via HTTP endpoint
        given()
            .contentType(ContentType.JSON)
            .body(new ForgotPasswordRequest("RESET@EXAMPLE.COM"))
        .when()
            .post("/api/auth/forgot-password")
        .then()
            .statusCode(200);

        List<Mail> sentToUser = mailbox.getMailsSentTo("reset@example.com");
        assertEquals(1, sentToUser.size());
        assertTrue(sentToUser.get(0).getText().contains("/reset-password?token="));

        // Generate real token via service for reset-password integration verification
        Optional<String> rawTokenOpt = authService.requestPasswordReset("RESET@EXAMPLE.COM");
        assertTrue(rawTokenOpt.isPresent());
        String rawToken = rawTokenOpt.get();

        sentToUser = mailbox.getMailsSentTo("reset@example.com");
        assertEquals(2, sentToUser.size());
        assertTrue(sentToUser.get(1).getText().contains(rawToken));

        given()
            .contentType(ContentType.JSON)
            .body(new ResetPasswordRequest(rawToken, "NewResetPass2@"))
        .when()
            .post("/api/auth/reset-password")
        .then()
            .statusCode(200);

        // Token cannot be reused
        given()
            .contentType(ContentType.JSON)
            .body(new ResetPasswordRequest(rawToken, "AnotherPass3#"))
        .when()
            .post("/api/auth/reset-password")
        .then()
            .statusCode(400);

        // Old password rejected, new password succeeds
        given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest("reset@example.com", "InitialPass1!", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(401);

        String token = given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest("reset@example.com", "NewResetPass2@", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract().path("token");

        // Change password with wrong current password fails
        given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(new ChangePasswordRequest("WrongPass1!", "ChangedPass3#"))
        .when()
            .post("/api/auth/change-password")
        .then()
            .statusCode(400);

        // Change password with valid current password succeeds
        given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(new ChangePasswordRequest("NewResetPass2@", "ChangedPass3#"))
        .when()
            .post("/api/auth/change-password")
        .then()
            .statusCode(200);

        given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest("reset@example.com", "ChangedPass3#", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200);
    }
}
