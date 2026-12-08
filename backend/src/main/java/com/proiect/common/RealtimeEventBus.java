package com.proiect.common;

import java.util.Collection;

/**
 * Real-time WebSocket event publishing contract.
 * Implemented by Dev 4 in {@code com.proiect.chat}; allows Dev 2 (notifications) and Dev 3 (matches/likes)
 * to push live events to online users without depending on WebSocket session management.
 */
public interface RealtimeEventBus {

    void publishToUser(Long userId, String eventType, LensType lens, Long chatId, Object payload);

    void publishToUsers(Collection<Long> userIds, String eventType, LensType lens, Long chatId, Object payload);
}
