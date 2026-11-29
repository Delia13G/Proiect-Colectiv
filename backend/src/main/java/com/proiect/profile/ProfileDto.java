package com.proiect.profile;

import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import java.time.Instant;
import java.util.List;

public record ProfileDto(
    Long id,
    Long userId,
    String username,
    String displayName,
    Integer age,
    String avatarUrl,
    String university,
    String city,
    boolean isVerifiedStudent,
    PresenceStatus presenceStatus,
    LensType profileType,
    String bio,
    String role,
    String organization,
    String occupation,
    String vibe,
    String domain,
    boolean availableForInternship,
    boolean isPaused,
    String sessionState,
    String promptQuestion,
    String promptAnswer,
    List<String> skills,
    List<String> interests,
    List<String> faculties,
    List<ProfileLinkDto> links,
    List<ProfilePhotoDto> photos,
    Instant updatedAt
) {
    public static ProfileDto from(Profile profile, List<ProfilePhoto> photos) {
        User user = profile.user;
        return new ProfileDto(
            profile.id,
            user.id,
            user.username,
            user.displayName(),
            user.computeAge(),
            user.avatarUrl,
            user.university,
            user.city,
            user.isVerifiedStudent(),
            user.presenceStatus,
            profile.profileType,
            profile.bio,
            profile.role,
            profile.organization,
            profile.occupation,
            profile.vibe,
            profile.domain,
            profile.availableForInternship,
            profile.isPaused,
            profile.sessionState,
            profile.promptQuestion,
            profile.promptAnswer,
            profile.skills != null ? List.copyOf(profile.skills) : List.of(),
            profile.interests != null ? List.copyOf(profile.interests) : List.of(),
            profile.faculties != null ? List.copyOf(profile.faculties) : List.of(),
            profile.links != null ? profile.links.stream().map(ProfileLinkDto::from).toList() : List.of(),
            photos != null ? photos.stream().map(ProfilePhotoDto::from).toList() : List.of(),
            profile.updatedAt
        );
    }
}
