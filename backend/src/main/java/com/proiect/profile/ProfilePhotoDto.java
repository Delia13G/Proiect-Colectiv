package com.proiect.profile;

public record ProfilePhotoDto(
    Long id,
    String mediaAssetId,
    String url,
    String caption,
    int sortOrder,
    boolean isPrimary
) {
    public ProfilePhotoDto(Long id, String mediaAssetId, String url, int sortOrder, boolean isPrimary) {
        this(id, mediaAssetId, url, null, sortOrder, isPrimary);
    }

    public static ProfilePhotoDto from(ProfilePhoto photo) {
        return new ProfilePhotoDto(
            photo.id,
            photo.mediaAssetId,
            photo.url,
            photo.caption,
            photo.sortOrder,
            photo.isPrimary
        );
    }
}