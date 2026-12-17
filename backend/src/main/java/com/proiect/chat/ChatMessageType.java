package com.proiect.chat;

import java.util.Locale;

import jakarta.ws.rs.BadRequestException;

public enum ChatMessageType {
    TEXT,
    IMAGE,
    AUDIO,
    FILE,
    ATTACHMENTS;

    public static ChatMessageType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return TEXT;
        }
        try {
            return ChatMessageType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid message type: " + raw);
        }
    }

    public String toClientValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}