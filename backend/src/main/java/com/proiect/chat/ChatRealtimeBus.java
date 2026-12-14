package com.proiect.chat;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proiect.common.LensType;
import com.proiect.common.RealtimeEventBus;

import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class ChatRealtimeBus implements RealtimeEventBus {

    private static final Logger LOG = Logger.getLogger(ChatRealtimeBus.class);

    private final ConcurrentHashMap<Long, Set<WebSocketConnection>> sessionsByUser = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> userByConnectionId = new ConcurrentHashMap<>();

    @Inject
    ObjectMapper objectMapper;

    public boolean registerConnection(Long userId, WebSocketConnection connection) {
        if (userId == null || connection == null) {
            return false;
        }
        Set<WebSocketConnection> connections = sessionsByUser.computeIfAbsent(
            userId,
            ignored -> ConcurrentHashMap.newKeySet()
        );
        boolean wasEmpty = connections.isEmpty();
        connections.add(connection);
        userByConnectionId.put(connection.id(), userId);
        return wasEmpty;
    }

    public Long unregisterConnection(WebSocketConnection connection) {
        if (connection == null) {
            return null;
        }
        Long userId = userByConnectionId.remove(connection.id());
        if (userId == null) {
            return null;
        }
        sessionsByUser.computeIfPresent(userId, (ignored, set) -> {
            set.remove(connection);
            return set.isEmpty() ? null : set;
        });
        return userId;
    }

    public Long getUserIdForConnection(WebSocketConnection connection) {
        if (connection == null) {
            return null;
        }
        return userByConnectionId.get(connection.id());
    }

    public boolean isUserConnected(Long userId) {
        if (userId == null) {
            return false;
        }
        Set<WebSocketConnection> set = sessionsByUser.get(userId);
        return set != null && !set.isEmpty();
    }

    public void sendRawToConnection(WebSocketConnection connection, ChatDtos.RealtimeEventEnvelope envelope) {
        if (connection == null || !connection.isOpen()) {
            return;
        }
        String json = serialize(envelope);
        if (json == null) {
            return;
        }
        connection.sendText(json).subscribe().with(
            ignored -> { },
            failure -> LOG.debugf("Failed sending WS frame to connection %s: %s", connection.id(), failure.getMessage())
        );
    }

    @Override
    public void publishToUser(Long userId, String eventType, LensType lens, Long chatId, Object payload) {
        if (userId == null) {
            return;
        }
        Set<WebSocketConnection> connections = sessionsByUser.get(userId);
        if (connections == null || connections.isEmpty()) {
            return;
        }
        String json = serialize(new ChatDtos.RealtimeEventEnvelope(
            eventType,
            lens,
            chatId,
            Instant.now(),
            payload
        ));
        if (json == null) {
            return;
        }
        for (WebSocketConnection connection : connections) {
            if (connection.isOpen()) {
                connection.sendText(json).subscribe().with(
                    ignored -> { },
                    failure -> LOG.debugf(
                        "Failed pushing WS event %s to user %d: %s",
                        eventType,
                        userId,
                        failure.getMessage()
                    )
                );
            }
        }
    }

    @Override
    public void publishToUsers(Collection<Long> userIds, String eventType, LensType lens, Long chatId, Object payload) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        String json = serialize(new ChatDtos.RealtimeEventEnvelope(
            eventType,
            lens,
            chatId,
            Instant.now(),
            payload
        ));
        if (json == null) {
            return;
        }
        for (Long userId : userIds) {
            if (userId == null) {
                continue;
            }
            Set<WebSocketConnection> connections = sessionsByUser.get(userId);
            if (connections == null || connections.isEmpty()) {
                continue;
            }
            for (WebSocketConnection connection : connections) {
                if (connection.isOpen()) {
                    connection.sendText(json).subscribe().with(
                        ignored -> { },
                        failure -> LOG.debugf(
                            "Failed pushing WS event %s to user %d: %s",
                            eventType,
                            userId,
                            failure.getMessage()
                        )
                    );
                }
            }
        }
    }

    private String serialize(ChatDtos.RealtimeEventEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            LOG.warnf(ex, "Failed to serialize realtime event %s", envelope.eventType());
            return null;
        }
    }
}