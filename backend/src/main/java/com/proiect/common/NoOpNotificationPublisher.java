package com.proiect.common;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

@ApplicationScoped
@DefaultBean
public class NoOpNotificationPublisher implements NotificationPublisher {

    private static final Logger LOG = Logger.getLogger(NoOpNotificationPublisher.class);

    @Override
    public void publish(Long userId, LensType lens, String type, String title, String body, String referenceId) {
        LOG.debugf("NoOpNotificationPublisher: userId=%s lens=%s type=%s ref=%s", userId, lens, type, referenceId);
    }
}
