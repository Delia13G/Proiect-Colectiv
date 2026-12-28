package com.proiect.chat;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proiect.auth.LoginRequest;
import com.proiect.auth.RegisterRequest;
import com.proiect.testsupport.JwtTestKeyResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(JwtTestKeyResource.class)
public class ChatResourceTest {

    @Inject
    EntityManager em;

    private record TestAccount(Long userId, String username, String token) {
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

    @Test
    public void testDirectChatLifecycleMessagesReactionsSettingsAndAuthorization() {
        TestAccount alice = createAccount("alice_chat", "Alice", "Pop", "alice.chat@example.com");
        TestAccount bob = createAccount("bob_chat", "Bob", "Ionescu", "bob.chat@example.com");
        TestAccount outsider = createAccount("charlie_out", "Charlie", "Dan", "charlie.out@example.com");

        // Contacts endpoint finds Bob by query
        given()
            .header("Authorization", "Bearer " + alice.token())
            .queryParam("lens", "PRO")
            .queryParam("q", "bob")
        .when()
            .get("/api/chats/contacts")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].id", is(bob.userId().intValue()));

        // Create direct PRO chat with initial message
        Number chatIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of(
                "lens", "PRO",
                "targetUserId", bob.userId(),
                "initialMessage", "Hey Bob, ready for the sprint?"
            ))
        .when()
            .post("/api/chats/direct")
        .then()
            .statusCode(201)
            .body("chat.id", notNullValue())
            .body("chat.lens", is("PRO"))
            .body("chat.isGroup", is(false))
            .body("isBlocked", is(false))
            .extract().path("chat.id");
        Long chatId = chatIdNum.longValue();

        // Calling createDirectChat again for the same pair and lens reuses the existing conversation
        Number reusedChatIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of(
                "lens", "PRO",
                "targetUserId", bob.userId()
            ))
        .when()
            .post("/api/chats/direct")
        .then()
            .statusCode(201)
            .extract().path("chat.id");
        assertEquals(chatId, reusedChatIdNum.longValue());

        // Lens isolation: visible in PRO, absent in SOCIAL
        given()
            .header("Authorization", "Bearer " + bob.token())
            .queryParam("lens", "PRO")
        .when()
            .get("/api/chats")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].id", is(chatId.intValue()));

        given()
            .header("Authorization", "Bearer " + bob.token())
            .queryParam("lens", "SOCIAL")
        .when()
            .get("/api/chats")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));

        // Outsider cannot read chat details, messages, or send messages -> 403 Forbidden
        given()
            .header("Authorization", "Bearer " + outsider.token())
        .when()
            .get("/api/chats/" + chatId)
        .then()
            .statusCode(403);

        given()
            .header("Authorization", "Bearer " + outsider.token())
            .contentType(ContentType.JSON)
            .body(Map.of("type", "text", "text", "Unauthorized"))
        .when()
            .post("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(403);

        // Bob sends a reply message
        Number bobMsgIdNum = given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(Map.of("type", "text", "text", "On it! Pushing the PR now."))
        .when()
            .post("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(201)
            .body("text", is("On it! Pushing the PR now."))
            .body("isMine", is(true))
            .body("isEdited", is(false))
            .extract().path("id");
        Long bobMsgId = bobMsgIdNum.longValue();

        // Alice cannot edit or delete Bob's message -> 403 Forbidden
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("text", "Tampered text"))
        .when()
            .patch("/api/chats/" + chatId + "/messages/" + bobMsgId)
        .then()
            .statusCode(403);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/chats/" + chatId + "/messages/" + bobMsgId)
        .then()
            .statusCode(403);

        // Bob edits his own message
        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(Map.of("text", "PR pushed and tests are green."))
        .when()
            .patch("/api/chats/" + chatId + "/messages/" + bobMsgId)
        .then()
            .statusCode(200)
            .body("text", is("PR pushed and tests are green."))
            .body("isEdited", is(true));

        // Alice adds and then removes a reaction on Bob's message
        @SuppressWarnings("unchecked")
        Map<String, List<Number>> reactionsAfterAdd = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("emoji", "🚀"))
        .when()
            .post("/api/chats/" + chatId + "/messages/" + bobMsgId + "/reactions")
        .then()
            .statusCode(200)
            .extract().as(Map.class);
        assertTrue(reactionsAfterAdd.containsKey("🚀"));
        assertTrue(
            reactionsAfterAdd.get("🚀").stream().anyMatch(id -> id.longValue() == alice.userId())
        );

        @SuppressWarnings("unchecked")
        Map<String, List<Number>> reactionsAfterToggle = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("emoji", "🚀"))
        .when()
            .post("/api/chats/" + chatId + "/messages/" + bobMsgId + "/reactions")
        .then()
            .statusCode(200)
            .extract().as(Map.class);
        assertFalse(reactionsAfterToggle.containsKey("🚀"));

        // Alice marks conversation read and updates pin/mute settings
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/chats/" + chatId + "/read")
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("isPinned", true, "isMuted", true))
        .when()
            .patch("/api/chats/" + chatId + "/settings")
        .then()
            .statusCode(200)
            .body("isPinned", is(true))
            .body("isMuted", is(true));

        // Bob soft-deletes his own message
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .delete("/api/chats/" + chatId + "/messages/" + bobMsgId)
        .then()
            .statusCode(200)
            .body("isDeleted", is(true));

        // Clear chat hides prior messages for the requesting user only
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .post("/api/chats/" + chatId + "/clear")
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));
    }

    @Test
    public void testSharedMediaFilesAndDirectBlockUnblock() {
        TestAccount alice = createAccount("alice_media", "Alice", "Media", "alice.media@example.com");
        TestAccount bob = createAccount("bob_media", "Bob", "Media", "bob.media@example.com");

        Number chatIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("lens", "DATE", "targetUserId", bob.userId()))
        .when()
            .post("/api/chats/direct")
        .then()
            .statusCode(201)
            .extract().path("chat.id");
        Long chatId = chatIdNum.longValue();

        // Send message with both an image and a file attachment
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of(
                "type", "attachments",
                "text", "Check these out",
                "attachments", List.of(
                    Map.of(
                        "url", "/api/media/demo-photo.png",
                        "kind", "image",
                        "fileName", "photo.png",
                        "fileSize", 1024,
                        "mimeType", "image/png"
                    ),
                    Map.of(
                        "url", "/api/media/demo-guide.pdf",
                        "kind", "file",
                        "fileName", "guide.pdf",
                        "fileSize", 4096,
                        "mimeType", "application/pdf"
                    )
                )
            ))
        .when()
            .post("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(201);

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/chats/" + chatId + "/media")
        .then()
            .statusCode(200)
            .body("$", hasSize(1));

        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .get("/api/chats/" + chatId + "/files")
        .then()
            .statusCode(200)
            .body("$", hasSize(1));

        // Alice blocks Bob -> Bob cannot send messages until unblocked
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .post("/api/chats/" + chatId + "/block")
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .get("/api/chats/" + chatId)
        .then()
            .statusCode(200)
            .body("isBlocked", is(true));

        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(Map.of("type", "text", "text", "Can you see this?"))
        .when()
            .post("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(anyOf(is(400), is(403)));

        // Alice unblocks Bob -> Bob can send messages again
        given()
            .header("Authorization", "Bearer " + alice.token())
        .when()
            .delete("/api/chats/" + chatId + "/block")
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(Map.of("type", "text", "text", "Back online!"))
        .when()
            .post("/api/chats/" + chatId + "/messages")
        .then()
            .statusCode(201);
    }

    @Test
    public void testGroupChatMembersAdminPermissionsAndLeave() {
        TestAccount alice = createAccount("alice_grp", "Alice", "Admin", "alice.grp@example.com");
        TestAccount bob = createAccount("bob_grp", "Bob", "Member", "bob.grp@example.com");
        TestAccount charlie = createAccount("charlie_grp", "Charlie", "Guest", "charlie.grp@example.com");

        Number groupIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of(
                "lens", "SOCIAL",
                "name", "Cluj Hackathon Squad",
                "description", "Weekend build team",
                "memberIds", List.of(bob.userId()),
                "initialMessage", "Welcome team!"
            ))
        .when()
            .post("/api/chats/groups")
        .then()
            .statusCode(201)
            .body("chat.isGroup", is(true))
            .body("chat.lens", is("SOCIAL"))
            .body("group.membersCount", is(2))
            .extract().path("chat.id");
        Long groupId = groupIdNum.longValue();

        // Non-admin (Bob) cannot add members -> 403 Forbidden
        given()
            .header("Authorization", "Bearer " + bob.token())
            .contentType(ContentType.JSON)
            .body(Map.of("userId", charlie.userId()))
        .when()
            .post("/api/chats/" + groupId + "/members")
        .then()
            .statusCode(403);

        // Admin (Alice) adds Charlie -> 3 members
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("userId", charlie.userId()))
        .when()
            .post("/api/chats/" + groupId + "/members")
        .then()
            .statusCode(200)
            .body("group.membersCount", is(3));

        // Admin (Alice) promotes Bob to admin
        given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("admin", true))
        .when()
            .patch("/api/chats/" + groupId + "/members/" + bob.userId() + "/admin")
        .then()
            .statusCode(200);

        // Promoted Bob can now remove Charlie
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .delete("/api/chats/" + groupId + "/members/" + charlie.userId())
        .then()
            .statusCode(200)
            .body("group.membersCount", is(2));

        // Removed Charlie can no longer access the group
        given()
            .header("Authorization", "Bearer " + charlie.token())
        .when()
            .get("/api/chats/" + groupId)
        .then()
            .statusCode(403);

        // Bob leaves the group -> removed from his SOCIAL chat list
        given()
            .header("Authorization", "Bearer " + bob.token())
        .when()
            .post("/api/chats/" + groupId + "/leave")
        .then()
            .statusCode(204);

        given()
            .header("Authorization", "Bearer " + bob.token())
            .queryParam("lens", "SOCIAL")
        .when()
            .get("/api/chats")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));
    }

    @Test
    public void testWebSocketCallSignalingAuthorizationAndBlocking() throws Exception {
        TestAccount alice = createAccount("alice_call", "Alice", "Call", "alice.call@example.com");
        TestAccount bob = createAccount("bob_call", "Bob", "Call", "bob.call@example.com");
        TestAccount outsider = createAccount("charlie_call", "Charlie", "Call", "charlie.call@example.com");

        Number chatIdNum = given()
            .header("Authorization", "Bearer " + alice.token())
            .contentType(ContentType.JSON)
            .body(Map.of("lens", "PRO", "targetUserId", bob.userId()))
        .when()
            .post("/api/chats/direct")
        .then()
            .statusCode(201)
            .extract().path("chat.id");
        Long chatId = chatIdNum.longValue();

        HttpClient client = HttpClient.newHttpClient();
        BlockingQueue<String> aliceQueue = new LinkedBlockingQueue<>();
        BlockingQueue<String> bobQueue = new LinkedBlockingQueue<>();
        BlockingQueue<String> outsiderQueue = new LinkedBlockingQueue<>();

        WebSocket aliceWs = connectWs(client, alice.token(), aliceQueue);
        WebSocket bobWs = connectWs(client, bob.token(), bobQueue);
        WebSocket outsiderWs = connectWs(client, outsider.token(), outsiderQueue);

        try {
            assertTrue(pollUntilContains(aliceQueue, "CONNECTED").contains("CONNECTED"));
            assertTrue(pollUntilContains(bobQueue, "CONNECTED").contains("CONNECTED"));
            assertTrue(pollUntilContains(outsiderQueue, "CONNECTED").contains("CONNECTED"));

            ObjectMapper mapper = new ObjectMapper();
            String offerFrame = mapper.writeValueAsString(Map.of(
                "type", "CALL_OFFER",
                "chatId", chatId,
                "targetUserId", bob.userId(),
                "mode", "video",
                "signal", Map.of("sdp", "offer-sdp-123")
            ));
            aliceWs.sendText(offerFrame, true).get(5, TimeUnit.SECONDS);

            String bobEvent = pollUntilContains(bobQueue, "CALL_OFFER");
            assertTrue(bobEvent.contains("\"eventType\":\"CALL_OFFER\""));
            assertTrue(bobEvent.contains("\"mode\":\"video\""));
            assertTrue(bobEvent.contains("offer-sdp-123"));

            // Outsider never receives signaling frames
            assertFalse(hasEventWithin(outsiderQueue, "CALL_OFFER", 300));

            // Non-participant cannot relay signaling frames to Bob
            String outsiderFrame = mapper.writeValueAsString(Map.of(
                "type", "CALL_OFFER",
                "chatId", chatId,
                "targetUserId", bob.userId(),
                "mode", "voice",
                "signal", Map.of("sdp", "spoofed")
            ));
            outsiderWs.sendText(outsiderFrame, true).get(5, TimeUnit.SECONDS);
            assertFalse(hasEventWithin(bobQueue, "spoofed", 300));

            // Blocking prevents call signaling between participants
            given()
                .header("Authorization", "Bearer " + bob.token())
            .when()
                .post("/api/chats/" + chatId + "/block")
            .then()
                .statusCode(204);

            String blockedFrame = mapper.writeValueAsString(Map.of(
                "type", "CALL_OFFER",
                "chatId", chatId,
                "targetUserId", bob.userId(),
                "mode", "video",
                "signal", Map.of("sdp", "blocked-offer")
            ));
            aliceWs.sendText(blockedFrame, true).get(5, TimeUnit.SECONDS);
            assertFalse(hasEventWithin(bobQueue, "blocked-offer", 300));
        } finally {
            aliceWs.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            bobWs.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            outsiderWs.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }

    private WebSocket connectWs(HttpClient client, String token, BlockingQueue<String> queue) throws Exception {
        URI uri = URI.create("ws://localhost:" + RestAssured.port + "/ws/chat?token=" + token);
        return client.newWebSocketBuilder()
            .buildAsync(uri, new WebSocket.Listener() {
                private final StringBuilder buffer = new StringBuilder();

                @Override
                public void onOpen(WebSocket webSocket) {
                    webSocket.request(1);
                }

                @Override
                public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                    buffer.append(data);
                    if (last) {
                        queue.offer(buffer.toString());
                        buffer.setLength(0);
                    }
                    webSocket.request(1);
                    return null;
                }
            })
            .get(5, TimeUnit.SECONDS);
    }

    private String pollUntilContains(BlockingQueue<String> queue, String needle) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            String msg = queue.poll(250, TimeUnit.MILLISECONDS);
            if (msg != null && msg.contains(needle)) {
                return msg;
            }
        }
        throw new AssertionError("Timed out waiting for WS event containing: " + needle);
    }

    private boolean hasEventWithin(BlockingQueue<String> queue, String needle, long timeoutMs)
        throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            String msg = queue.poll(50, TimeUnit.MILLISECONDS);
            if (msg != null && msg.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}