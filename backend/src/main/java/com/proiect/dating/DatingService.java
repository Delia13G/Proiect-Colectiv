package com.proiect.dating;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import com.proiect.common.NotificationPublisher;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.ProfilePhotoDto;
import com.proiect.profile.ProfilePrompt;
import com.proiect.profile.ProfilePromptDto;
import com.proiect.profile.User;

import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

@ApplicationScoped
public class DatingService {

    @Inject
    ChatProvisioningService chatProvisioningService;

    @Inject
    NotificationPublisher notificationPublisher;

    public record DatingProfileDto(
        Long id,
        String firstName,
        String lastName,
        String username,
        String avatarUrl,
        String university,
        String city,
        Double latitude,
        Double longitude,
        String presenceStatus,
        String bio,
        String vibe,
        String lookingFor,
        boolean isVerifiedStudent,
        List<String> interests,
        List<ProfilePhotoDto> photos,
        List<ProfilePromptDto> prompts,
        Integer age,
        double distanceKm,
        boolean isLiked,
        boolean isSuperLiked,
        boolean isMatched
    ) {
    }

    public record SwipeRequest(
        Long targetUserId,
        String direction
    ) {
    }

    public record SwipeResultDto(
        boolean matched,
        Long matchId,
        Long chatId
    ) {
    }

    public record DatingMatchDto(
        Long id,
        Long userOneId,
        Long userTwoId,
        Long chatRoomId,
        Instant matchedAt,
        DatingProfileDto profile
    ) {
    }

    public record DatingPreferencesDto(
        int minAge,
        int maxAge,
        int maxDistanceKm,
        List<String> interests,
        boolean verifiedStudentsOnly,
        boolean sameUniversityOnly,
        boolean isPaused
    ) {
    }

    private void validateStudentFilters(User currentUser, boolean verifiedStudentsOnly, boolean sameUniversityOnly) {
        if ((verifiedStudentsOnly || sameUniversityOnly) && !currentUser.isVerifiedStudent()) {
            throw new WebApplicationException(
                Response.status(Response.Status.FORBIDDEN)
                    .entity("Student or university-only dating filters require a verified student account.")
                    .build()
            );
        }
    }

    @Transactional
    public DatingPreferencesDto getPreferences(Long currentUserId) {
        User user = User.findById(currentUserId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }
        DatingPreference pref = DatingPreference.find("user", user).firstResult();
        if (pref == null) {
            pref = new DatingPreference();
            pref.user = user;
            pref.minAge = 18;
            pref.maxAge = 35;
            pref.maxDistanceKm = 50;
            pref.verifiedStudentsOnly = false;
            pref.sameUniversityOnly = false;
            pref.isPaused = false;
            pref.persist();
        }
        return new DatingPreferencesDto(
            pref.minAge,
            pref.maxAge,
            pref.maxDistanceKm,
            pref.interests,
            pref.verifiedStudentsOnly,
            pref.sameUniversityOnly,
            pref.isPaused
        );
    }

    @Transactional
    public DatingPreferencesDto updatePreferences(Long currentUserId, DatingPreferencesDto req) {
        if (req == null) {
            throw new BadRequestException("Dating preferences payload is required.");
        }
        User user = User.findById(currentUserId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }
        validateStudentFilters(user, req.verifiedStudentsOnly(), req.sameUniversityOnly());

        DatingPreference pref = DatingPreference.find("user", user).firstResult();
        if (pref == null) {
            pref = new DatingPreference();
            pref.user = user;
        }
        pref.minAge = req.minAge();
        pref.maxAge = req.maxAge();
        pref.maxDistanceKm = req.maxDistanceKm();
        pref.interests = req.interests() != null ? new ArrayList<>(req.interests()) : new ArrayList<>();
        pref.verifiedStudentsOnly = req.verifiedStudentsOnly();
        pref.sameUniversityOnly = req.sameUniversityOnly();
        pref.isPaused = req.isPaused();
        pref.persist();

        Profile dateProfile = Profile.find("user = ?1 and profileType = ?2", user, LensType.DATE).firstResult();
        if (dateProfile != null) {
            dateProfile.isPaused = req.isPaused();
        }

        return new DatingPreferencesDto(
            pref.minAge,
            pref.maxAge,
            pref.maxDistanceKm,
            pref.interests,
            pref.verifiedStudentsOnly,
            pref.sameUniversityOnly,
            pref.isPaused
        );
    }

    public List<DatingProfileDto> explore(
        Long currentUserId,
        Integer minAge,
        Integer maxAge,
        Double maxDistanceKm,
        Boolean verifiedStudentsOnly,
        Boolean sameUniversityOnly,
        String interest
    ) {
        User currentUser = User.findById(currentUserId);
        if (currentUser == null) {
            throw new NotFoundException("Current user not found.");
        }

        DatingPreference pref = DatingPreference.find("user", currentUser).firstResult();
        int effectiveMinAge = minAge != null ? minAge : (pref != null ? pref.minAge : 18);
        int effectiveMaxAge = maxAge != null ? maxAge : (pref != null ? pref.maxAge : 35);
        double effectiveMaxDistance = maxDistanceKm != null ? maxDistanceKm : (pref != null ? pref.maxDistanceKm : 50.0);
        boolean effectiveVerifiedOnly = verifiedStudentsOnly != null ? verifiedStudentsOnly : (pref != null && pref.verifiedStudentsOnly);
        boolean effectiveSameUniOnly = sameUniversityOnly != null ? sameUniversityOnly : (pref != null && pref.sameUniversityOnly);

        validateStudentFilters(currentUser, effectiveVerifiedOnly, effectiveSameUniOnly);

        List<UserBlock> blocks1 = UserBlock.find("userId", currentUserId).list();
        List<UserBlock> blocks2 = UserBlock.find("blockedUserId", currentUserId).list();
        List<Long> blockedIds = new ArrayList<>();
        for (UserBlock b : blocks1) blockedIds.add(b.blockedUserId);
        for (UserBlock b : blocks2) blockedIds.add(b.userId);

        List<DatingSwipe> swipes = DatingSwipe.find("userId", currentUserId).list();
        List<Long> swipedIds = swipes.stream().map(s -> s.targetUserId).collect(Collectors.toList());

        List<DatingMatch> matches = DatingMatch.find("userOneId = ?1 or userTwoId = ?1", currentUserId).list();
        List<Long> matchedIds = new ArrayList<>();
        for (DatingMatch m : matches) {
            matchedIds.add(m.userOneId.equals(currentUserId) ? m.userTwoId : m.userOneId);
        }

        List<User> allUsers = User.listAll();
        List<DatingProfileDto> result = new ArrayList<>();

        for (User u : allUsers) {
            if (u.id.equals(currentUserId)) continue;
            if (blockedIds.contains(u.id)) continue;
            if (swipedIds.contains(u.id)) continue;
            if (matchedIds.contains(u.id)) continue;

            DatingPreference targetPref = DatingPreference.find("user", u).firstResult();
            if (targetPref != null && targetPref.isPaused) {
                continue;
            }

            Profile profile = Profile.find("user = ?1 and profileType = ?2", u, LensType.DATE).firstResult();
            if (profile != null && profile.isPaused) {
                continue;
            }
            if (profile == null) {
                profile = Profile.find("user = ?1", u).firstResult();
            }

            if (effectiveVerifiedOnly && !u.isVerifiedStudent()) {
                continue;
            }
            if (effectiveSameUniOnly) {
                if (currentUser.university == null || !currentUser.university.equalsIgnoreCase(u.university)) {
                    continue;
                }
            }

            int age = u.computeAge() != null ? u.computeAge() : 22;
            if (age < effectiveMinAge || age > effectiveMaxAge) {
                continue;
            }

            double distance = calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude);
            if (distance > effectiveMaxDistance) {
                continue;
            }

            List<String> interests = profile != null && profile.interests != null ? profile.interests : new ArrayList<>();
            if (interest != null && !interest.trim().isEmpty()) {
                boolean matchesInterest = interests.stream().anyMatch(i -> i.toLowerCase().contains(interest.toLowerCase()));
                if (!matchesInterest) continue;
            }

            result.add(toProfileDto(u, profile, age, distance, false, false, false));
        }

        return result;
    }

    @Transactional
    public SwipeResultDto swipe(Long currentUserId, SwipeRequest request) {
        if (request == null || request.targetUserId() == null || request.direction() == null) {
            throw new BadRequestException("Target user ID and direction are required.");
        }
        if (currentUserId.equals(request.targetUserId())) {
            throw new BadRequestException("Cannot swipe on yourself.");
        }

        User targetUser = User.findById(request.targetUserId());
        if (targetUser == null) {
            throw new NotFoundException("Target user not found.");
        }

        long blockCount = UserBlock.count(
            "(userId = ?1 and blockedUserId = ?2) or (userId = ?2 and blockedUserId = ?1)",
            currentUserId,
            request.targetUserId()
        );
        if (blockCount > 0) {
            throw new ForbiddenException("Cannot interact with this user due to blocks.");
        }

        String dir = request.direction().trim().toUpperCase();
        if (!dir.equals("PASS") && !dir.equals("LIKE") && !dir.equals("SUPER_LIKE")) {
            throw new BadRequestException("Invalid swipe direction. Allowed: PASS, LIKE, SUPER_LIKE.");
        }

        DatingSwipe swipe = DatingSwipe.find("userId = ?1 and targetUserId = ?2", currentUserId, request.targetUserId()).firstResult();
        if (swipe == null) {
            swipe = new DatingSwipe();
            swipe.userId = currentUserId;
            swipe.targetUserId = request.targetUserId();
        }
        swipe.direction = dir;
        swipe.persist();

        if (dir.equals("LIKE") || dir.equals("SUPER_LIKE")) {
            DatingSwipe targetSwipe = DatingSwipe.find(
                "userId = ?1 and targetUserId = ?2 and direction in ('LIKE', 'SUPER_LIKE')",
                request.targetUserId(),
                currentUserId
            ).firstResult();
            if (targetSwipe != null) {
                Long u1 = Math.min(currentUserId, request.targetUserId());
                Long u2 = Math.max(currentUserId, request.targetUserId());

                DatingMatch existingMatch = DatingMatch.find(
                    "(userOneId = ?1 and userTwoId = ?2) or (userOneId = ?2 and userTwoId = ?1)",
                    u1,
                    u2
                ).firstResult();
                if (existingMatch == null) {
                    existingMatch = new DatingMatch();
                    existingMatch.userOneId = u1;
                    existingMatch.userTwoId = u2;

                    Optional<Long> chatId = chatProvisioningService.ensureDirectChat(
                        LensType.DATE, currentUserId, request.targetUserId(), "It's a match!"
                    );
                    if (chatId.isPresent()) {
                        existingMatch.chatRoomId = chatId.get();
                    } else {
                        existingMatch.chatRoomId = 1L;
                    }
                    existingMatch.persist();

                    User currentUser = User.findById(currentUserId);
                    notificationPublisher.publish(
                        request.targetUserId(),
                        LensType.DATE,
                        "DATING_MATCH",
                        "It's a Match! 🎉",
                        "You and " + (currentUser != null ? currentUser.displayName() : "someone") + " liked each other.",
                        existingMatch.id.toString()
                    );
                }

                return new SwipeResultDto(true, existingMatch.id, existingMatch.chatRoomId);
            }
        }

        return new SwipeResultDto(false, null, null);
    }

    @Transactional
    public void unmatch(Long currentUserId, Long matchId) {
        DatingMatch match = DatingMatch.findById(matchId);
        if (match == null) {
            throw new NotFoundException("Match not found.");
        }
        if (!match.userOneId.equals(currentUserId) && !match.userTwoId.equals(currentUserId)) {
            throw new ForbiddenException("You do not have permission to remove this match.");
        }
        match.delete();
    }

    public List<DatingMatchDto> getMatches(Long currentUserId) {
        List<DatingMatch> matches = DatingMatch.find("userOneId = ?1 or userTwoId = ?1", currentUserId).list();
        List<DatingMatchDto> result = new ArrayList<>();

        for (DatingMatch m : matches) {
            Long otherUserId = m.userOneId.equals(currentUserId) ? m.userTwoId : m.userOneId;
            User otherUser = User.findById(otherUserId);
            if (otherUser == null) continue;

            Profile profile = Profile.find("user = ?1 and profileType = ?2", otherUser, LensType.DATE).firstResult();
            if (profile == null) {
                profile = Profile.find("user = ?1", otherUser).firstResult();
            }

            int age = otherUser.computeAge() != null ? otherUser.computeAge() : 22;
            DatingProfileDto profileDto = toProfileDto(otherUser, profile, age, 0.0, true, false, true);

            result.add(new DatingMatchDto(
                m.id,
                m.userOneId,
                m.userTwoId,
                m.chatRoomId,
                m.matchedAt,
                profileDto
            ));
        }

        return result;
    }

    public List<DatingProfileDto> getLikesReceived(Long currentUserId) {
        List<DatingSwipe> likes = DatingSwipe.<DatingSwipe>find(
            "targetUserId = ?1 and direction in ('LIKE', 'SUPER_LIKE')",
            currentUserId
        ).list();
        List<Long> likedByMe = DatingSwipe.<DatingSwipe>find("userId = ?1", currentUserId).list()
            .stream().map(s -> s.targetUserId).collect(Collectors.toList());

        List<DatingMatch> matches = DatingMatch.find("userOneId = ?1 or userTwoId = ?1", currentUserId).list();
        List<Long> matchedIds = new ArrayList<>();
        for (DatingMatch m : matches) {
            matchedIds.add(m.userOneId.equals(currentUserId) ? m.userTwoId : m.userOneId);
        }

        List<DatingProfileDto> result = new ArrayList<>();
        for (DatingSwipe swipe : likes) {
            if (likedByMe.contains(swipe.userId) || matchedIds.contains(swipe.userId)) {
                continue;
            }
            User u = User.findById(swipe.userId);
            if (u == null) continue;

            Profile profile = Profile.find("user = ?1 and profileType = ?2", u, LensType.DATE).firstResult();
            if (profile == null) {
                profile = Profile.find("user = ?1", u).firstResult();
            }

            int age = u.computeAge() != null ? u.computeAge() : 22;
            result.add(toProfileDto(
                u,
                profile,
                age,
                0.0,
                swipe.direction.equals("LIKE"),
                swipe.direction.equals("SUPER_LIKE"),
                false
            ));
        }

        return result;
    }

    private DatingProfileDto toProfileDto(
        User u,
        Profile profile,
        int age,
        double distance,
        boolean isLiked,
        boolean isSuperLiked,
        boolean isMatched
    ) {
        List<ProfilePhotoDto> photos = profile != null
            ? ProfilePhoto.<ProfilePhoto>list("profile.id", Sort.by("sortOrder").and("id"), profile.id)
                .stream().map(ProfilePhotoDto::from).toList()
            : List.of();

        List<ProfilePromptDto> prompts = profile != null
            ? ProfilePrompt.<ProfilePrompt>list("profile.id", Sort.by("sortOrder").and("id"), profile.id)
                .stream().map(ProfilePromptDto::from).toList()
            : List.of();

        String resolvedAvatar = u.avatarUrl;
        if (profile != null && profile.avatarOverrideUrl != null && !profile.avatarOverrideUrl.isBlank()) {
            resolvedAvatar = profile.avatarOverrideUrl;
        } else if (!photos.isEmpty()) {
            resolvedAvatar = photos.get(0).url();
        }

        boolean hideUni = profile != null && profile.profileType == LensType.DATE && !profile.showUniversity;

        return new DatingProfileDto(
            u.id,
            u.firstName,
            u.lastName,
            u.username,
            resolvedAvatar,
            hideUni ? null : u.university,
            u.city,
            u.latitude,
            u.longitude,
            String.valueOf(u.presenceStatus),
            profile != null ? profile.bio : null,
            profile != null ? profile.vibe : null,
            profile != null ? profile.lookingFor : null,
            u.isVerifiedStudent(),
            profile != null && profile.interests != null ? List.copyOf(profile.interests) : List.of(),
            photos,
            prompts,
            age,
            Math.round(distance * 10.0) / 10.0,
            isLiked,
            isSuperLiked,
            isMatched
        );
    }

    private double calculateDistance(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return 0.0;
        }
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }
}