package com.proiect.profile;

import java.util.List;

public record UpdateProfileRequest(
    String bio,
    String role,
    String organization,
    String occupation,
    String vibe,
    String domain,
    Boolean availableForInternship,
    Boolean isPaused,
    String promptQuestion,
    String promptAnswer,
    List<String> skills,
    List<String> interests,
    List<String> faculties,
    List<ProfileLinkDto> links,
    List<ProfilePhotoInput> photos
) {
    public record ProfilePhotoInput(
        String mediaAssetId,
        String url,
        Integer sortOrder,
        Boolean isPrimary
    ) {
    }
}
