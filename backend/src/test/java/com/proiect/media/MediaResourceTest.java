package com.proiect.media;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.auth.RegisterRequest;
import com.proiect.dating.DatingPreference;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class MediaResourceTest {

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

    private String registerAndLogin(String username, String email) {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest(username, email, null, null, "SecurePass123!"))
        .when()
            .post("/api/auth/register")
        .then()
            .statusCode(201);

        return given()
            .contentType(ContentType.JSON)
            .body(new LoginRequest(email, "SecurePass123!", false))
        .when()
            .post("/api/auth/login")
        .then()
            .statusCode(200)
            .extract().path("token");
    }

    @Test
    public void testUploadDownloadValidationAndOwnerOnlyDelete() {
        byte[] samplePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

        // Upload requires authentication
        given()
            .multiPart("file", "avatar.png", samplePng, "image/png")
        .when()
            .post("/api/media/upload")
        .then()
            .statusCode(401);

        String aliceToken = registerAndLogin("media_alice", "media.alice@example.com");
        String bobToken = registerAndLogin("media_bob", "media.bob@example.com");

        // Valid image upload
        String mediaId = given()
            .header("Authorization", "Bearer " + aliceToken)
            .multiPart("file", "../evil/avatar.png", samplePng, "image/png")
        .when()
            .post("/api/media/upload")
        .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("kind", is("IMAGE"))
            .body("mimeType", is("image/png"))
            .body("fileName", is("avatar.png"))
            .extract().path("id");

        // Download works publicly (for <img>/<audio> tags) and returns exact bytes
        byte[] downloaded = given()
        .when()
            .get("/api/media/" + mediaId)
        .then()
            .statusCode(200)
            .contentType("image/png")
            .extract().asByteArray();
        assertArrayEquals(samplePng, downloaded);

        // Disallowed MIME type rejected
        given()
            .header("Authorization", "Bearer " + aliceToken)
            .multiPart("file", "malware.exe", "MZ".getBytes(StandardCharsets.UTF_8), "application/x-msdownload")
        .when()
            .post("/api/media/upload")
        .then()
            .statusCode(400);

        // Valid audio and PDF uploads succeed
        given()
            .header("Authorization", "Bearer " + aliceToken)
            .multiPart("file", "voice.ogg", "OggS-audio-data".getBytes(StandardCharsets.UTF_8), "audio/ogg")
        .when()
            .post("/api/media/upload")
        .then()
            .statusCode(201)
            .body("kind", is("AUDIO"));

        given()
            .header("Authorization", "Bearer " + aliceToken)
            .multiPart("file", "resume.pdf", "%PDF-1.4".getBytes(StandardCharsets.UTF_8), "application/pdf")
        .when()
            .post("/api/media/upload")
        .then()
            .statusCode(201)
            .body("kind", is("FILE"));

        // Non-owner cannot delete Alice's media
        given()
            .header("Authorization", "Bearer " + bobToken)
        .when()
            .delete("/api/media/" + mediaId)
        .then()
            .statusCode(403);

        // Owner deletes media -> 204, subsequent GET -> 404
        given()
            .header("Authorization", "Bearer " + aliceToken)
        .when()
            .delete("/api/media/" + mediaId)
        .then()
            .statusCode(204);

        given()
        .when()
            .get("/api/media/" + mediaId)
        .then()
            .statusCode(404);
    }
}
