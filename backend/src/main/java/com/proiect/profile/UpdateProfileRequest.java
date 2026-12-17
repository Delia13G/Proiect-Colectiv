package com.proiect.profile;

import java.util.List;

public record UpdateProfileRequest(
    String bio,
    String role,
    String organization,
    String occupation,
    String vibe,
    String domain,
    String avatarOverrideUrl,
    String availability,
    Boolean availableForInternship,
    String lookingFor,
    Boolean showUniversity,
    Boolean isPaused,
    String promptQuestion,
    String promptAnswer,
    List<ProfilePromptInput> prompts,
    List<String> skills,
    List<String> interests,
    List<String> faculties,
    List<ProfileLinkDto> links,
    List<ProfilePhotoInput> photos
) {
    // Constructor backwards-compatible pentru teste / apeluri existente
    public UpdateProfileRequest(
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
        this(
            bio,
            role,
            organization,
            occupation,
            vibe,
            domain,
            null,
            null,
            availableForInternship,
            null,
            null,
            isPaused,
            promptQuestion,
            promptAnswer,
            null,
            skills,
            interests,
            faculties,
            links,
            photos
        );
    }

    public record ProfilePhotoInput(
        String mediaAssetId,
        String url,
        String caption,
        Integer sortOrder,
        Boolean isPrimary
    ) {
        public ProfilePhotoInput(String mediaAssetId, String url, Integer sortOrder, Boolean isPrimary) {
            this(mediaAssetId, url, null, sortOrder, isPrimary);
        }
    }

    public record ProfilePromptInput(
        String question,
        String answer,
        Integer sortOrder
    ) {
    }
}