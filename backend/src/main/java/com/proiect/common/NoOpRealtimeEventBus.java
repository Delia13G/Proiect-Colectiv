package com.proiect.common;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;
import org.jboss.logging.Logger;

@ApplicationScoped
@DefaultBean
public class NoOpRealtimeEventBus implements RealtimeEventBus {

    private static final Logger LOG = Logger.getLogger(NoOpRealtimeEventBus.class);

    @Override
    public void publishToUser(Long userId, String eventType, LensType lens, Long chatId, Object payload) {
        LOG.debugf("NoOpRealtimeEventBus.publishToUser: userId=%s event=%s lens=%s", userId, eventType, lens);
    }

    @Override
    public void publishToUsers(Collection<Long> userIds, String eventType, LensType lens, Long chatId, Object payload) {
        LOG.debugf("NoOpRealtimeEventBus.publishToUsers: users=%s event=%s lens=%s", userIds, eventType, lens);
    }
}
