package com.proiect.profile;

import com.proiect.auth.AuthService;
import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import com.proiect.dating.DatingPreference;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class ProfileService {

    @Inject
    AuthService authService;

    public UserDto getUserDto(Long userId) {
        User user = User.findById(userId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }
        return UserDto.from(user);
    }

    @Transactional
    public UserDto updateCurrentUser(Long userId, UpdateUserRequest request) {
        if (request == null) {
            throw new BadRequestException("User update payload is required.");
        }
        User user = User.findById(userId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }

        if (request.username() != null && !request.username().isBlank()) {
            String normalizedUsername = request.username().trim().toLowerCase(Locale.ROOT);
            if (!normalizedUsername.equals(user.username)) {
                if (User.count("username = ?1 and id != ?2", normalizedUsername, user.id) > 0) {
                    throw new WebApplicationException(
                        Response.status(Response.Status.CONFLICT)
                            .entity(Map.of("message", "This username is already taken."))
                            .build()
                    );
                }
                user.username = normalizedUsername;
            }
        }

        if (request.firstName() != null) {
            user.firstName = blankToNull(request.firstName());
        }
        if (request.lastName() != null) {
            user.lastName = blankToNull(request.lastName());
        }
        if (request.phone() != null) {
            user.phone = blankToNull(request.phone());
        }
        if (request.birthDate() != null) {
            user.birthDate = request.birthDate();
        }
        if (request.avatarUrl() != null) {
            user.avatarUrl = blankToNull(request.avatarUrl());
        }
        if (request.city() != null) {
            user.city = blankToNull(request.city());
        }
        if (request.latitude() != null) {
            if (request.latitude() < -90.0 || request.latitude() > 90.0) {
                throw new BadRequestException("Latitude must be between -90 and 90.");
            }
            user.latitude = request.latitude();
        }
        if (request.longitude() != null) {
            if (request.longitude() < -180.0 || request.longitude() > 180.0) {
                throw new BadRequestException("Longitude must be between -180 and 180.");
            }
            user.longitude = request.longitude();
        }

        if (request.studentEmail() != null) {
            String normalizedStudentEmail = blankToNull(request.studentEmail());
            if (normalizedStudentEmail != null) {
                normalizedStudentEmail = normalizedStudentEmail.toLowerCase(Locale.ROOT);
                if (!authService.isAcademicDomain(normalizedStudentEmail)) {
                    throw new BadRequestException(
                        "Academic email must belong to a recognized university domain."
                    );
                }
                if (User.count("studentEmail = ?1 and id != ?2", normalizedStudentEmail, user.id) > 0) {
                    throw new WebApplicationException(
                        Response.status(Response.Status.CONFLICT)
                            .entity(Map.of("message", "This academic email is already registered."))
                            .build()
                    );
                }
                user.studentEmail = normalizedStudentEmail;
                if (request.university() == null && (user.university == null || user.university.isBlank())) {
                    user.university = authService.inferUniversity(normalizedStudentEmail);
                }
            } else {
                user.studentEmail = null;
            }
        }

        if (request.university() != null) {
            user.university = blankToNull(request.university());
        }

        return UserDto.from(user);
    }

    @Transactional
    public UserDto updatePresenceStatus(Long userId, PresenceStatus status) {
        User user = User.findById(userId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }
        user.presenceStatus = status;
        user.lastActiveAt = Instant.now();
        return UserDto.from(user);
    }

    public List<ProfileDto> getProfilesForUser(Long userId) {
        List<Profile> profiles = Profile.list("user.id", userId);
        profiles.sort(Comparator.comparingInt(p -> p.profileType.ordinal()));
        return profiles.stream()
            .map(p -> ProfileDto.from(p, getOrderedPhotos(p.id)))
            .toList();
    }

    public ProfileDto getProfileForUserAndLens(Long userId, LensType lensType) {
        Profile profile = Profile.find("user.id = ?1 and profileType = ?2", userId, lensType).firstResult();
        if (profile == null) {
            throw new NotFoundException("Profile not found for lens " + lensType + ".");
        }
        return ProfileDto.from(profile, getOrderedPhotos(profile.id));
    }

    public ProfileDto getPublicProfile(Long requesterUserId, Long targetUserId, LensType lensType) {
        Profile profile = Profile.find("user.id = ?1 and profileType = ?2", targetUserId, lensType).firstResult();
        if (profile == null) {
            throw new NotFoundException("Profile not found.");
        }
        if (lensType == LensType.DATE && profile.isPaused && !targetUserId.equals(requesterUserId)) {
            throw new NotFoundException("This dating profile is currently paused.");
        }
        return ProfileDto.from(profile, getOrderedPhotos(profile.id));
    }

    @Transactional
    public ProfileDto updateMyProfile(Long userId, LensType lensType, UpdateProfileRequest request) {
        if (request == null) {
            throw new BadRequestException("Profile update payload is required.");
        }
        Profile profile = Profile.find("user.id = ?1 and profileType = ?2", userId, lensType).firstResult();
        if (profile == null) {
            throw new NotFoundException("Profile not found for lens " + lensType + ".");
        }

        if (request.bio() != null) {
            profile.bio = blankToNull(request.bio());
        }
        if (request.role() != null) {
            profile.role = blankToNull(request.role());
        }
        if (request.organization() != null) {
            profile.organization = blankToNull(request.organization());
        }
        if (request.occupation() != null) {
            profile.occupation = blankToNull(request.occupation());
        }
        if (request.vibe() != null) {
            profile.vibe = blankToNull(request.vibe());
        }
        if (request.domain() != null) {
            profile.domain = blankToNull(request.domain());
        }
        if (request.availableForInternship() != null) {
            profile.availableForInternship = request.availableForInternship();
        }
        if (request.isPaused() != null) {
            profile.isPaused = request.isPaused();
            if (lensType == LensType.DATE) {
                DatingPreference pref = DatingPreference.find("user.id", userId).firstResult();
                if (pref != null) {
                    pref.isPaused = request.isPaused();
                }
            }
        }
        if (request.promptQuestion() != null) {
            profile.promptQuestion = blankToNull(request.promptQuestion());
        }
        if (request.promptAnswer() != null) {
            profile.promptAnswer = blankToNull(request.promptAnswer());
        }
        if (request.skills() != null) {
            profile.skills = sanitizeStringList(request.skills());
        }
        if (request.interests() != null) {
            profile.interests = sanitizeStringList(request.interests());
        }
        if (request.faculties() != null) {
            profile.faculties = sanitizeStringList(request.faculties());
        }
        if (request.links() != null) {
            List<ProfileLink> updatedLinks = new ArrayList<>();
            for (ProfileLinkDto link : request.links()) {
                if (link != null && link.label() != null && !link.label().isBlank()
                    && link.url() != null && !link.url().isBlank()) {
                    updatedLinks.add(new ProfileLink(link.label().trim(), link.url().trim()));
                }
            }
            profile.links = updatedLinks;
        }
        if (request.photos() != null) {
            ProfilePhoto.delete("profile.id", profile.id);
            int idx = 0;
            for (UpdateProfileRequest.ProfilePhotoInput input : request.photos()) {
                if (input == null || input.url() == null || input.url().isBlank()) {
                    continue;
                }
                ProfilePhoto photo = new ProfilePhoto();
                photo.profile = profile;
                photo.mediaAssetId = blankToNull(input.mediaAssetId());
                photo.url = input.url().trim();
                photo.sortOrder = input.sortOrder() != null ? input.sortOrder() : idx;
                photo.isPrimary = Boolean.TRUE.equals(input.isPrimary()) || idx == 0;
                photo.persist();
                idx++;
            }
        }

        return ProfileDto.from(profile, getOrderedPhotos(profile.id));
    }

    @Transactional
    public ProfileDto updateSessionState(Long currentUserId, Long profileId, String sessionState) {
        if (profileId == null) {
            throw new BadRequestException("profileId is required.");
        }
        Profile profile = Profile.findById(profileId);
        if (profile == null) {
            throw new NotFoundException("Profile not found.");
        }
        if (!profile.user.id.equals(currentUserId)) {
            throw new ForbiddenException("You do not have permission to modify this profile.");
        }

        profile.sessionState = sessionState;
        profile.user.activeLens = profile.profileType;
        return ProfileDto.from(profile, getOrderedPhotos(profile.id));
    }

    @Transactional
    public List<LensDto> saveLensPreferences(Long currentUserId, Long profileId, List<String> preferredLensNames) {
        if (profileId == null) {
            throw new BadRequestException("profileId is required.");
        }
        if (preferredLensNames == null) {
            throw new BadRequestException("lensNames list is required.");
        }
        Profile profile = Profile.findById(profileId);
        if (profile == null) {
            throw new NotFoundException("Profile not found.");
        }
        if (!profile.user.id.equals(currentUserId)) {
            throw new ForbiddenException("You do not have permission to modify lenses for this profile.");
        }

        Lens.update("active = false where profile.id = ?1", profile.id);

        for (String rawLensName : preferredLensNames) {
            LensType parsedLens = LensType.fromString(rawLensName);
            String canonicalName = parsedLens.name();
            Lens existing = Lens.find("profile.id = ?1 and name = ?2", profile.id, canonicalName).firstResult();
            if (existing != null) {
                existing.active = true;
                existing.lensType = parsedLens;
            } else {
                Lens newLens = new Lens();
                newLens.profile = profile;
                newLens.lensType = parsedLens;
                newLens.name = canonicalName;
                newLens.active = true;
                newLens.persist();
            }
        }

        List<Lens> updated = Lens.list("profile.id", profile.id);
        return updated.stream().map(LensDto::from).toList();
    }

    public List<LensDto> getLensesForUser(Long currentUserId) {
        List<Lens> lenses = Lens.list("profile.user.id", currentUserId);
        return lenses.stream().map(LensDto::from).toList();
    }

    private List<ProfilePhoto> getOrderedPhotos(Long profileId) {
        return ProfilePhoto.list("profile.id", Sort.by("sortOrder").and("id"), profileId);
    }

    private static List<String> sanitizeStringList(List<String> input) {
        List<String> result = new ArrayList<>();
        for (String item : input) {
            if (item != null && !item.isBlank()) {
                String trimmed = item.trim();
                if (!result.contains(trimmed)) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
