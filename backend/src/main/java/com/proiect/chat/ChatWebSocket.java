package com.proiect.chat;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proiect.common.PresenceStatus;
import com.proiect.profile.User;

import io.quarkus.websockets.next.CloseReason;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnError;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.jwt.auth.principal.JWTParser;
import io.smallrye.jwt.auth.principal.ParseException;
import jakarta.inject.Inject;

@WebSocket(path = "/ws/chat")
public class ChatWebSocket {

    private static final Logger LOG = Logger.getLogger(ChatWebSocket.class);

    @Inject
    JWTParser jwtParser;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    ChatRealtimeBus realtimeBus;

    @Inject
    ChatService chatService;

    @OnOpen
    @Blocking
    public void onOpen(WebSocketConnection connection) {
        String token = extractToken(connection);
        if (token == null || token.isBlank()) {
            closeUnauthorized(connection, "Missing authentication token");
            return;
        }

        Long userId = resolveUserIdFromToken(token);
        if (userId == null) {
            closeUnauthorized(connection, "Invalid or expired token");
            return;
        }

        boolean firstSessionForUser = realtimeBus.registerConnection(userId, connection);
        if (firstSessionForUser) {
            chatService.handlePresenceChange(userId, PresenceStatus.ONLINE, true);
        }

        realtimeBus.sendRawToConnection(
            connection,
            new ChatDtos.RealtimeEventEnvelope(
                "CONNECTED",
                null,
                null,
                Instant.now(),
                Map.of("userId", userId)
            )
        );
    }

    @OnTextMessage
    @Blocking
    public void onMessage(String rawMessage, WebSocketConnection connection) {
        Long userId = realtimeBus.getUserIdForConnection(connection);
        if (userId == null || rawMessage == null || rawMessage.isBlank()) {
            return;
        }

        try {
            JsonNode root = objectMapper.readTree(rawMessage);
            String type = root.path("type").asText("").trim().toUpperCase(Locale.ROOT);
            switch (type) {
                case "PING" -> realtimeBus.sendRawToConnection(
                    connection,
                    new ChatDtos.RealtimeEventEnvelope("PONG", null, null, Instant.now(), Map.of())
                );
                case "TYPING_START" -> {
                    Long chatId = readLongField(root, "chatId");
                    if (chatId != null) {
                        chatService.broadcastTyping(userId, chatId, true);
                    }
                }
                case "TYPING_STOP" -> {
                    Long chatId = readLongField(root, "chatId");
                    if (chatId != null) {
                        chatService.broadcastTyping(userId, chatId, false);
                    }
                }
                case "MARK_READ" -> {
                    Long chatId = readLongField(root, "chatId");
                    if (chatId != null) {
                        chatService.markChatRead(userId, chatId);
                    }
                }
                case "PRESENCE_SET" -> {
                    String rawStatus = root.path("status").asText("");
                    if (!rawStatus.isBlank()) {
                        PresenceStatus status = PresenceStatus.fromString(rawStatus);
                        chatService.handlePresenceChange(userId, status, false);
                    }
                }
                case "CALL_OFFER", "CALL_ANSWER", "ICE_CANDIDATE", "CALL_END" -> {
                    Long chatId = readLongField(root, "chatId");
                    if (chatId != null) {
                        Long targetUserId = readLongField(root, "targetUserId");
                        String mode = root.path("mode").asText(null);
                        JsonNode signalNode = root.has("signal") && !root.get("signal").isNull()
                            ? root.get("signal")
                            : (root.has("payload") && !root.get("payload").isNull() ? root.get("payload") : null);
                        Object signalObj = signalNode != null
                            ? objectMapper.treeToValue(signalNode, Object.class)
                            : null;
                        chatService.relayCallSignal(userId, chatId, type, targetUserId, mode, signalObj);
                    }
                }
                default -> LOG.debugf("Ignoring unknown WS message type '%s' from user %d", type, userId);
            }
        } catch (Exception ex) {
            LOG.debugf("Failed handling WS frame from user %d: %s", userId, ex.getMessage());
        }
    }

    @OnClose
    @Blocking
    public void onClose(WebSocketConnection connection) {
        Long userId = realtimeBus.unregisterConnection(connection);
        if (userId != null && !realtimeBus.isUserConnected(userId)) {
            chatService.handlePresenceChange(userId, PresenceStatus.OFFLINE, false);
        }
    }

    @OnError
    public void onError(WebSocketConnection connection, Throwable throwable) {
        LOG.debugf("WebSocket error on connection %s: %s", connection.id(), throwable.getMessage());
    }

    private String extractToken(WebSocketConnection connection) {
        String authHeader = connection.handshakeRequest().header("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authHeader.substring(7).trim();
        }
        String query = connection.handshakeRequest().query();
        if (query == null || query.isBlank()) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eqIdx = pair.indexOf('=');
            if (eqIdx <= 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, eqIdx), StandardCharsets.UTF_8);
            if ("token".equals(key)) {
                return URLDecoder.decode(pair.substring(eqIdx + 1), StandardCharsets.UTF_8).trim();
            }
        }
        return null;
    }

    private Long resolveUserIdFromToken(String token) {
        try {
            JsonWebToken jwt = jwtParser.parse(token);
            Object rawClaim = jwt.getClaim("userId");
            if (rawClaim instanceof Number num) {
                return num.longValue();
            }
            if (rawClaim != null) {
                try {
                    return Long.parseLong(rawClaim.toString());
                } catch (NumberFormatException ignored) {
                    // fallback to email below
                }
            }
            if (jwt.getName() != null) {
                User user = User.find("email", jwt.getName().trim().toLowerCase(Locale.ROOT)).firstResult();
                return user != null ? user.id : null;
            }
            return null;
        } catch (ParseException ex) {
            LOG.debugf("Rejected WebSocket JWT: %s", ex.getMessage());
            return null;
        }
    }

    private void closeUnauthorized(WebSocketConnection connection, String reason) {
        connection.close(new CloseReason(4401, reason)).subscribe().with(
            ignored -> { },
            failure -> LOG.debugf("Failed closing unauthorized WS connection: %s", failure.getMessage())
        );
    }

    private static Long readLongField(JsonNode root, String fieldName) {
        JsonNode node = root.get(fieldName);
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.longValue();
        }
        if (node.isTextual()) {
            try {
                return Long.parseLong(node.asText().trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}