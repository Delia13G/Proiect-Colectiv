package com.proiect.common;

import java.util.List;
import java.util.Optional;

/**
 * Cross-module chat provisioning contract.
 * Implemented by Dev 4 in {@code com.proiect.chat}; allows Dev 2 (PRO connections/projects)
 * and Dev 3 (Social squads / Dating matches) to provision conversations without coupling to chat internals.
 */
public interface ChatProvisioningService {

    Optional<Long> ensureDirectChat(LensType lens, Long userAId, Long userBId, String initialMessage);

    Optional<Long> createGroupChat(LensType lens, Long creatorId, String name, String description, List<Long> memberIds);

    void addParticipant(Long conversationId, Long userId);

    void removeParticipant(Long conversationId, Long userId);
}
