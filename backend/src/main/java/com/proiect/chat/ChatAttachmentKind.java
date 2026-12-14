package com.proiect.chat;

import java.util.Locale;

import jakarta.ws.rs.BadRequestException;

public enum ChatAttachmentKind {
    IMAGE,
    AUDIO,
    FILE;

    public static ChatAttachmentKind fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return FILE;
        }
        try {
            return ChatAttachmentKind.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid attachment kind: " + raw);
        }
    }

    public String toClientValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}