package com.proiect.pro;

public record ConnectRequest(
    Long targetProfileId,
    String targetName,
    String pitchMessage
) {
}
