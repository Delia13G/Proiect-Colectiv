package com.proiect.common;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;
import org.jboss.logging.Logger;

@ApplicationScoped
@DefaultBean
public class NoOpChatProvisioningService implements ChatProvisioningService {

    private static final Logger LOG = Logger.getLogger(NoOpChatProvisioningService.class);

    @Override
    public Optional<Long> ensureDirectChat(LensType lens, Long userAId, Long userBId, String initialMessage) {
        LOG.debugf("NoOpChatProvisioningService.ensureDirectChat: lens=%s users=[%s,%s]", lens, userAId, userBId);
        return Optional.empty();
    }

    @Override
    public Optional<Long> createGroupChat(LensType lens, Long creatorId, String name, String description, List<Long> memberIds) {
        LOG.debugf("NoOpChatProvisioningService.createGroupChat: lens=%s creator=%s name=%s", lens, creatorId, name);
        return Optional.empty();
    }

    @Override
    public void addParticipant(Long conversationId, Long userId) {
        LOG.debugf("NoOpChatProvisioningService.addParticipant: conversationId=%s userId=%s", conversationId, userId);
    }

    @Override
    public void removeParticipant(Long conversationId, Long userId) {
        LOG.debugf("NoOpChatProvisioningService.removeParticipant: conversationId=%s userId=%s", conversationId, userId);
    }
}
