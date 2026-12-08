package com.proiect.social;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import com.proiect.profile.Profile;
import com.proiect.profile.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@ApplicationScoped
public class SocialService {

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
        List<String> faculties,
        List<String> interests,
        double distanceKm,
        boolean isWaved,
        boolean isSaved,
        boolean isOnline
    ) {}

    public record SocialSquadDto(
        Long id,
        String name,
        String description,
        String category,
        Long creatorId,
        Long chatRoomId,
        long memberCount,
        boolean isJoined,
        String createdAt
    ) {}

    public record UpsertSquadRequest(
        String name,
        String description,
        String category
    ) {}

    public record SocialMetadataDto(
        List<String> faculties,
        List<String> interests,
        List<String> categories
    ) {}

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

        List<User> users = User.listAll();
        List<SocialWave> waves = SocialWave.find("userId", currentUserId).list();
        List<Long> wavedIds = waves.stream().map(w -> w.targetUserId).collect(Collectors.toList());

        List<SocialBookmark> bookmarks = SocialBookmark.find("userId", currentUserId).list();
        List<Long> savedIds = bookmarks.stream().map(b -> b.targetUserId).collect(Collectors.toList());

        List<SocialProfileDto> result = new ArrayList<>();

        for (User u : users) {
            if (u.id.equals(currentUserId)) {
                continue;
            }

            Profile profile = Profile.find("user = ?1 and profileType = ?2", u, LensType.SOCIAL).firstResult();

            // Filters
            if (verifiedOnly != null && verifiedOnly && !u.isVerifiedStudent()) {
                continue;
            }
            if (onlineOnly != null && onlineOnly && !"ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus))) {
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
            List<String> faculties = profile != null ? profile.faculties : new ArrayList<>();
            List<String> interests = profile != null ? profile.interests : new ArrayList<>();

            if (faculty != null && !faculty.trim().isEmpty()) {
                boolean matchesFaculty = faculties.stream().anyMatch(f -> f.toLowerCase().contains(faculty.toLowerCase()));
                if (!matchesFaculty) continue;
            }

            if (interest != null && !interest.trim().isEmpty()) {
                boolean matchesInterest = interests.stream().anyMatch(i -> i.toLowerCase().contains(interest.toLowerCase()));
                if (!matchesInterest) continue;
            }

            if (q != null && !q.trim().isEmpty()) {
                String query = q.toLowerCase();
                boolean matchesQ = (u.username != null && u.username.toLowerCase().contains(query)) ||
                                   (u.firstName != null && u.firstName.toLowerCase().contains(query)) ||
                                   (u.lastName != null && u.lastName.toLowerCase().contains(query)) ||
                                   (bio != null && bio.toLowerCase().contains(query));
                if (!matchesQ) continue;
            }

            boolean isWaved = wavedIds.contains(u.id);
            boolean isSaved = savedIds.contains(u.id);
            boolean isOnline = "ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus));

            result.add(new SocialProfileDto(
                u.id,
                u.firstName,
                u.lastName,
                u.username,
                u.avatarUrl,
                u.university,
                u.city,
                u.latitude,
                u.longitude,
                String.valueOf(u.presenceStatus),
                bio,
                vibe,
                faculties,
                interests,
                Math.round(distance * 10.0) / 10.0,
                isWaved,
                isSaved,
                isOnline
            ));
        }

        if ("nearest".equalsIgnoreCase(sortBy)) {
            result.sort(Comparator.comparingDouble(p -> p.distanceKm));
        } else if ("online".equalsIgnoreCase(sortBy)) {
            result.sort((a, b) -> Boolean.compare(b.isOnline, a.isOnline));
        } else {
            // recommended default sorting
            result.sort((a, b) -> Double.compare(a.distanceKm, b.distanceKm));
        }

        return result;
    }

    public SocialMetadataDto getMetadata() {
        List<Profile> profiles = Profile.find("profileType", LensType.SOCIAL).list();
        List<String> faculties = profiles.stream().flatMap(p -> p.faculties.stream()).distinct().collect(Collectors.toList());
        List<String> interests = profiles.stream().flatMap(p -> p.interests.stream()).distinct().collect(Collectors.toList());
        List<SocialSquad> squads = SocialSquad.listAll();
        List<String> categories = squads.stream().map(s -> s.category).filter(c -> c != null && !c.isEmpty()).distinct().collect(Collectors.toList());
        if (categories.isEmpty()) {
            categories = List.of("Tech", "Study", "Sports", "Gaming", "Music", "Social");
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
                double dist = currentUser != null ? calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude) : 0.0;
                dtos.add(new SocialProfileDto(
                    u.id, u.firstName, u.lastName, u.username, u.avatarUrl, u.university, u.city,
                    u.latitude, u.longitude, String.valueOf(u.presenceStatus),
                    p != null ? p.bio : null, p != null ? p.vibe : null,
                    p != null ? p.faculties : new ArrayList<>(), p != null ? p.interests : new ArrayList<>(),
                    Math.round(dist * 10.0) / 10.0, true,
                    SocialBookmark.find("userId = ?1 and targetUserId = ?2", currentUserId, u.id).count() > 0,
                    "ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus))
                ));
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
                double dist = currentUser != null ? calculateDistance(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude) : 0.0;
                dtos.add(new SocialProfileDto(
                    u.id, u.firstName, u.lastName, u.username, u.avatarUrl, u.university, u.city,
                    u.latitude, u.longitude, String.valueOf(u.presenceStatus),
                    p != null ? p.bio : null, p != null ? p.vibe : null,
                    p != null ? p.faculties : new ArrayList<>(), p != null ? p.interests : new ArrayList<>(),
                    Math.round(dist * 10.0) / 10.0,
                    SocialWave.find("userId = ?1 and targetUserId = ?2", currentUserId, u.id).count() > 0,
                    true,
                    "ONLINE".equalsIgnoreCase(String.valueOf(u.presenceStatus))
                ));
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
            if (q != null && !q.trim().isEmpty()) {
                String query = q.toLowerCase();
                boolean matches = (s.name != null && s.name.toLowerCase().contains(query)) ||
                                  (s.description != null && s.description.toLowerCase().contains(query)) ||
                                  (s.category != null && s.category.toLowerCase().contains(query));
                if (!matches) continue;
            }

            long memberCount = SocialSquadMember.find("squadId", s.id).count();
            boolean isJoined = SocialSquadMember.find("squadId = ?1 and userId = ?2", s.id, currentUserId).count() > 0;

            if ("joined".equalsIgnoreCase(membership) && !isJoined) continue;
            if ("discover".equalsIgnoreCase(membership) && isJoined) continue;

            result.add(new SocialSquadDto(
                s.id,
                s.name,
                s.description,
                s.category,
                s.creatorId,
                s.chatRoomId,
                memberCount,
                isJoined,
                s.createdAt != null ? s.createdAt.toString() : null
            ));
        }
        return result;
    }

    @Transactional
    public SocialSquadDto createSquad(Long currentUserId, UpsertSquadRequest req) {
        if (req.name() == null || req.name().trim().isEmpty()) {
            throw new BadRequestException("Squad name is required.");
        }
        SocialSquad squad = new SocialSquad();
        squad.name = req.name();
        squad.description = req.description();
        squad.category = req.category();
        squad.creatorId = currentUserId;

        // Provision group chat via ChatProvisioningService
        List<Long> initialMembers = List.of(currentUserId);
        try {
            var chatIdOpt = chatProvisioningService.createGroupChat(LensType.SOCIAL, currentUserId, req.name(), req.description(), initialMembers);
            chatIdOpt.ifPresent(id -> squad.chatRoomId = id);
        } catch (Exception ignored) {}

        squad.persist();

        // Add creator as member
        SocialSquadMember member = new SocialSquadMember();
        member.squadId = squad.id;
        member.userId = currentUserId;
        member.persist();

        return new SocialSquadDto(
            squad.id, squad.name, squad.description, squad.category, squad.creatorId, squad.chatRoomId,
            1L, true, squad.createdAt.toString()
        );
    }

    @Transactional
    public SocialSquadDto updateSquad(Long currentUserId, Long squadId, UpsertSquadRequest req) {
        SocialSquad squad = SocialSquad.findById(squadId);
        if (squad == null) {
            throw new NotFoundException("Squad not found.");
        }
        if (!squad.creatorId.equals(currentUserId)) {
            throw new BadRequestException("Only the squad creator can update this squad.");
        }
        if (req.name() != null) squad.name = req.name();
        if (req.description() != null) squad.description = req.description();
        if (req.category() != null) squad.category = req.category();

        long memberCount = SocialSquadMember.find("squadId", squadId).count();
        boolean isJoined = SocialSquadMember.find("squadId = ?1 and userId = ?2", squadId, currentUserId).count() > 0;

        return new SocialSquadDto(
            squad.id, squad.name, squad.description, squad.category, squad.creatorId, squad.chatRoomId,
            memberCount, isJoined, squad.createdAt.toString()
        );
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
                } catch (Exception ignored) {}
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
            } catch (Exception ignored) {}
        }
    }

    private double calculateDistance(Double lat1, Double lon1, Double lat2, Double lon2) {
        if (lat1 == null || lon1 == null || lat2 == null || lon2 == null) {
            return 0.0;
        }
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                   Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                   Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }
}
