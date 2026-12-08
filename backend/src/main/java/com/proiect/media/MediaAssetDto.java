package com.proiect.media;

import java.time.Instant;

public record MediaAssetDto(
    String id,
    String url,
    String fileName,
    long fileSize,
    String mimeType,
    MediaKind kind,
    Instant createdAt
) {
    public static MediaAssetDto from(MediaAsset asset) {
        return new MediaAssetDto(
            asset.id,
            "/api/media/" + asset.id,
            asset.originalFileName,
            asset.fileSize,
            asset.mimeType,
            asset.kind,
            asset.createdAt
        );
    }
}
