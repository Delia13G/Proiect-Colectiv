package com.proiect.profile;

import com.proiect.auth.AuthService;
import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import com.proiect.dating.DatingPreference;
import com.proiect.dating.UserBlock;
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
import java.util.Set;

@ApplicationScoped
public class ProfileService {

    private static final int MAX_DATE_PROMPTS = 3;
    private static final int MAX_PROFILE_PHOTOS = 6;

    private static final Set<String> ALLOWED_PRO_AVAILABILITIES = Set.of(
        "open-to-projects",
        "open-to-internships",
        "open-to-mentoring",
        "focused"
    );

    private static final Set<String> ALLOWED_DATE_LOOKING_FOR = Set.of(
        "relationship",
        "casual",
        "friends-first",
        "figuring-it-out"
    );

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
            .map(p -> toProfileDto(p, false))
            .toList();
    }

    public ProfileDto getProfileForUserAndLens(Long userId, LensType lensType) {
        Profile profile = Profile.find("user.id = ?1 and profileType = ?2", userId, lensType).firstResult();
        if (profile == null) {
            throw new NotFoundException("Profile not found for lens " + lensType + ".");
        }
        return toProfileDto(profile, false);
    }

    public ProfileDto getPublicProfile(Long requesterUserId, Long targetUserId, LensType lensType) {
        Profile profile = Profile.find("user.id = ?1 and profileType = ?2", targetUserId, lensType).firstResult();
        if (profile == null) {
            throw new NotFoundException("Profile not found.");
        }
        if (lensType == LensType.DATE && profile.isPaused && !targetUserId.equals(requesterUserId)) {
            throw new NotFoundException("This dating profile is currently paused.");
        }
        boolean hideUniversity = lensType == LensType.DATE
            && !profile.showUniversity
            && !targetUserId.equals(requesterUserId);
        return toProfileDto(profile, hideUniversity);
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
        if (request.avatarOverrideUrl() != null) {
            profile.avatarOverrideUrl = blankToNull(request.avatarOverrideUrl());
        }

        if (request.availability() != null) {
            String normalizedAvailability = blankToNull(request.availability());
            if (normalizedAvailability != null) {
                normalizedAvailability = normalizedAvailability.toLowerCase(Locale.ROOT);
                if (!ALLOWED_PRO_AVAILABILITIES.contains(normalizedAvailability)) {
                    throw new BadRequestException(
                        "Invalid availability value. Allowed: " + ALLOWED_PRO_AVAILABILITIES
                    );
                }
            }
            profile.availability = normalizedAvailability;
            if (request.availableForInternship() == null) {
                profile.availableForInternship = "open-to-internships".equals(normalizedAvailability);
            }
        }
        if (request.availableForInternship() != null) {
            profile.availableForInternship = request.availableForInternship();
            if (request.availability() == null && profile.availability == null && profile.availableForInternship) {
                profile.availability = "open-to-internships";
            }
        }

        if (request.lookingFor() != null) {
            String normalizedLookingFor = blankToNull(request.lookingFor());
            if (normalizedLookingFor != null) {
                normalizedLookingFor = normalizedLookingFor.toLowerCase(Locale.ROOT);
                if (!ALLOWED_DATE_LOOKING_FOR.contains(normalizedLookingFor)) {
                    throw new BadRequestException(
                        "Invalid lookingFor value. Allowed: " + ALLOWED_DATE_LOOKING_FOR
                    );
                }
            }
            profile.lookingFor = normalizedLookingFor;
        }

        if (request.showUniversity() != null) {
            profile.showUniversity = request.showUniversity();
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

        if (request.prompts() != null) {
            List<UpdateProfileRequest.ProfilePromptInput> validPrompts = new ArrayList<>();
            for (UpdateProfileRequest.ProfilePromptInput input : request.prompts()) {
                if (input == null) {
                    continue;
                }
                String q = blankToNull(input.question());
                String a = blankToNull(input.answer());
                if (q != null && a != null) {
                    validPrompts.add(new UpdateProfileRequest.ProfilePromptInput(q, a, input.sortOrder()));
                }
            }
            if (validPrompts.size() > MAX_DATE_PROMPTS) {
                throw new BadRequestException("A maximum of " + MAX_DATE_PROMPTS + " prompts is allowed.");
            }
            ProfilePrompt.delete("profile.id", profile.id);
            int idx = 0;
            for (UpdateProfileRequest.ProfilePromptInput input : validPrompts) {
                ProfilePrompt prompt = new ProfilePrompt();
                prompt.profile = profile;
                prompt.question = input.question();
                prompt.answer = input.answer();
                prompt.sortOrder = input.sortOrder() != null ? input.sortOrder() : idx;
                prompt.persist();
                idx++;
            }
            if (!validPrompts.isEmpty()) {
                profile.promptQuestion = validPrompts.get(0).question();
                profile.promptAnswer = validPrompts.get(0).answer();
            } else {
                profile.promptQuestion = null;
                profile.promptAnswer = null;
            }
        } else {
            boolean legacyPromptUpdated = false;
            if (request.promptQuestion() != null) {
                profile.promptQuestion = blankToNull(request.promptQuestion());
                legacyPromptUpdated = true;
            }
            if (request.promptAnswer() != null) {
                profile.promptAnswer = blankToNull(request.promptAnswer());
                legacyPromptUpdated = true;
            }
            if (legacyPromptUpdated) {
                ProfilePrompt.delete("profile.id", profile.id);
                if (profile.promptQuestion != null && profile.promptAnswer != null) {
                    ProfilePrompt prompt = new ProfilePrompt();
                    prompt.profile = profile;
                    prompt.question = profile.promptQuestion;
                    prompt.answer = profile.promptAnswer;
                    prompt.sortOrder = 0;
                    prompt.persist();
                }
            }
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
            List<UpdateProfileRequest.ProfilePhotoInput> validPhotos = request.photos().stream()
                .filter(input -> input != null && input.url() != null && !input.url().isBlank())
                .toList();
            if (validPhotos.size() > MAX_PROFILE_PHOTOS) {
                throw new BadRequestException("A maximum of " + MAX_PROFILE_PHOTOS + " photos is allowed.");
            }
            ProfilePhoto.delete("profile.id", profile.id);
            int idx = 0;
            for (UpdateProfileRequest.ProfilePhotoInput input : validPhotos) {
                ProfilePhoto photo = new ProfilePhoto();
                photo.profile = profile;
                photo.mediaAssetId = blankToNull(input.mediaAssetId());
                photo.url = input.url().trim();
                photo.caption = blankToNull(input.caption());
                photo.sortOrder = input.sortOrder() != null ? input.sortOrder() : idx;
                photo.isPrimary = Boolean.TRUE.equals(input.isPrimary()) || idx == 0;
                photo.persist();
                idx++;
            }
        }

        return toProfileDto(profile, false);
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
        return toProfileDto(profile, false);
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

    public List<BlockedUserDto> listBlockedUsers(Long currentUserId) {
        List<UserBlock> blocks = UserBlock.list("userId", Sort.descending("createdAt").and("id"), currentUserId);
        List<BlockedUserDto> result = new ArrayList<>();
        for (UserBlock block : blocks) {
            User blockedUser = User.findById(block.blockedUserId);
            if (blockedUser != null) {
                result.add(BlockedUserDto.from(blockedUser, block.createdAt));
            }
        }
        return result;
    }

    @Transactional
    public void blockUser(Long currentUserId, Long targetUserId) {
        if (targetUserId == null) {
            throw new BadRequestException("Target userId is required.");
        }
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("You cannot block yourself.");
        }
        User targetUser = User.findById(targetUserId);
        if (targetUser == null) {
            throw new NotFoundException("User not found.");
        }
        long existing = UserBlock.count("userId = ?1 and blockedUserId = ?2", currentUserId, targetUserId);
        if (existing == 0) {
            UserBlock block = new UserBlock();
            block.userId = currentUserId;
            block.blockedUserId = targetUserId;
            block.persist();
        }
    }

    @Transactional
    public void unblockUser(Long currentUserId, Long targetUserId) {
        if (targetUserId == null || currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Invalid target userId.");
        }
        UserBlock.delete("userId = ?1 and blockedUserId = ?2", currentUserId, targetUserId);
    }

    private ProfileDto toProfileDto(Profile profile, boolean hideUniversity) {
        return ProfileDto.from(
            profile,
            getOrderedPhotos(profile.id),
            getOrderedPrompts(profile.id),
            hideUniversity
        );
    }

    private List<ProfilePhoto> getOrderedPhotos(Long profileId) {
        return ProfilePhoto.list("profile.id", Sort.by("sortOrder").and("id"), profileId);
    }

    private List<ProfilePrompt> getOrderedPrompts(Long profileId) {
        return ProfilePrompt.list("profile.id", Sort.by("sortOrder").and("id"), profileId);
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