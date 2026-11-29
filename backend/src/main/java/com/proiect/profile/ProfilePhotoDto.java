package com.proiect.profile;

public record ProfilePhotoDto(
    Long id,
    String mediaAssetId,
    String url,
    int sortOrder,
    boolean isPrimary
) {
    public static ProfilePhotoDto from(ProfilePhoto photo) {
        return new ProfilePhotoDto(
            photo.id,
            photo.mediaAssetId,
            photo.url,
            photo.sortOrder,
            photo.isPrimary
        );
    }
}
