package com.proiect.common;

/**
 * Cross-lens notification publishing contract.
 * Implemented by Dev 2 in {@code com.proiect.notification}; falls back to {@link NoOpNotificationPublisher}
 * until the real CDI bean is present.
 */
public interface NotificationPublisher {

    void publish(Long userId, LensType lens, String type, String title, String body, String referenceId);
}
