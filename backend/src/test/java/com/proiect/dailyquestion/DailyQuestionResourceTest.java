package com.proiect.dailyquestion;

import java.util.List;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proiect.auth.LoginRequest;
import com.proiect.auth.RegisterRequest;
import com.proiect.testsupport.JwtTestKeyResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import static io.restassured.RestAssured.given;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class DailyQuestionResourceTest {

    private static final List<String> ALL_LENSES = List.of("PRO", "SOCIAL", "DATE");

    @Inject
    EntityManager em;

    private record TestAccount(Long userId, String username, String token) {
    }

    private record FoundQuestion(String lens, String id, String firstOptionId) {
    }

    @BeforeEach
    @AfterEach
    @Transactional
    public void cleanup() {
        em.createNativeQuery("TRUNCATE TABLE users RESTART IDENTITY CASCADE").executeUpdate();
    }

    private TestAccount createAccount(String username, String firstName, String lastName, String email) {
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequest(username, firstName, lastName, email, null, null, "SecurePass123!"))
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
        return new TestAccount(userId, username, token);
    }

    private static List<String> extractOptionIds(JsonPath jp) {
        if (jp.get("options") == null) {
            return List.of();
        }
        List<String> ids = jp.getList("options.id", String.class);
        return ids != null ? ids : List.of();
    }

    private FoundQuestion findQuestionByKind(String token, boolean wantPoll) {
        for (String lens : ALL_LENSES) {
            var resp = given()
                .header("Authorization", "Bearer " + token)
                .queryParam("lens", lens)
            .when()
                .get("/api/daily-questions/next")
            .then()
                .statusCode(anyOf(is(200), is(204)))
                .extract();

            if (resp.statusCode() == 204) {
                continue;
            }

            JsonPath jp = resp.jsonPath();
            String currentId = jp.getString("id");
            List<String> optionIds = extractOptionIds(jp);
            boolean isPoll = !optionIds.isEmpty();

            if (isPoll == wantPoll) {
                return new FoundQuestion(lens, currentId, isPoll ? optionIds.getFirst() : null);
            }

            if (Boolean.TRUE.equals(jp.getBoolean("canSkip"))) {
                var skipped = given()
                    .header("Authorization", "Bearer " + token)
                    .contentType(ContentType.JSON)
                    .body(new DailyQuestionDtos.SkipQuestionRequest(lens, currentId))
                .when()
                    .post("/api/daily-questions/skip")
                .then()
                    .statusCode(anyOf(is(200), is(204)))
                    .extract();

                if (skipped.statusCode() == 200) {
                    JsonPath sjp = skipped.jsonPath();
                    List<String> skippedOptionIds = extractOptionIds(sjp);
                    boolean skippedIsPoll = !skippedOptionIds.isEmpty();
                    if (skippedIsPoll == wantPoll) {
                        return new FoundQuestion(
                            lens,
                            sjp.getString("id"),
                            skippedIsPoll ? skippedOptionIds.getFirst() : null
                        );
                    }
                }
            }
        }
        throw new AssertionError("No seeded " + (wantPoll ? "poll" : "open-text") + " daily question found.");
    }

    @Test
    public void testGetNextSkipStickyAssignmentAndValidation() {
        TestAccount alice = createAccount("alice_dq", "Alice", "Pop", "alice.dq@example.com");

        // Unauthenticated request is rejected with 401
        given()
        .when()
            .get("/api/daily-questions/next")
        .then()
            .statusCode(401);

        // Invalid lens returns 400 Bad Request
        given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", "INVALID_LENS")
        .when()
            .get("/api/daily-questions/next")
        .then()
            .statusCode(400);

        // First call assigns today's PRO question
        JsonPath first = given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", "PRO")
        .when()
            .get("/api/daily-questions/next")
        .then()
            .statusCode(200)
            .body("id", notNullValue())
            .body("lens", is("PRO"))
            .body("prompt", notNullValue())
            .body("userAnswer", nullValue())
            .extract().jsonPath();

        String firstId = first.getString("id");

        // Subsequent GET /next returns the same assigned question
        String repeatedId = given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", "PRO")
        .when()
            .get("/api/daily-questions/next")
        .then()
            .statusCode(200)
            .extract().path("id");
        assertEquals(firstId, repeatedId);

        // Skip returns another question on the same lens when canSkip is true
        if (Boolean.TRUE.equals(first.getBoolean("canSkip"))) {
            String skippedId = given()
                .header("Authorization", "Bearer " + alice.token())
                .contentType(ContentType.JSON)
                .body(new DailyQuestionDtos.SkipQuestionRequest("PRO", firstId))
            .when()
                .post("/api/daily-questions/skip")
            .then()
                .statusCode(200)
                .body("lens", is("PRO"))
                .extract().path("id");

            assertNotNull(skippedId);
            assertNotEquals(firstId, skippedId);
        }

        // SOCIAL and DATE lenses work independently
        for (String lens : List.of("SOCIAL", "DATE")) {
            given()
                .header("Authorization", "Bearer " + alice.token())
                .queryParam("lens", lens)
            .when()
                .get("/api/daily-questions/next")
            .then()
                .statusCode(200)
                .body("lens", is(lens))
                .body("id", notNullValue());
        }
    }

    @Test
    public void testPollQuestionVotingCountsAndInvalidOptionRejection() {
        TestAccount alice = createAccount("alice_poll", "Alice", "Poll", "alice.poll@example.com");
        TestAccount bob = createAccount("bob_poll", "Bob", "Poll", "bob.poll@example.com");

        FoundQuestion poll = findQuestionByKind(alice.token(), true);
        String chosenOptionId = poll.firstOptionId();
        assertNotNull(chosenOptionId);

        // Invalid option ID is rejected with 400
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest("non-existent-option", null))
        .when()
            .post("/api/daily-questions/" + poll.id() + "/answer")
        .then()
            .statusCode(400);

        // Alice votes for the first option
        JsonPath afterAlice = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest(chosenOptionId, null))
        .when()
            .post("/api/daily-questions/" + poll.id() + "/answer")
        .then()
            .statusCode(200)
            .body("id", is(poll.id()))
            .body("userAnswer.optionId", is(chosenOptionId))
            .body("userAnswer.answeredAt", notNullValue())
            .body("totalResponses", greaterThanOrEqualTo(1))
            .extract().jsonPath();

        long aliceVoteCount = findOptionVotes(afterAlice, chosenOptionId);
        assertTrue(aliceVoteCount >= 1);

        // Bob votes for the same option -> vote count increments
        JsonPath afterBob = given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest(chosenOptionId, null))
        .when()
            .post("/api/daily-questions/" + poll.id() + "/answer")
        .then()
            .statusCode(200)
            .body("userAnswer.optionId", is(chosenOptionId))
            .body("totalResponses", greaterThanOrEqualTo(2))
            .extract().jsonPath();

        long bobVoteCount = findOptionVotes(afterBob, chosenOptionId);
        assertEquals(aliceVoteCount + 1, bobVoteCount);

        // Fetching /next again for Alice preserves her recorded answer
        given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", poll.lens())
        .when()
            .get("/api/daily-questions/next")
        .then()
            .statusCode(200)
            .body("id", is(poll.id()))
            .body("userAnswer.optionId", is(chosenOptionId));
    }

    @Test
    public void testOpenTextAnswerCommunityFeedAndLikeToggle() {
        TestAccount alice = createAccount("alice_open", "Alice", "Open", "alice.open@example.com");
        TestAccount bob = createAccount("bob_open", "Bob", "Open", "bob.open@example.com");

        FoundQuestion openQ = findQuestionByKind(alice.token(), false);

        // Blank answer text is rejected with 400
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest(null, "   "))
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answer")
        .then()
            .statusCode(400);

        String aliceAnswerText = "Automated integration tests with Quarkus Dev Services save hours before demos.";
        String bobAnswerText = "Pair debugging over coffee near Central Park always beats solo guessing.";

        // Alice submits her open-text answer
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest(null, aliceAnswerText))
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answer")
        .then()
            .statusCode(200)
            .body("id", is(openQ.id()))
            .body("userAnswer.text", is(aliceAnswerText))
            .body("userAnswer.answeredAt", notNullValue())
            .body("totalResponses", greaterThanOrEqualTo(1));

        // Bob answers the same question and sees Alice's answer in communityAnswers
        JsonPath bobResp = given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(new DailyQuestionDtos.SubmitAnswerRequest(null, bobAnswerText))
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answer")
        .then()
            .statusCode(200)
            .body("userAnswer.text", is(bobAnswerText))
            .body("totalResponses", greaterThanOrEqualTo(2))
            .extract().jsonPath();

        List<String> communityTexts = bobResp.getList("communityAnswers.text", String.class);
        assertNotNull(communityTexts);
        int aliceIdx = communityTexts.indexOf(aliceAnswerText);
        assertTrue(aliceIdx >= 0, "Alice's answer not found in communityAnswers.");

        String aliceAnswerId = bobResp.getString("communityAnswers[" + aliceIdx + "].id");
        assertNotNull(aliceAnswerId);
        assertNotNull(bobResp.getString("communityAnswers[" + aliceIdx + "].authorId"));
        assertNotNull(bobResp.getString("communityAnswers[" + aliceIdx + "].authorName"));
        assertFalse(bobResp.getBoolean("communityAnswers[" + aliceIdx + "].likedByMe"));

        // Bob likes Alice's answer -> likedByMe = true, likesCount = 1
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answers/" + aliceAnswerId + "/like")
        .then()
            .statusCode(200)
            .body("answerId", is(aliceAnswerId))
            .body("likedByMe", is(true))
            .body("likesCount", is(1));

        // Bob toggles like off -> likedByMe = false, likesCount = 0
        JsonPath unliked = given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answers/" + aliceAnswerId + "/like")
        .then()
            .statusCode(200)
            .body("answerId", is(aliceAnswerId))
            .extract().jsonPath();

        assertFalse(unliked.getBoolean("likedByMe"));
        assertEquals(0L, unliked.getLong("likesCount"));

        // Liking a non-existent answer returns 404 or 400
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .post("/api/daily-questions/" + openQ.id() + "/answers/999999/like")
        .then()
            .statusCode(anyOf(is(400), is(404)));
    }

    private static long findOptionVotes(JsonPath jp, String optionId) {
        List<String> ids = extractOptionIds(jp);
        int idx = ids.indexOf(optionId);
        if (idx < 0) {
            throw new AssertionError("Option not found: " + optionId);
        }
        return jp.getLong("options[" + idx + "].votesCount");
    }
}