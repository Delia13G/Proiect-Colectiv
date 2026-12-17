package com.proiect.pro;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import com.proiect.common.NotificationPublisher;
import com.proiect.common.PageResponse;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfilePhoto;
import com.proiect.profile.User;

import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

@ApplicationScoped
public class ProService {

    private static final double EARTH_RADIUS_KM = 6371.0;

    @Inject
    NotificationPublisher notificationPublisher;

    @Inject
    ChatProvisioningService chatProvisioningService;

    // =========================================================
    // 1. TALENT DISCOVERY
    // =========================================================

    public PageResponse<TalentDto> discoverTalents(
        Long currentUserId,
        String q,
        String domain,
        List<String> rawSkills,
        Integer maxAge,
        Integer maxDistance,
        Boolean availableForInternship,
        Boolean onlyVerifiedStudents,
        int page,
        int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        User currentUser = User.findById(currentUserId);
        if (currentUser == null) {
            throw new NotFoundException("Authenticated user not found.");
        }

        StringBuilder jpql = new StringBuilder(
            "SELECT p FROM Profile p JOIN FETCH p.user u " +
            "WHERE p.profileType = :proType AND u.id <> :currentUserId AND p.isPaused = false"
        );
        Map<String, Object> params = new HashMap<>();
        params.put("proType", LensType.PRO);
        params.put("currentUserId", currentUserId);

        if (domain != null && !domain.isBlank()) {
            jpql.append(" AND LOWER(p.domain) = :domain");
            params.put("domain", domain.trim().toLowerCase(Locale.ROOT));
        }
        if (Boolean.TRUE.equals(availableForInternship)) {
            jpql.append(" AND p.availableForInternship = true");
        }
        if (Boolean.TRUE.equals(onlyVerifiedStudents)) {
            jpql.append(" AND u.studentEmail IS NOT NULL AND TRIM(u.studentEmail) <> ''");
        }
        jpql.append(" ORDER BY p.updatedAt DESC, p.id ASC");

        TypedQuery<Profile> query = Profile.getEntityManager().createQuery(jpql.toString(), Profile.class);
        params.forEach(query::setParameter);
        List<Profile> candidates = query.getResultList();

        String normalizedQ = (q != null && !q.isBlank()) ? q.trim().toLowerCase(Locale.ROOT) : null;
        Set<String> normalizedSkills = parseNormalizedSkills(rawSkills);
        boolean currentHasCoords = currentUser.latitude != null && currentUser.longitude != null;

        record MatchedCandidate(Profile profile, Double distanceKm) {
        }

        List<MatchedCandidate> matched = new ArrayList<>();
        for (Profile p : candidates) {
            User u = p.user;

            if (normalizedQ != null && !matchesTalentSearch(p, u, normalizedQ)) {
                continue;
            }

            if (!normalizedSkills.isEmpty() && !matchesAnySkill(p.skills, normalizedSkills)) {
                continue;
            }

            if (maxAge != null) {
                Integer candidateAge = u.computeAge();
                if (candidateAge != null) {
                    if (candidateAge > maxAge) {
                        continue;
                    }
                } else if (maxAge < 30) {
                    continue;
                }
            }

            Double distKm = null;
            if (currentHasCoords && u.latitude != null && u.longitude != null) {
                distKm = Math.round(haversineKm(currentUser.latitude, currentUser.longitude, u.latitude, u.longitude) * 10.0) / 10.0;
            }
            if (maxDistance != null) {
                if (distKm != null) {
                    if (distKm > maxDistance) {
                        continue;
                    }
                } else if (currentHasCoords && maxDistance < 50) {
                    continue;
                }
            }

            matched.add(new MatchedCandidate(p, distKm));
        }

        long totalItems = matched.size();
        int fromIdx = Math.min(safePage * safeSize, matched.size());
        int toIdx = Math.min(fromIdx + safeSize, matched.size());
        List<MatchedCandidate> pageSlice = matched.subList(fromIdx, toIdx);

        if (pageSlice.isEmpty()) {
            return PageResponse.of(List.of(), safePage, safeSize, totalItems);
        }

        // Batch-resolve ProConnection flags across the entire page (1 SQL query)
        Set<Long> candidateUserIds = pageSlice.stream()
            .map(mc -> mc.profile().user.id)
            .collect(Collectors.toSet());

        Map<Long, ProConnection> connectionByOtherUser = new HashMap<>();
        List<ProConnection> existingConnections = ProConnection.getEntityManager()
            .createQuery(
                "SELECT c FROM ProConnection c " +
                "WHERE (c.requester.id = :me AND c.targetUser.id IN :others) " +
                "OR (c.targetUser.id = :me AND c.requester.id IN :others)",
                ProConnection.class
            )
            .setParameter("me", currentUserId)
            .setParameter("others", candidateUserIds)
            .getResultList();

        for (ProConnection conn : existingConnections) {
            Long otherId = conn.requester.id.equals(currentUserId) ? conn.targetUser.id : conn.requester.id;
            ProConnection prev = connectionByOtherUser.get(otherId);
            if (prev == null || priorityOf(conn.status) > priorityOf(prev.status)) {
                connectionByOtherUser.put(otherId, conn);
            }
        }

        // Batch-resolve primary profile photos as fallback avatars (1 SQL query)
        Set<Long> profileIdsNeedingAvatar = pageSlice.stream()
            .filter(mc -> mc.profile().user.avatarUrl == null || mc.profile().user.avatarUrl.isBlank())
            .map(mc -> mc.profile().id)
            .collect(Collectors.toSet());

        Map<Long, String> fallbackPhotoByProfileId = batchResolveProfilePhotos(profileIdsNeedingAvatar);

        List<TalentDto> items = new ArrayList<>(pageSlice.size());
        for (MatchedCandidate mc : pageSlice) {
            Profile p = mc.profile();
            User u = p.user;
            ProConnection conn = connectionByOtherUser.get(u.id);

            boolean connected = false;
            String connectionStatus = "NONE";
            if (conn != null) {
                if (conn.status == ProConnectionStatus.ACCEPTED) {
                    connected = true;
                    connectionStatus = "ACCEPTED";
                } else if (conn.status == ProConnectionStatus.PENDING) {
                    if (conn.requester.id.equals(currentUserId)) {
                        connected = true;
                        connectionStatus = "PENDING_OUTGOING";
                    } else {
                        connected = false;
                        connectionStatus = "PENDING_INCOMING";
                    }
                } else if (conn.status == ProConnectionStatus.DECLINED) {
                    connected = false;
                    connectionStatus = "DECLINED";
                }
            }

            String avatar = firstNonBlank(
                p.avatarOverrideUrl,
                u.avatarUrl,
                fallbackPhotoByProfileId.get(p.id)
            );

            String role = firstNonBlank(p.role, p.occupation, "Student");

            items.add(new TalentDto(
                p.id,
                u.id,
                u.displayName(),
                u.computeAge(),
                role,
                u.isVerifiedStudent(),
                avatar,
                p.skills != null ? List.copyOf(p.skills) : List.of(),
                p.bio,
                p.domain,
                u.university,
                u.city,
                p.availableForInternship,
                mc.distanceKm(),
                connected,
                connectionStatus
            ));
        }

        return PageResponse.of(items, safePage, safeSize, totalItems);
    }

    // =========================================================
    // 2. PRO CONNECTIONS & PITCHES
    // =========================================================

    @Transactional
    public ProConnectionDto sendConnection(Long currentUserId, ConnectRequest request) {
        if (request == null || request.targetProfileId() == null) {
            throw new BadRequestException("targetProfileId is required.");
        }
        if (request.pitchMessage() == null || request.pitchMessage().isBlank()) {
            throw new BadRequestException("pitchMessage is required.");
        }
        String trimmedPitch = request.pitchMessage().trim();
        if (trimmedPitch.length() > 1000) {
            throw new BadRequestException("pitchMessage must not exceed 1000 characters.");
        }

        User requester = User.findById(currentUserId);
        if (requester == null) {
            throw new NotFoundException("User not found.");
        }

        Profile lookupProfile = Profile.findById(request.targetProfileId());
        if (lookupProfile == null) {
            throw new NotFoundException("Target profile not found.");
        }
        User targetUser = lookupProfile.user;
        if (targetUser.id.equals(currentUserId)) {
            throw new BadRequestException("You cannot send a connection request to yourself.");
        }

        Profile targetProProfile = lookupProfile.profileType == LensType.PRO
            ? lookupProfile
            : Profile.<Profile>find("user.id = ?1 and profileType = ?2", targetUser.id, LensType.PRO)
                .firstResultOptional()
                .orElse(lookupProfile);

        List<ProConnection> existingPair = ProConnection.list(
            "(requester.id = ?1 and targetUser.id = ?2) or (requester.id = ?2 and targetUser.id = ?1)",
            currentUserId,
            targetUser.id
        );
        for (ProConnection existing : existingPair) {
            if (existing.status == ProConnectionStatus.PENDING || existing.status == ProConnectionStatus.ACCEPTED) {
                throw conflict("A pending or accepted PRO connection already exists with this user.");
            }
            if (existing.requester.id.equals(currentUserId)) {
                throw conflict("A connection request has already been sent to this user.");
            }
        }

        ProConnection connection = new ProConnection();
        connection.requester = requester;
        connection.targetUser = targetUser;
        connection.targetProfile = targetProProfile;
        connection.pitchMessage = trimmedPitch;
        connection.status = ProConnectionStatus.PENDING;
        connection.persist();

        notificationPublisher.publish(
            targetUser.id,
            LensType.PRO,
            "PRO_CONNECTION_REQUEST",
            "New collaboration pitch from " + requester.displayName(),
            trimmedPitch,
            String.valueOf(connection.id)
        );

        String requesterRole = resolveUserProRole(requester.id);
        String targetRole = firstNonBlank(targetProProfile.role, targetProProfile.occupation, "Student");
        return toConnectionDto(connection, requesterRole, targetRole);
    }

    public List<ProConnectionDto> listConnections(Long currentUserId, String rawType) {
        String type = (rawType == null || rawType.isBlank()) ? "incoming" : rawType.trim().toLowerCase(Locale.ROOT);

        String jpql = switch (type) {
            case "incoming" ->
                "SELECT c FROM ProConnection c JOIN FETCH c.requester JOIN FETCH c.targetUser JOIN FETCH c.targetProfile " +
                "WHERE c.targetUser.id = :me AND c.status = :status ORDER BY c.createdAt DESC, c.id DESC";
            case "outgoing" ->
                "SELECT c FROM ProConnection c JOIN FETCH c.requester JOIN FETCH c.targetUser JOIN FETCH c.targetProfile " +
                "WHERE c.requester.id = :me AND c.status = :status ORDER BY c.createdAt DESC, c.id DESC";
            case "accepted" ->
                "SELECT c FROM ProConnection c JOIN FETCH c.requester JOIN FETCH c.targetUser JOIN FETCH c.targetProfile " +
                "WHERE (c.requester.id = :me OR c.targetUser.id = :me) AND c.status = :status ORDER BY c.respondedAt DESC, c.id DESC";
            default -> throw new BadRequestException("Invalid connection type '" + rawType + "'. Allowed: incoming, outgoing, accepted.");
        };

        ProConnectionStatus targetStatus = type.equals("accepted")
            ? ProConnectionStatus.ACCEPTED
            : ProConnectionStatus.PENDING;

        List<ProConnection> rows = ProConnection.getEntityManager()
            .createQuery(jpql, ProConnection.class)
            .setParameter("me", currentUserId)
            .setParameter("status", targetStatus)
            .getResultList();

        if (rows.isEmpty()) {
            return List.of();
        }

        Set<Long> userIds = new HashSet<>();
        for (ProConnection c : rows) {
            userIds.add(c.requester.id);
            userIds.add(c.targetUser.id);
        }
        Map<Long, String> proRoleByUserId = batchResolveProRoles(userIds);

        return rows.stream()
            .map(c -> toConnectionDto(
                c,
                proRoleByUserId.getOrDefault(c.requester.id, "Student"),
                proRoleByUserId.getOrDefault(c.targetUser.id, firstNonBlank(c.targetProfile.role, c.targetProfile.occupation, "Student"))
            ))
            .toList();
    }

    @Transactional
    public ProConnectionDto acceptConnection(Long currentUserId, Long connectionId) {
        ProConnection connection = ProConnection.findById(connectionId);
        if (connection == null) {
            throw new NotFoundException("Connection request not found.");
        }
        if (!connection.targetUser.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the recipient can accept this connection request.");
        }
        if (connection.status != ProConnectionStatus.PENDING) {
            throw new BadRequestException("Only pending connection requests can be accepted.");
        }

        connection.status = ProConnectionStatus.ACCEPTED;
        connection.respondedAt = Instant.now();

        Optional<Long> provisionedChatId = chatProvisioningService.ensureDirectChat(
            LensType.PRO,
            connection.requester.id,
            connection.targetUser.id,
            connection.pitchMessage
        );
        provisionedChatId.ifPresent(chatId -> connection.conversationId = chatId);

        notificationPublisher.publish(
            connection.requester.id,
            LensType.PRO,
            "PRO_CONNECTION_ACCEPTED",
            connection.targetUser.displayName() + " accepted your collaboration pitch",
            "Your PRO connection is now active.",
            String.valueOf(connection.id)
        );

        return toConnectionDto(
            connection,
            resolveUserProRole(connection.requester.id),
            firstNonBlank(connection.targetProfile.role, connection.targetProfile.occupation, "Student")
        );
    }

    @Transactional
    public ProConnectionDto declineConnection(Long currentUserId, Long connectionId) {
        ProConnection connection = ProConnection.findById(connectionId);
        if (connection == null) {
            throw new NotFoundException("Connection request not found.");
        }
        if (!connection.targetUser.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the recipient can decline this connection request.");
        }
        if (connection.status != ProConnectionStatus.PENDING) {
            throw new BadRequestException("Only pending connection requests can be declined.");
        }

        connection.status = ProConnectionStatus.DECLINED;
        connection.respondedAt = Instant.now();

        return toConnectionDto(
            connection,
            resolveUserProRole(connection.requester.id),
            firstNonBlank(connection.targetProfile.role, connection.targetProfile.occupation, "Student")
        );
    }

    // =========================================================
    // 3. PROJECTS WORKSPACE & MEMBERS
    // =========================================================

    public List<ProProjectDto> listProjects(Long currentUserId) {
        List<ProProject> projects = ProProject.getEntityManager()
            .createQuery(
                "SELECT DISTINCT p FROM ProProject p JOIN FETCH p.owner " +
                "WHERE p.owner.id = :uid " +
                "OR EXISTS (SELECT 1 FROM ProProjectMember m WHERE m.project = p AND m.user.id = :uid) " +
                "ORDER BY p.updatedAt DESC, p.id DESC",
                ProProject.class
            )
            .setParameter("uid", currentUserId)
            .getResultList();

        if (projects.isEmpty()) {
            return List.of();
        }

        Set<Long> projectIds = projects.stream().map(p -> p.id).collect(Collectors.toSet());
        List<ProProjectMember> allMembers = ProProjectMember.getEntityManager()
            .createQuery(
                "SELECT m FROM ProProjectMember m JOIN FETCH m.user WHERE m.project.id IN :pids ORDER BY m.joinedAt ASC, m.id ASC",
                ProProjectMember.class
            )
            .setParameter("pids", projectIds)
            .getResultList();

        Map<Long, List<ProProjectMember>> membersByProject = new HashMap<>();
        for (ProProjectMember member : allMembers) {
            membersByProject.computeIfAbsent(member.project.id, k -> new ArrayList<>()).add(member);
        }

        return projects.stream()
            .map(p -> ProProjectDto.from(p, membersByProject.getOrDefault(p.id, List.of())))
            .toList();
    }

    @Transactional
    public ProProjectDto createProject(Long currentUserId, CreateProjectRequest request) {
        if (request == null) {
            throw new BadRequestException("Project payload is required.");
        }
        if (request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Project title is required.");
        }
        if (request.category() == null || request.category().isBlank()) {
            throw new BadRequestException("Project category is required.");
        }

        User owner = User.findById(currentUserId);
        if (owner == null) {
            throw new NotFoundException("User not found.");
        }

        ProProject project = new ProProject();
        project.owner = owner;
        project.title = request.title().trim();
        project.category = request.category().trim();
        project.description = blankToNull(request.description());
        project.icon = request.icon() != null && !request.icon().isBlank() ? request.icon().trim() : "🚀";
        project.progress = 0;
        project.dueDate = request.dueDate();
        project.dueSoonOverride = Boolean.TRUE.equals(request.dueSoon());
        project.persist();

        ProProjectMember ownerMember = new ProProjectMember();
        ownerMember.project = project;
        ownerMember.user = owner;
        ownerMember.role = "OWNER";
        ownerMember.persist();

        Optional<Long> groupChatId = chatProvisioningService.createGroupChat(
            LensType.PRO,
            currentUserId,
            project.title,
            project.description,
            List.of(currentUserId)
        );
        groupChatId.ifPresent(chatId -> project.conversationId = chatId);

        return ProProjectDto.from(project, List.of(ownerMember));
    }

    @Transactional
    public ProProjectDto updateProject(Long currentUserId, Long projectId, UpdateProjectRequest request) {
        if (request == null) {
            throw new BadRequestException("Project update payload is required.");
        }
        ProProject project = requireProjectWithOwner(projectId);
        if (!project.owner.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the project owner can update this project.");
        }

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("Project title cannot be blank.");
            }
            project.title = request.title().trim();
        }
        if (request.category() != null) {
            if (request.category().isBlank()) {
                throw new BadRequestException("Project category cannot be blank.");
            }
            project.category = request.category().trim();
        }
        if (request.description() != null) {
            project.description = blankToNull(request.description());
        }
        if (request.icon() != null && !request.icon().isBlank()) {
            project.icon = request.icon().trim();
        }
        if (request.progress() != null) {
            if (request.progress() < 0 || request.progress() > 100) {
                throw new BadRequestException("Project progress must be between 0 and 100.");
            }
            project.progress = request.progress();
        }
        if (request.dueDate() != null) {
            project.dueDate = request.dueDate();
        }
        if (request.dueSoon() != null) {
            project.dueSoonOverride = request.dueSoon();
        }
        if (project.progress == 100) {
            project.dueSoonOverride = false;
        }

        return ProProjectDto.from(project, loadProjectMembers(project.id));
    }

    @Transactional
    public void deleteProject(Long currentUserId, Long projectId) {
        ProProject project = requireProjectWithOwner(projectId);
        if (!project.owner.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the project owner can delete this project.");
        }
        ProProjectMember.delete("project.id", project.id);
        project.delete();
    }

    @Transactional
    public ProProjectDto addProjectMember(Long currentUserId, Long projectId, AddProjectMemberRequest request) {
        if (request == null || request.userId() == null) {
            throw new BadRequestException("userId is required to add a project member.");
        }
        ProProject project = requireProjectWithOwner(projectId);
        if (!project.owner.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the project owner can add members.");
        }

        User memberUser = User.findById(request.userId());
        if (memberUser == null) {
            throw new NotFoundException("User to add not found.");
        }

        if (ProProjectMember.count("project.id = ?1 and user.id = ?2", project.id, memberUser.id) > 0) {
            throw conflict("User is already a member of this project.");
        }

        ProProjectMember member = new ProProjectMember();
        member.project = project;
        member.user = memberUser;
        member.role = (request.role() != null && !request.role().isBlank()) ? request.role().trim() : "MEMBER";
        member.persist();

        if (project.conversationId != null) {
            chatProvisioningService.addParticipant(project.conversationId, memberUser.id);
        }

        notificationPublisher.publish(
            memberUser.id,
            LensType.PRO,
            "PRO_PROJECT_ADDED",
            "Added to project: " + project.title,
            project.owner.displayName() + " added you to \"" + project.title + "\" as " + member.role + ".",
            String.valueOf(project.id)
        );

        return ProProjectDto.from(project, loadProjectMembers(project.id));
    }

    @Transactional
    public void removeProjectMember(Long currentUserId, Long projectId, Long memberUserId) {
        ProProject project = requireProjectWithOwner(projectId);
        boolean isOwner = project.owner.id.equals(currentUserId);
        boolean isSelf = currentUserId.equals(memberUserId);

        if (!isOwner && !isSelf) {
            throw new ForbiddenException("You do not have permission to remove this project member.");
        }
        if (project.owner.id.equals(memberUserId)) {
            throw new BadRequestException("The project owner cannot be removed from the project.");
        }

        long deleted = ProProjectMember.delete("project.id = ?1 and user.id = ?2", project.id, memberUserId);
        if (deleted == 0) {
            throw new NotFoundException("Project member not found.");
        }

        if (project.conversationId != null) {
            chatProvisioningService.removeParticipant(project.conversationId, memberUserId);
        }
    }

    // =========================================================
    // 4. OPPORTUNITIES & JOBS BOARD
    // =========================================================

    public PageResponse<OpportunityDto> listOpportunities(
        Long currentUserId,
        String q,
        String category,
        String domain,
        int page,
        int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        StringBuilder jpql = new StringBuilder(
            "SELECT o FROM ProOpportunity o JOIN FETCH o.author WHERE o.isActive = true"
        );
        Map<String, Object> params = new HashMap<>();

        if (category != null && !category.isBlank()) {
            jpql.append(" AND LOWER(o.category) = :category");
            params.put("category", category.trim().toLowerCase(Locale.ROOT));
        }
        if (domain != null && !domain.isBlank()) {
            jpql.append(" AND LOWER(o.domain) = :domain");
            params.put("domain", domain.trim().toLowerCase(Locale.ROOT));
        }
        jpql.append(" ORDER BY o.createdAt DESC, o.id DESC");

        TypedQuery<ProOpportunity> query = ProOpportunity.getEntityManager().createQuery(jpql.toString(), ProOpportunity.class);
        params.forEach(query::setParameter);
        List<ProOpportunity> allActive = query.getResultList();

        String normalizedQ = (q != null && !q.isBlank()) ? q.trim().toLowerCase(Locale.ROOT) : null;
        List<ProOpportunity> filtered = normalizedQ == null
            ? allActive
            : allActive.stream().filter(o -> matchesOpportunitySearch(o, normalizedQ)).toList();

        long totalItems = filtered.size();
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        List<ProOpportunity> pageSlice = filtered.subList(fromIdx, toIdx);

        if (pageSlice.isEmpty()) {
            return PageResponse.of(List.of(), safePage, safeSize, totalItems);
        }

        Set<Long> oppIds = pageSlice.stream().map(o -> o.id).collect(Collectors.toSet());
        Set<Long> appliedIds = ProOpportunityApplication
            .<ProOpportunityApplication>list("applicant.id = ?1 and opportunity.id in ?2", currentUserId, oppIds)
            .stream()
            .map(a -> a.opportunity.id)
            .collect(Collectors.toSet());

        List<OpportunityDto> items = pageSlice.stream()
            .map(o -> OpportunityDto.from(o, null, appliedIds.contains(o.id)))
            .toList();

        return PageResponse.of(items, safePage, safeSize, totalItems);
    }

    @Transactional
    public OpportunityDto createOpportunity(Long currentUserId, CreateOpportunityRequest request) {
        if (request == null) {
            throw new BadRequestException("Opportunity payload is required.");
        }
        if (request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("Opportunity title is required.");
        }
        if (request.category() == null || request.category().isBlank()) {
            throw new BadRequestException("Opportunity category is required.");
        }
        if (request.description() == null || request.description().isBlank()) {
            throw new BadRequestException("Opportunity description is required.");
        }

        User author = User.findById(currentUserId);
        if (author == null) {
            throw new NotFoundException("User not found.");
        }

        ProOpportunity opp = new ProOpportunity();
        opp.author = author;
        opp.title = request.title().trim();
        opp.category = request.category().trim();
        opp.description = request.description().trim();
        opp.organization = blankToNull(request.organization());
        opp.domain = blankToNull(request.domain());
        opp.isActive = true;
        opp.tags = sanitizeTags(request.tags());
        opp.persist();

        return OpportunityDto.from(opp, null, false);
    }

    @Transactional
    public OpportunityDto updateOpportunity(Long currentUserId, Long opportunityId, UpdateOpportunityRequest request) {
        if (request == null) {
            throw new BadRequestException("Opportunity update payload is required.");
        }
        ProOpportunity opp = requireOpportunityWithAuthor(opportunityId);
        if (!opp.author.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the opportunity author can update this listing.");
        }

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("Opportunity title cannot be blank.");
            }
            opp.title = request.title().trim();
        }
        if (request.category() != null) {
            if (request.category().isBlank()) {
                throw new BadRequestException("Opportunity category cannot be blank.");
            }
            opp.category = request.category().trim();
        }
        if (request.description() != null) {
            if (request.description().isBlank()) {
                throw new BadRequestException("Opportunity description cannot be blank.");
            }
            opp.description = request.description().trim();
        }
        if (request.organization() != null) {
            opp.organization = blankToNull(request.organization());
        }
        if (request.domain() != null) {
            opp.domain = blankToNull(request.domain());
        }
        if (request.isActive() != null) {
            opp.isActive = request.isActive();
        }
        if (request.tags() != null) {
            opp.tags = sanitizeTags(request.tags());
        }

        boolean applied = ProOpportunityApplication.count(
            "opportunity.id = ?1 and applicant.id = ?2", opp.id, currentUserId
        ) > 0;
        return OpportunityDto.from(opp, null, applied);
    }

    @Transactional
    public void deleteOpportunity(Long currentUserId, Long opportunityId) {
        ProOpportunity opp = requireOpportunityWithAuthor(opportunityId);
        if (!opp.author.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the opportunity author can delete this listing.");
        }
        ProOpportunityApplication.delete("opportunity.id", opp.id);
        opp.delete();
    }

    @Transactional
    public OpportunityApplicationDto applyToOpportunity(
        Long currentUserId,
        Long opportunityId,
        ApplyOpportunityRequest request
    ) {
        ProOpportunity opp = requireOpportunityWithAuthor(opportunityId);
        if (!opp.isActive) {
            throw new BadRequestException("This opportunity is no longer accepting applications.");
        }
        if (opp.author.id.equals(currentUserId)) {
            throw new BadRequestException("You cannot apply to your own opportunity.");
        }

        User applicant = User.findById(currentUserId);
        if (applicant == null) {
            throw new NotFoundException("User not found.");
        }

        if (ProOpportunityApplication.count("opportunity.id = ?1 and applicant.id = ?2", opp.id, currentUserId) > 0) {
            throw conflict("You have already applied to this opportunity.");
        }

        ProOpportunityApplication app = new ProOpportunityApplication();
        app.opportunity = opp;
        app.applicant = applicant;
        app.message = request != null ? blankToNull(request.message()) : null;
        app.resumeMediaId = request != null ? blankToNull(request.resumeMediaId()) : null;
        app.status = OpportunityApplicationStatus.PENDING;
        app.persist();

        notificationPublisher.publish(
            opp.author.id,
            LensType.PRO,
            "PRO_OPPORTUNITY_APPLICATION",
            "New application for \"" + opp.title + "\"",
            applicant.displayName() + " applied to your opportunity.",
            String.valueOf(opp.id)
        );

        return OpportunityApplicationDto.from(app);
    }

    public List<OpportunityApplicationDto> listApplications(Long currentUserId, Long opportunityId) {
        ProOpportunity opp = requireOpportunityWithAuthor(opportunityId);
        if (!opp.author.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the opportunity author can view applications.");
        }

        List<ProOpportunityApplication> apps = ProOpportunityApplication.getEntityManager()
            .createQuery(
                "SELECT a FROM ProOpportunityApplication a JOIN FETCH a.applicant JOIN FETCH a.opportunity " +
                "WHERE a.opportunity.id = :oid ORDER BY a.createdAt DESC, a.id DESC",
                ProOpportunityApplication.class
            )
            .setParameter("oid", opportunityId)
            .getResultList();

        return apps.stream().map(OpportunityApplicationDto::from).toList();
    }

    @Transactional
    public OpportunityApplicationDto updateApplicationStatus(
        Long currentUserId,
        Long opportunityId,
        Long applicationId,
        UpdateApplicationStatusRequest request
    ) {
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw new BadRequestException("Application status is required.");
        }
        ProOpportunity opp = requireOpportunityWithAuthor(opportunityId);
        if (!opp.author.id.equals(currentUserId)) {
            throw new ForbiddenException("Only the opportunity author can update application status.");
        }

        ProOpportunityApplication app = ProOpportunityApplication.getEntityManager()
            .createQuery(
                "SELECT a FROM ProOpportunityApplication a JOIN FETCH a.applicant JOIN FETCH a.opportunity " +
                "WHERE a.id = :aid AND a.opportunity.id = :oid",
                ProOpportunityApplication.class
            )
            .setParameter("aid", applicationId)
            .setParameter("oid", opportunityId)
            .getResultStream()
            .findFirst()
            .orElseThrow(() -> new NotFoundException("Application not found for this opportunity."));

        OpportunityApplicationStatus nextStatus = OpportunityApplicationStatus.fromString(request.status());
        app.status = nextStatus;

        if (nextStatus == OpportunityApplicationStatus.ACCEPTED) {
            chatProvisioningService.ensureDirectChat(
                LensType.PRO,
                opp.author.id,
                app.applicant.id,
                "Congratulations! Your application for \"" + opp.title + "\" was accepted."
            );
        }

        notificationPublisher.publish(
            app.applicant.id,
            LensType.PRO,
            "PRO_APPLICATION_STATUS",
            "Application update: " + opp.title,
            "Your application status is now " + nextStatus.name() + ".",
            String.valueOf(opp.id)
        );

        return OpportunityApplicationDto.from(app);
    }

    // =========================================================
    // INTERNAL HELPERS
    // =========================================================

    private ProProject requireProjectWithOwner(Long projectId) {
        return ProProject.getEntityManager()
            .createQuery("SELECT p FROM ProProject p JOIN FETCH p.owner WHERE p.id = :id", ProProject.class)
            .setParameter("id", projectId)
            .getResultStream()
            .findFirst()
            .orElseThrow(() -> new NotFoundException("Project not found."));
    }

    private List<ProProjectMember> loadProjectMembers(Long projectId) {
        return ProProjectMember.getEntityManager()
            .createQuery(
                "SELECT m FROM ProProjectMember m JOIN FETCH m.user WHERE m.project.id = :pid ORDER BY m.joinedAt ASC, m.id ASC",
                ProProjectMember.class
            )
            .setParameter("pid", projectId)
            .getResultList();
    }

    private ProOpportunity requireOpportunityWithAuthor(Long opportunityId) {
        return ProOpportunity.getEntityManager()
            .createQuery("SELECT o FROM ProOpportunity o JOIN FETCH o.author WHERE o.id = :id", ProOpportunity.class)
            .setParameter("id", opportunityId)
            .getResultStream()
            .findFirst()
            .orElseThrow(() -> new NotFoundException("Opportunity not found."));
    }

    private Map<Long, String> batchResolveProfilePhotos(Set<Long> profileIds) {
        if (profileIds == null || profileIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ProfilePhoto> photos = ProfilePhoto.list(
            "profile.id in ?1",
            Sort.by("isPrimary").descending().and("sortOrder").and("id"),
            profileIds
        );
        Map<Long, String> result = new HashMap<>();
        for (ProfilePhoto photo : photos) {
            result.putIfAbsent(photo.profile.id, photo.url);
        }
        return result;
    }

    private Map<Long, String> batchResolveProRoles(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Profile> profiles = Profile.list("user.id in ?1 and profileType = ?2", userIds, LensType.PRO);
        Map<Long, String> roles = new HashMap<>();
        for (Profile p : profiles) {
            roles.put(p.user.id, firstNonBlank(p.role, p.occupation, "Student"));
        }
        return roles;
    }

    private String resolveUserProRole(Long userId) {
        Profile p = Profile.find("user.id = ?1 and profileType = ?2", userId, LensType.PRO).firstResult();
        return p != null ? firstNonBlank(p.role, p.occupation, "Student") : "Student";
    }

    private ProConnectionDto toConnectionDto(ProConnection conn, String requesterRole, String targetRole) {
        return new ProConnectionDto(
            conn.id,
            conn.requester.id,
            conn.requester.displayName(),
            requesterRole,
            conn.requester.avatarUrl,
            conn.targetUser.id,
            conn.targetProfile.id,
            conn.targetUser.displayName(),
            targetRole,
            conn.targetUser.avatarUrl,
            conn.pitchMessage,
            conn.status,
            conn.conversationId,
            conn.createdAt,
            conn.respondedAt
        );
    }

    private static boolean matchesTalentSearch(Profile p, User u, String q) {
        if (containsIgnoreCase(u.displayName(), q)
            || containsIgnoreCase(u.username, q)
            || containsIgnoreCase(p.role, q)
            || containsIgnoreCase(p.occupation, q)
            || containsIgnoreCase(p.bio, q)
            || containsIgnoreCase(u.university, q)) {
            return true;
        }
        if (p.skills != null) {
            for (String skill : p.skills) {
                if (containsIgnoreCase(skill, q)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesOpportunitySearch(ProOpportunity o, String q) {
        if (containsIgnoreCase(o.title, q)
            || containsIgnoreCase(o.category, q)
            || containsIgnoreCase(o.description, q)
            || containsIgnoreCase(o.organization, q)) {
            return true;
        }
        if (o.tags != null) {
            for (String tag : o.tags) {
                if (containsIgnoreCase(tag, q)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(String source, String needleLower) {
        return source != null && source.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private static Set<String> parseNormalizedSkills(List<String> rawSkills) {
        if (rawSkills == null || rawSkills.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> set = new LinkedHashSet<>();
        for (String item : rawSkills) {
            if (item == null || item.isBlank()) {
                continue;
            }
            for (String part : item.split(",")) {
                String trimmed = part.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty()) {
                    set.add(trimmed);
                }
            }
        }
        return set;
    }

    private static boolean matchesAnySkill(List<String> candidateSkills, Set<String> targetSkillsLower) {
        if (candidateSkills == null || candidateSkills.isEmpty()) {
            return false;
        }
        for (String skill : candidateSkills) {
            if (skill != null && targetSkillsLower.contains(skill.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    private static int priorityOf(ProConnectionStatus status) {
        return switch (status) {
            case ACCEPTED -> 3;
            case PENDING -> 2;
            case DECLINED -> 1;
        };
    }

    private static List<String> sanitizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> cleaned = new ArrayList<>();
        for (String tag : rawTags) {
            if (tag != null && !tag.isBlank()) {
                String trimmed = tag.trim();
                if (!cleaned.contains(trimmed)) {
                    cleaned.add(trimmed);
                }
            }
        }
        return cleaned;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static WebApplicationException conflict(String message) {
        return new WebApplicationException(
            Response.status(Response.Status.CONFLICT)
                .entity(Map.of("message", message))
                .build()
        );
    }
}
