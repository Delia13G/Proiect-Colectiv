package com.proiect.pro;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.PasswordResetToken;
import com.proiect.auth.RegisterRequest;
import com.proiect.common.LensType;
import com.proiect.dating.DatingPreference;
import com.proiect.media.MediaAsset;
import com.proiect.notification.Notification;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.UpdateProfileRequest;
import com.proiect.profile.UpdateUserRequest;
import com.proiect.profile.User;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class ProResourceTest {

    @Inject
    RecordingChatProvisioningService recordingChatService;

    private record TestAccount(Long userId, Long proProfileId, String token) {
    }

    @BeforeEach
    @AfterEach
    @Transactional
    public void cleanup() {
        recordingChatService.reset();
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

    private TestAccount createAccount(
        String username,
        String firstName,
        String lastName,
        String email,
        String studentEmail,
        LocalDate birthDate,
        Double lat,
        Double lon,
        String role,
        String domain,
        boolean internship,
        List<String> skills
    ) {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest(username, firstName, lastName, email, studentEmail, null, "SecurePass123!"))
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
        Long userId = ((Number) loginResp.path("userId")).longValue();

        given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(new UpdateUserRequest(
                null, firstName, lastName, studentEmail, null, birthDate,
                "https://example.com/" + username + ".png", null, "Cluj-Napoca", lat, lon
            ))
        .when()
            .put("/api/users/me")
        .then()
            .statusCode(200);

        Number proProfileIdNum = given()
            .header("Authorization", "Bearer " + token)
            .contentType(ContentType.JSON)
            .body(new UpdateProfileRequest(
                "Bio for " + firstName, role, null, "Student", null, domain,
                internship, false, null, null, skills, List.of(), List.of(), List.of(), null
            ))
        .when()
            .put("/api/profiles/me/PRO")
        .then()
            .statusCode(200)
            .extract().path("id");

        return new TestAccount(userId, proProfileIdNum.longValue(), token);
    }

    @Test
    public void testTalentDiscoveryFiltersPaginationAndDualEndpoints() {
        TestAccount viewer = createAccount(
            "viewer_cluj", "Viewer", "One", "viewer@example.com", "viewer@stud.ubbcluj.ro",
            LocalDate.now().minusYears(21), 46.7712, 23.6236, "Team Lead", "it", true, List.of("Java")
        );
        TestAccount bobCluj = createAccount(
            "bob_backend", "Bob", "Pop", "bob@example.com", "bob@stud.ubbcluj.ro",
            LocalDate.now().minusYears(21), 46.7750, 23.5950, "Quarkus Backend Dev", "it", true, List.of("Java", "Quarkus", "SQL")
        );
        createAccount(
            "charlie_bucharest", "Charlie", "Dan", "charlie@example.com", null,
            LocalDate.now().minusYears(27), 44.4268, 26.1025, "UI Designer", "design", false, List.of("Figma", "UI/UX")
        );

        // Unfiltered pagination (size=1) on /api/pro/talents excludes self -> totalItems = 2
        given()
            .header("Authorization", "Bearer " + viewer.token())
            .queryParam("page", 0)
            .queryParam("size", 1)
        .when()
            .get("/api/pro/talents")
        .then()
            .statusCode(200)
            .body("items", hasSize(1))
            .body("totalItems", is(2))
            .body("hasNext", is(true));

        // Combined server-side filters: q, domain, skills, maxAge, maxDistance, internship, verified student
        given()
            .header("Authorization", "Bearer " + viewer.token())
            .queryParam("q", "Quarkus")
            .queryParam("domain", "it")
            .queryParam("skills", "Java,PostgreSQL")
            .queryParam("maxAge", 23)
            .queryParam("maxDistance", 15)
            .queryParam("availableForInternship", true)
            .queryParam("onlyVerifiedStudents", true)
        .when()
            .get("/api/pro/talents")
        .then()
            .statusCode(200)
            .body("items", hasSize(1))
            .body("items[0].id", is(bobCluj.proProfileId().intValue()))
            .body("items[0].verified", is(true))
            .body("items[0].connected", is(false))
            .body("items[0].connectionStatus", is("NONE"));

        // Alias GET /api/profiles/talents returns flat JSON array with same filtering
        given()
            .header("Authorization", "Bearer " + viewer.token())
            .queryParam("domain", "design")
        .when()
            .get("/api/profiles/talents")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].name", is("Charlie Dan"));
    }

    @Test
    public void testConnectionsPitchAcceptChatProvisioningAndNotifications() {
        TestAccount alice = createAccount(
            "alice_pitch", "Alice", "Ionescu", "alice.pitch@example.com", "alice@stud.ubbcluj.ro",
            LocalDate.now().minusYears(20), 46.77, 23.60, "Frontend Dev", "it", true, List.of("Vue 3")
        );
        TestAccount bob = createAccount(
            "bob_target", "Bob", "Georgescu", "bob.target@example.com", "bob@stud.utcluj.ro",
            LocalDate.now().minusYears(22), 46.77, 23.59, "Backend Dev", "it", true, List.of("Quarkus")
        );

        String pitch = "Salut Bob! Vrei sa colaboram la proiectul Cliq?";

        Number connIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new ConnectRequest(bob.proProfileId(), "Bob", pitch))
        .when()
            .post("/api/pro/connect")
        .then()
            .statusCode(201)
            .body("status", is("PENDING"))
            .body("pitchMessage", is(pitch))
            .extract().path("id");
        Long connectionId = connIdNum.longValue();

        // Duplicate pitch is rejected with 409 Conflict
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new ConnectRequest(bob.proProfileId(), "Bob", pitch))
        .when()
            .post("/api/pro/connect")
        .then()
            .statusCode(409);

        // Batch connection flags in Talent Discovery reflect PENDING_OUTGOING for Alice and PENDING_INCOMING for Bob
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/pro/talents")
        .then()
            .statusCode(200)
            .body("items[0].connected", is(true))
            .body("items[0].connectionStatus", is("PENDING_OUTGOING"));

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/pro/talents")
        .then()
            .statusCode(200)
            .body("items[0].connected", is(false))
            .body("items[0].connectionStatus", is("PENDING_INCOMING"));

        // Bob received 1 unread PRO notification
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("PRO", is(1));

        // Sender (Alice) cannot self-accept her outgoing pitch -> 403 Forbidden
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .put("/api/pro/connections/" + connectionId + "/accept")
        .then()
            .statusCode(403);

        // Bob accepts -> provisions PRO direct chat via ChatProvisioningService and notifies Alice
        recordingChatService.setNextDirectChatId(9001L);

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .put("/api/pro/connections/" + connectionId + "/accept")
        .then()
            .statusCode(200)
            .body("status", is("ACCEPTED"))
            .body("conversationId", is(9001));

        assertEquals(1, recordingChatService.getDirectChatCalls().size());
        RecordingChatProvisioningService.DirectChatCall chatCall = recordingChatService.getDirectChatCalls().getFirst();
        assertEquals(LensType.PRO, chatCall.lens());
        assertEquals(alice.userId(), chatCall.userAId());
        assertEquals(bob.userId(), chatCall.userBId());
        assertEquals(pitch, chatCall.initialMessage());

        // Alice now has 1 unread PRO notification for connection acceptance
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("PRO", is(1));

        // Accepted list returns the connection for both Alice and Bob
        given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("type", "accepted")
        .when()
            .get("/api/pro/connections")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].conversationId", is(9001));
    }

    @Test
    public void testProjectsWorkspaceCrudFlagsAndMembers() {
        TestAccount alice = createAccount(
            "alice_proj", "Alice", "Owner", "alice.proj@example.com", null,
            LocalDate.now().minusYears(21), null, null, "Lead", "it", false, List.of("Java")
        );
        TestAccount bob = createAccount(
            "bob_member", "Bob", "Member", "bob.member@example.com", null,
            LocalDate.now().minusYears(21), null, null, "Dev", "it", false, List.of("Vue 3")
        );

        recordingChatService.setNextGroupChatId(5001L);

        Number projectIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new CreateProjectRequest(
                "Cliq Collective App", "Web App", "Full-stack student platform", "💻",
                LocalDate.now().plusDays(4), false
            ))
        .when()
            .post("/api/pro/projects")
        .then()
            .statusCode(201)
            .body("title", is("Cliq Collective App"))
            .body("isNew", is(true))
            .body("dueSoon", is(true))
            .body("progress", is(0))
            .body("conversationId", is(5001))
            .body("members", hasSize(1))
            .extract().path("id");
        Long projectId = projectIdNum.longValue();

        // Non-owner cannot update or delete project -> 403
        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new UpdateProjectRequest(null, null, null, null, 50, null, true))
        .when()
            .put("/api/pro/projects/" + projectId)
        .then()
            .statusCode(403);

        // Updating progress to 100% automatically clears dueSoon even with near dueDate
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new UpdateProjectRequest(null, null, null, null, 100, null, true))
        .when()
            .put("/api/pro/projects/" + projectId)
        .then()
            .statusCode(200)
            .body("progress", is(100))
            .body("dueSoon", is(false));

        // Add Bob as member -> 201 (duplicate -> 409)
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new AddProjectMemberRequest(bob.userId(), "Frontend"))
        .when()
            .post("/api/pro/projects/" + projectId + "/members")
        .then()
            .statusCode(201)
            .body("members", hasSize(2));

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new AddProjectMemberRequest(bob.userId(), "Frontend"))
        .when()
            .post("/api/pro/projects/" + projectId + "/members")
        .then()
            .statusCode(409);

        // Bob sees the shared project in his workspace
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/pro/projects")
        .then()
            .statusCode(200)
            .body("$", hasSize(1));

        // Remove Bob -> 204, then delete project -> 204
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/pro/projects/" + projectId + "/members/" + bob.userId())
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/pro/projects/" + projectId)
        .then()
            .statusCode(204);
    }

    @Test
    public void testOpportunitiesCrudDeduplicatedApplyAndApplicationStatus() {
        TestAccount alice = createAccount(
            "alice_recruiter", "Alice", "Founder", "alice.opp@example.com", null,
            LocalDate.now().minusYears(22), null, null, "Tech Lead", "it", false, List.of("Quarkus")
        );
        TestAccount bob = createAccount(
            "bob_applicant", "Bob", "Student", "bob.opp@example.com", "bob.opp@stud.ubbcluj.ro",
            LocalDate.now().minusYears(20), null, null, "Intern", "it", true, List.of("Quarkus", "PostgreSQL")
        );

        Number oppIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new CreateOpportunityRequest(
                "Quarkus Backend Intern",
                "Internship Semestrial",
                "Build modular REST APIs with Quarkus and PostgreSQL.",
                "Startup UBB",
                "it",
                List.of("Quarkus", "PostgreSQL", "REST")
            ))
        .when()
            .post("/api/pro/opportunities")
        .then()
            .statusCode(201)
            .body("title", is("Quarkus Backend Intern"))
            .body("tags", hasItems("Quarkus", "PostgreSQL", "REST"))
            .body("applied", is(false))
            .extract().path("id");
        Long oppId = oppIdNum.longValue();

        // Author cannot apply to own opportunity -> 400
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new ApplyOpportunityRequest("Self apply", null))
        .when()
            .post("/api/pro/opportunities/" + oppId + "/apply")
        .then()
            .statusCode(400);

        // Bob sees applied = false before applying
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/pro/opportunities")
        .then()
            .statusCode(200)
            .body("items", hasSize(1))
            .body("items[0].applied", is(false));

        // Bob applies -> 201 Created
        Number appIdNum = given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new ApplyOpportunityRequest("I love Quarkus and SQL!", null))
        .when()
            .post("/api/pro/opportunities/" + oppId + "/apply")
        .then()
            .statusCode(201)
            .body("status", is("PENDING"))
            .body("verifiedStudent", is(true))
            .extract().path("id");
        Long appId = appIdNum.longValue();

        // Deduplication: second apply by Bob returns 409 Conflict
        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new ApplyOpportunityRequest("Duplicate apply", null))
        .when()
            .post("/api/pro/opportunities/" + oppId + "/apply")
        .then()
            .statusCode(409);

        // Bob now sees applied = true in GET /api/pro/opportunities
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/pro/opportunities")
        .then()
            .statusCode(200)
            .body("items[0].applied", is(true));

        // Author (Alice) received 1 unread PRO notification and can view & accept application
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("PRO", is(1));

        // Non-author (Bob) cannot list applications -> 403
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/pro/opportunities/" + oppId + "/applications")
        .then()
            .statusCode(403);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/pro/opportunities/" + oppId + "/applications")
        .then()
            .statusCode(200)
            .body("$", hasSize(1));

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new UpdateApplicationStatusRequest("ACCEPTED"))
        .when()
            .put("/api/pro/opportunities/" + oppId + "/applications/" + appId)
        .then()
            .statusCode(200)
            .body("status", is("ACCEPTED"));

        // Applicant (Bob) received 1 unread PRO notification for status change
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/notifications/unread")
        .then()
            .statusCode(200)
            .body("PRO", is(1));
    }
}
