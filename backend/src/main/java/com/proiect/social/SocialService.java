package com.proiect.social;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import com.proiect.dating.UserBlock;
import com.proiect.profile.Profile;
import com.proiect.profile.User;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
public class SocialService {

    private static final int MAX_SQUAD_TAGS = 8;

    @Inject
    ChatProvisioningService chatProvisioningService;

    public record SocialProfileDto(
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
        String roleLabel,
        Integer age,
        boolean isVerified,
        List<String> faculties,
        List<String> interests,
        double distanceKm,
        boolean isWaved,
        boolean isSaved,
        boolean isOnline
    ) {
    }

    public record SocialSquadDto(
        Long id,
        String name,
        String description,
        String category,
        String imageUrl,
        List<String> tags,
        Long creatorId,
        Long chatRoomId,
        long memberCount,
        boolean isJoined,
        String createdAt
    ) {
    }

    public record UpsertSquadRequest(
        String name,
        String description,
        String category,
        String imageUrl,
        List<String> tags
    ) {
        public UpsertSquadRequest(String name, String description, String category) {
            this(name, description, category, null, null);
        }
    }

    public record SocialMetadataDto(
        List<String> faculties,
        List<String> interests,
        List<String> categories
    ) {
    }

    public List<SocialProfileDto> explore(
        Long currentUserId,
        String q,
        Integer minAge,
        Integer maxAge,
        Double maxDistanceKm,
        Boolean verifiedOnly,
        Boolean onlineOnly,
        String faculty,
        String interest,
        String sortBy
    ) {
        User currentUser = User.findById(currentUserId);
        if (currentUser == null) {
            throw new NotFoundException("Current user not found.");
        }

        Set<Long> blockedIds = findBlockedRelatedIds(currentUserId);
        List<User> users = User.listAll();
        Set<Long> wavedIds = SocialWave.<SocialWave>find("userId", currentUserId).list()
            .stream().map(w -> w.targetUserId).collect(Collectors.toSet());
        Set<Long> savedIds = SocialBookmark.<SocialBookmark>find("userId", currentUserId).list()
            .stream().map(b -> b.targetUserId).collect(Collectors.toSet());

        List<SocialProfileDto> result = new ArrayList<>();

        for (User u : users) {
            if (u.id.equals(currentUserId) || blockedIds.contains(u.id)) {
                continue;
            }

            Profile profile = Profile.find("user = ?1 and profileType = ?2", u, LensType.SOCIAL).firstResult();
            if (profile != null && profile.isPaused) {
                continue;
            }

            if (Boolean.TRUE.equals(verifiedOnly) && !u.isVerifiedStudent()) {
                continue;
            }
            boolean isOnline = "ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus));
            if (Boolean.TRUE.equals(onlineOnly) && !isOnline) {
                continue;
            }

            int age = u.computeAge() != null ? u.computeAge() : 20;
            if (minAge != null && age < minAge) continue;
            if (maxAge != null && age > maxAge) continue;

            double distance = calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude);
            if (maxDistanceKm != null && distance > maxDistanceKm) {
                continue;
            }

            String bio = profile != null ? profile.bio : null;
            String vibe = profile != null ? profile.vibe : null;
            String roleLabel = resolveRoleLabel(profile, u);
            List<String> faculties = profile != null && profile.faculties != null ? List.copyOf(profile.faculties) : List.of();
            List<String> interests = profile != null && profile.interests != null ? List.copyOf(profile.interests) : List.of();

            if (faculty != null && !faculty.trim().isEmpty()) {
                String facQuery = faculty.trim().toLowerCase(Locale.ROOT);
                boolean matchesFaculty = faculties.stream().anyMatch(f -> f.toLowerCase(Locale.ROOT).contains(facQuery));
                if (!matchesFaculty) continue;
            }

            if (interest != null && !interest.trim().isEmpty()) {
                String intQuery = interest.trim().toLowerCase(Locale.ROOT);
                boolean matchesInterest = interests.stream().anyMatch(i -> i.toLowerCase(Locale.ROOT).contains(intQuery));
                if (!matchesInterest) continue;
            }

            if (q != null && !q.trim().isEmpty()) {
                String query = q.trim().toLowerCase(Locale.ROOT);
                boolean matchesQ = (u.username != null && u.username.toLowerCase(Locale.ROOT).contains(query))
                    || (u.firstName != null && u.firstName.toLowerCase(Locale.ROOT).contains(query))
                    || (u.lastName != null && u.lastName.toLowerCase(Locale.ROOT).contains(query))
                    || (bio != null && bio.toLowerCase(Locale.ROOT).contains(query))
                    || (vibe != null && vibe.toLowerCase(Locale.ROOT).contains(query))
                    || (roleLabel != null && roleLabel.toLowerCase(Locale.ROOT).contains(query))
                    || faculties.stream().anyMatch(f -> f.toLowerCase(Locale.ROOT).contains(query))
                    || interests.stream().anyMatch(i -> i.toLowerCase(Locale.ROOT).contains(query));
                if (!matchesQ) continue;
            }

            result.add(new SocialProfileDto(
                u.id,
                u.firstName,
                u.lastName,
                u.username,
                resolveEffectiveAvatar(u, profile),
                u.university,
                u.city,
                u.latitude,
                u.longitude,
                String.valueOf(u.presenceStatus),
                bio,
                vibe,
                roleLabel,
                age,
                u.isVerifiedStudent(),
                faculties,
                interests,
                Math.round(distance * 10.0) / 10.0,
                wavedIds.contains(u.id),
                savedIds.contains(u.id),
                isOnline
            ));
        }

        if ("nearest".equalsIgnoreCase(sortBy)) {
            result.sort(Comparator.comparingDouble(SocialProfileDto::distanceKm));
        } else if ("online".equalsIgnoreCase(sortBy)) {
            result.sort(
                Comparator.comparing(SocialProfileDto::isOnline).reversed()
                    .thenComparingDouble(SocialProfileDto::distanceKm)
            );
        } else {
            result.sort(Comparator.comparingDouble(SocialProfileDto::distanceKm));
        }

        return result;
    }

    public SocialMetadataDto getMetadata() {
        List<Profile> profiles = Profile.find("profileType", LensType.SOCIAL).list();
        List<String> faculties = profiles.stream()
            .filter(p -> p.faculties != null)
            .flatMap(p -> p.faculties.stream())
            .distinct()
            .collect(Collectors.toList());
        List<String> interests = profiles.stream()
            .filter(p -> p.interests != null)
            .flatMap(p -> p.interests.stream())
            .distinct()
            .collect(Collectors.toList());
        List<SocialSquad> squads = SocialSquad.listAll();
        List<String> categories = squads.stream()
            .map(s -> s.category)
            .filter(c -> c != null && !c.isEmpty())
            .distinct()
            .collect(Collectors.toList());
        if (categories.isEmpty()) {
            categories = List.of("Academic", "Tech", "Hobbies", "Sports");
        }
        return new SocialMetadataDto(faculties, interests, categories);
    }

    @Transactional
    public void waveUser(Long currentUserId, Long targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Cannot wave yourself.");
        }
        SocialWave existing = SocialWave.find("userId = ?1 and targetUserId = ?2", currentUserId, targetUserId).firstResult();
        if (existing == null) {
            SocialWave wave = new SocialWave();
            wave.userId = currentUserId;
            wave.targetUserId = targetUserId;
            wave.persist();
        }
    }

    @Transactional
    public void unwaveUser(Long currentUserId, Long targetUserId) {
        SocialWave.delete("userId = ?1 and targetUserId = ?2", currentUserId, targetUserId);
    }

    public List<SocialProfileDto> getWaves(Long currentUserId) {
        List<SocialWave> waves = SocialWave.find("userId", currentUserId).list();
        List<Long> targetIds = waves.stream().map(w -> w.targetUserId).collect(Collectors.toList());
        List<SocialProfileDto> dtos = new ArrayList<>();
        User currentUser = User.findById(currentUserId);
        for (Long tid : targetIds) {
            User u = User.findById(tid);
            if (u != null) {
                Profile p = Profile.find("user = ?1 and profileType = ?2", u, LensType.SOCIAL).firstResult();
                double dist = currentUser != null
                    ? calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude)
                    : 0.0;
                boolean isSaved = SocialBookmark.count("userId = ?1 and targetUserId = ?2", currentUserId, u.id) > 0;
                dtos.add(toProfileDto(u, p, dist, true, isSaved));
            }
        }
        return dtos;
    }

    @Transactional
    public void bookmarkUser(Long currentUserId, Long targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Cannot bookmark yourself.");
        }
        SocialBookmark existing = SocialBookmark.find("userId = ?1 and targetUserId = ?2", currentUserId, targetUserId).firstResult();
        if (existing == null) {
            SocialBookmark bm = new SocialBookmark();
            bm.userId = currentUserId;
            bm.targetUserId = targetUserId;
            bm.persist();
        }
    }

    @Transactional
    public void unbookmarkUser(Long currentUserId, Long targetUserId) {
        SocialBookmark.delete("userId = ?1 and targetUserId = ?2", currentUserId, targetUserId);
    }

    public List<SocialProfileDto> getBookmarks(Long currentUserId) {
        List<SocialBookmark> bookmarks = SocialBookmark.find("userId", currentUserId).list();
        List<Long> targetIds = bookmarks.stream().map(b -> b.targetUserId).collect(Collectors.toList());
        List<SocialProfileDto> dtos = new ArrayList<>();
        User currentUser = User.findById(currentUserId);
        for (Long tid : targetIds) {
            User u = User.findById(tid);
            if (u != null) {
                Profile p = Profile.find("user = ?1 and profileType = ?2", u, LensType.SOCIAL).firstResult();
                double dist = currentUser != null
                    ? calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude)
                    : 0.0;
                boolean isWaved = SocialWave.count("userId = ?1 and targetUserId = ?2", currentUserId, u.id) > 0;
                dtos.add(toProfileDto(u, p, dist, isWaved, true));
            }
        }
        return dtos;
    }

    public List<SocialSquadDto> getSquads(Long currentUserId, String q, String category, String membership) {
        List<SocialSquad> squads = SocialSquad.listAll();
        List<SocialSquadDto> result = new ArrayList<>();

        for (SocialSquad s : squads) {
            if (category != null && !category.trim().isEmpty() && !category.equalsIgnoreCase(s.category)) {
                continue;
            }
            List<String> squadTags = s.tags != null ? List.copyOf(s.tags) : List.of();
            if (q != null && !q.trim().isEmpty()) {
                String query = q.trim().toLowerCase(Locale.ROOT);
                boolean matches = (s.name != null && s.name.toLowerCase(Locale.ROOT).contains(query))
                    || (s.description != null && s.description.toLowerCase(Locale.ROOT).contains(query))
                    || (s.category != null && s.category.toLowerCase(Locale.ROOT).contains(query))
                    || squadTags.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(query));
                if (!matches) continue;
            }

            long memberCount = SocialSquadMember.count("squadId", s.id);
            boolean isJoined = SocialSquadMember.count("squadId = ?1 and userId = ?2", s.id, currentUserId) > 0;

            if ("joined".equalsIgnoreCase(membership) && !isJoined) continue;
            if ("discover".equalsIgnoreCase(membership) && isJoined) continue;

            result.add(toSquadDto(s, memberCount, isJoined));
        }
        return result;
    }

    @Transactional
    public SocialSquadDto createSquad(Long currentUserId, UpsertSquadRequest req) {
        if (req == null || req.name() == null || req.name().trim().isEmpty()) {
            throw new BadRequestException("Squad name is required.");
        }
        SocialSquad squad = new SocialSquad();
        squad.name = req.name().trim();
        squad.description = req.description() != null ? req.description().trim() : null;
        squad.category = req.category() != null ? req.category().trim() : null;
        squad.imageUrl = blankToNull(req.imageUrl());
        squad.tags = sanitizeTags(req.tags());
        squad.creatorId = currentUserId;

        List<Long> initialMembers = List.of(currentUserId);
        try {
            var chatIdOpt = chatProvisioningService.createGroupChat(
                LensType.SOCIAL, currentUserId, squad.name, squad.description, initialMembers
            );
            chatIdOpt.ifPresent(id -> squad.chatRoomId = id);
        } catch (Exception ignored) {
        }

        squad.persist();

        SocialSquadMember member = new SocialSquadMember();
        member.squadId = squad.id;
        member.userId = currentUserId;
        member.persist();

        return toSquadDto(squad, 1L, true);
    }

    @Transactional
    public SocialSquadDto updateSquad(Long currentUserId, Long squadId, UpsertSquadRequest req) {
        if (req == null) {
            throw new BadRequestException("Squad update payload is required.");
        }
        SocialSquad squad = SocialSquad.findById(squadId);
        if (squad == null) {
            throw new NotFoundException("Squad not found.");
        }
        if (!squad.creatorId.equals(currentUserId)) {
            throw new BadRequestException("Only the squad creator can update this squad.");
        }
        if (req.name() != null && !req.name().isBlank()) squad.name = req.name().trim();
        if (req.description() != null) squad.description = req.description().trim();
        if (req.category() != null) squad.category = req.category().trim();
        if (req.imageUrl() != null) squad.imageUrl = blankToNull(req.imageUrl());
        if (req.tags() != null) squad.tags = sanitizeTags(req.tags());

        long memberCount = SocialSquadMember.count("squadId", squadId);
        boolean isJoined = SocialSquadMember.count("squadId = ?1 and userId = ?2", squadId, currentUserId) > 0;

        return toSquadDto(squad, memberCount, isJoined);
    }

    @Transactional
    public void deleteSquad(Long currentUserId, Long squadId) {
        SocialSquad squad = SocialSquad.findById(squadId);
        if (squad == null) {
            throw new NotFoundException("Squad not found.");
        }
        if (!squad.creatorId.equals(currentUserId)) {
            throw new BadRequestException("Only the squad creator can delete this squad.");
        }
        SocialSquadMember.delete("squadId", squadId);
        squad.delete();
    }

    @Transactional
    public void joinSquad(Long currentUserId, Long squadId) {
        SocialSquad squad = SocialSquad.findById(squadId);
        if (squad == null) {
            throw new NotFoundException("Squad not found.");
        }
        SocialSquadMember existing = SocialSquadMember.find("squadId = ?1 and userId = ?2", squadId, currentUserId).firstResult();
        if (existing == null) {
            SocialSquadMember member = new SocialSquadMember();
            member.squadId = squadId;
            member.userId = currentUserId;
            member.persist();

            if (squad.chatRoomId != null) {
                try {
                    chatProvisioningService.addParticipant(squad.chatRoomId, currentUserId);
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Transactional
    public void leaveSquad(Long currentUserId, Long squadId) {
        SocialSquad squad = SocialSquad.findById(squadId);
        if (squad == null) {
            throw new NotFoundException("Squad not found.");
        }
        SocialSquadMember.delete("squadId = ?1 and userId = ?2", squadId, currentUserId);
        if (squad.chatRoomId != null) {
            try {
                chatProvisioningService.removeParticipant(squad.chatRoomId, currentUserId);
            } catch (Exception ignored) {
            }
        }
    }

    private SocialProfileDto toProfileDto(User u, Profile p, double distance, boolean isWaved, boolean isSaved) {
        return new SocialProfileDto(
            u.id,
            u.firstName,
            u.lastName,
            u.username,
            resolveEffectiveAvatar(u, p),
            u.university,
            u.city,
            u.latitude,
            u.longitude,
            String.valueOf(u.presenceStatus),
            p != null ? p.bio : null,
            p != null ? p.vibe : null,
            resolveRoleLabel(p, u),
            u.computeAge() != null ? u.computeAge() : 20,
            u.isVerifiedStudent(),
            p != null && p.faculties != null ? List.copyOf(p.faculties) : List.of(),
            p != null && p.interests != null ? List.copyOf(p.interests) : List.of(),
            Math.round(distance * 10.0) / 10.0,
            isWaved,
            isSaved,
            "ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus))
        );
    }

    private SocialSquadDto toSquadDto(SocialSquad squad, long memberCount, boolean isJoined) {
        return new SocialSquadDto(
            squad.id,
            squad.name,
            squad.description,
            squad.category,
            squad.imageUrl,
            squad.tags != null ? List.copyOf(squad.tags) : List.of(),
            squad.creatorId,
            squad.chatRoomId,
            memberCount,
            isJoined,
            squad.createdAt != null ? squad.createdAt.toString() : null
        );
    }

    private Set<Long> findBlockedRelatedIds(Long userId) {
        List<UserBlock> blocks = UserBlock.list("userId = ?1 or blockedUserId = ?1", userId);
        Set<Long> ids = new HashSet<>();
        for (UserBlock block : blocks) {
            if (!block.userId.equals(userId)) ids.add(block.userId);
            if (!block.blockedUserId.equals(userId)) ids.add(block.blockedUserId);
        }
        return ids;
    }

    private static String resolveEffectiveAvatar(User user, Profile profile) {
        if (profile != null && profile.avatarOverrideUrl != null && !profile.avatarOverrideUrl.isBlank()) {
            return profile.avatarOverrideUrl;
        }
        return user.avatarUrl;
    }

    private static String resolveRoleLabel(Profile profile, User user) {
        if (profile != null) {
            if (profile.role != null && !profile.role.isBlank()) return profile.role;
            if (profile.occupation != null && !profile.occupation.isBlank()) return profile.occupation;
        }
        return user.university;
    }

    private static List<String> sanitizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> seenLower = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String raw : rawTags) {
            if (raw == null) continue;
            String cleaned = raw.trim().replaceAll("\\s+", " ");
            if (cleaned.isEmpty()) continue;
            if (cleaned.length() > 28) cleaned = cleaned.substring(0, 28);
            String key = cleaned.toLowerCase(Locale.ROOT);
            if (seenLower.add(key)) {
                result.add(cleaned);
                if (result.size() >= MAX_SQUAD_TAGS) break;
            }
        }
        return result;
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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