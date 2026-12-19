package com.proiect.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import com.proiect.common.NotificationPublisher;
import com.proiect.common.PresenceStatus;
import com.proiect.common.RealtimeEventBus;
import com.proiect.dating.UserBlock;
import com.proiect.media.MediaAsset;
import com.proiect.profile.Profile;
import com.proiect.profile.ProfileLinkDto;
import com.proiect.profile.User;

import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
public class ChatService implements ChatProvisioningService {

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_ATTACHMENTS_PER_MESSAGE = 10;
    private static final Set<String> ALLOWED_CALL_SIGNAL_TYPES = Set.of(
        "CALL_OFFER",
        "CALL_ANSWER",
        "ICE_CANDIDATE",
        "CALL_END"
    );

    @Inject
    RealtimeEventBus realtimeEventBus;

    @Inject
    NotificationPublisher notificationPublisher;

    // =========================================================================
    // ChatProvisioningService (cross-module provisioning for PRO, SOCIAL, DATE)
    // =========================================================================

    @Override
    @Transactional
    public Optional<Long> ensureDirectChat(LensType lens, Long userAId, Long userBId, String initialMessage) {
        if (lens == null || userAId == null || userBId == null || userAId.equals(userBId)) {
            return Optional.empty();
        }
        User userA = User.findById(userAId);
        User userB = User.findById(userBId);
        if (userA == null || userB == null) {
            return Optional.empty();
        }

        String directKey = Conversation.buildDirectKey(lens, userAId, userBId);
        Conversation existing = Conversation.find("directKey", directKey).firstResult();
        if (existing != null) {
            ensureParticipantRow(existing, userA, ParticipantRole.MEMBER);
            ensureParticipantRow(existing, userB, ParticipantRole.MEMBER);
            if (initialMessage != null && !initialMessage.isBlank()) {
                createTextMessageInternal(existing, userA, initialMessage.trim());
            }
            return Optional.of(existing.id);
        }

        Conversation conversation = new Conversation();
        conversation.lens = lens;
        conversation.isGroup = false;
        conversation.directKey = directKey;
        conversation.createdBy = userA;
        conversation.persist();

        ensureParticipantRow(conversation, userA, ParticipantRole.MEMBER);
        ensureParticipantRow(conversation, userB, ParticipantRole.MEMBER);

        if (initialMessage != null && !initialMessage.isBlank()) {
            createTextMessageInternal(conversation, userA, initialMessage.trim());
        }

        notifyChatCreated(conversation, List.of(userAId, userBId));
        return Optional.of(conversation.id);
    }

    @Override
    @Transactional
    public Optional<Long> createGroupChat(
        LensType lens,
        Long creatorId,
        String name,
        String description,
        List<Long> memberIds
    ) {
        if (lens == null || creatorId == null) {
            return Optional.empty();
        }
        User creator = User.findById(creatorId);
        if (creator == null) {
            return Optional.empty();
        }

        String cleanName = (name != null && !name.isBlank()) ? name.trim() : "New Group";
        Conversation conversation = new Conversation();
        conversation.lens = lens;
        conversation.isGroup = true;
        conversation.name = truncate(cleanName, 150);
        conversation.description = blankToNull(truncate(description, 1000));
        conversation.createdBy = creator;
        conversation.persist();

        Set<Long> addedUserIds = new LinkedHashSet<>();
        ensureParticipantRow(conversation, creator, ParticipantRole.ADMIN);
        addedUserIds.add(creator.id);

        if (memberIds != null) {
            for (Long memberId : memberIds) {
                if (memberId == null || addedUserIds.contains(memberId)) {
                    continue;
                }
                User member = User.findById(memberId);
                if (member != null) {
                    ensureParticipantRow(conversation, member, ParticipantRole.MEMBER);
                    addedUserIds.add(member.id);
                }
            }
        }

        notifyChatCreated(conversation, addedUserIds);
        return Optional.of(conversation.id);
    }

    @Override
    @Transactional
    public void addParticipant(Long conversationId, Long userId) {
        if (conversationId == null || userId == null) {
            return;
        }
        Conversation conversation = Conversation.findById(conversationId);
        if (conversation == null || !conversation.isGroup) {
            return;
        }
        User user = User.findById(userId);
        if (user == null) {
            return;
        }
        boolean created = ensureParticipantRow(conversation, user, ParticipantRole.MEMBER);
        if (created) {
            List<Long> allParticipantIds = getParticipantUserIds(conversationId);
            realtimeEventBus.publishToUsers(
                allParticipantIds,
                "CHAT_UPDATED",
                conversation.lens,
                conversation.id,
                Map.of("action", "MEMBER_ADDED", "userId", userId)
            );
        }
    }

    @Override
    @Transactional
    public void removeParticipant(Long conversationId, Long userId) {
        if (conversationId == null || userId == null) {
            return;
        }
        Conversation conversation = Conversation.findById(conversationId);
        if (conversation == null || !conversation.isGroup) {
            return;
        }
        ConversationParticipant participant = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", conversationId, userId)
            .firstResult();
        if (participant == null) {
            return;
        }
        boolean wasAdmin = participant.role == ParticipantRole.ADMIN;
        participant.delete();

        List<ConversationParticipant> remaining = ConversationParticipant.list(
            "conversation.id",
            Sort.by("joinedAt").and("id"),
            conversationId
        );
        if (remaining.isEmpty()) {
            conversation.delete();
            return;
        }
        if (wasAdmin && remaining.stream().noneMatch(p -> p.role == ParticipantRole.ADMIN)) {
            remaining.get(0).role = ParticipantRole.ADMIN;
        }
        List<Long> notifyIds = remaining.stream().map(p -> p.user.id).collect(Collectors.toCollection(ArrayList::new));
        notifyIds.add(userId);
        realtimeEventBus.publishToUsers(
            notifyIds,
            "CHAT_UPDATED",
            conversation.lens,
            conversation.id,
            Map.of("action", "MEMBER_REMOVED", "userId", userId)
        );
    }

    // =========================================================================
    // Conversations & Contacts
    // =========================================================================

    public List<ChatDtos.ChatListItemDto> listChats(Long currentUserId, LensType lens) {
        List<ConversationParticipant> myMemberships = ConversationParticipant.list(
            "user.id = ?1 and conversation.lens = ?2",
            currentUserId,
            lens
        );
        if (myMemberships.isEmpty()) {
            return List.of();
        }

        List<Long> convIds = myMemberships.stream().map(p -> p.conversation.id).toList();
        List<ConversationParticipant> allParticipants = ConversationParticipant.list(
            "conversation.id in ?1",
            convIds
        );
        Map<Long, List<ConversationParticipant>> participantsByConv = allParticipants.stream()
            .collect(Collectors.groupingBy(p -> p.conversation.id));

        Set<Long> lastMessageIds = myMemberships.stream()
            .map(p -> p.conversation.lastMessageId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Long, Message> lastMessageById = new HashMap<>();
        Map<Long, List<MessageAttachment>> attachmentsByMsgId = new HashMap<>();
        if (!lastMessageIds.isEmpty()) {
            List<Message> msgs = Message.list("id in ?1", lastMessageIds);
            for (Message m : msgs) {
                lastMessageById.put(m.id, m);
            }
            List<MessageAttachment> atts = MessageAttachment.list(
                "message.id in ?1",
                Sort.by("sortOrder").and("id"),
                lastMessageIds
            );
            attachmentsByMsgId = atts.stream().collect(Collectors.groupingBy(a -> a.message.id));
        }

        Set<Long> directPartnerIds = new HashSet<>();
        for (ConversationParticipant myRow : myMemberships) {
            Conversation conv = myRow.conversation;
            if (!conv.isGroup) {
                findOtherParticipant(participantsByConv.getOrDefault(conv.id, List.of()), currentUserId)
                    .ifPresent(other -> directPartnerIds.add(other.user.id));
            }
        }
        Map<Long, Profile> partnerProfiles = loadLensProfiles(directPartnerIds, lens);

        List<ChatDtos.ChatListItemDto> items = new ArrayList<>();
        for (ConversationParticipant myRow : myMemberships) {
            Conversation conv = myRow.conversation;
            List<ConversationParticipant> members = participantsByConv.getOrDefault(conv.id, List.of());
            Message lastMsg = conv.lastMessageId != null ? lastMessageById.get(conv.lastMessageId) : null;
            if (lastMsg != null && myRow.clearedAt != null && !lastMsg.createdAt.isAfter(myRow.clearedAt)) {
                lastMsg = null;
            }
            List<MessageAttachment> lastAtts = lastMsg != null
                ? attachmentsByMsgId.getOrDefault(lastMsg.id, List.of())
                : List.of();
            items.add(buildChatListItemDto(currentUserId, myRow, members, lastMsg, lastAtts, partnerProfiles));
        }

        items.sort(
            Comparator.comparing(ChatDtos.ChatListItemDto::isPinned).reversed()
                .thenComparing(
                    ChatDtos.ChatListItemDto::lastMessageAt,
                    Comparator.nullsLast(Comparator.reverseOrder())
                )
                .thenComparing(ChatDtos.ChatListItemDto::id, Comparator.reverseOrder())
        );

        return items;
    }

    public List<ChatDtos.ChatContactDto> listContacts(Long currentUserId, LensType lens, String query, int limit) {
        int safeLimit = Math.min(100, Math.max(1, limit));
        String normalizedQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";

        Set<Long> blockedIds = findAllBlockedRelatedUserIds(currentUserId);
        List<Profile> profiles = Profile.list("profileType = ?1 and user.id != ?2", lens, currentUserId);

        List<ChatDtos.ChatContactDto> result = new ArrayList<>();
        for (Profile profile : profiles) {
            User user = profile.user;
            if (user == null || blockedIds.contains(user.id)) {
                continue;
            }
            if (lens == LensType.DATE && profile.isPaused) {
                continue;
            }

            String displayName = user.displayName();
            String username = user.username != null ? user.username : "";
            String role = resolveContactSubtitle(lens, profile, user);

            if (!normalizedQuery.isEmpty()) {
                boolean matches = displayName.toLowerCase(Locale.ROOT).contains(normalizedQuery)
                    || username.toLowerCase(Locale.ROOT).contains(normalizedQuery)
                    || (role != null && role.toLowerCase(Locale.ROOT).contains(normalizedQuery));
                if (!matches) {
                    continue;
                }
            }

            result.add(new ChatDtos.ChatContactDto(
                user.id,
                displayName,
                username,
                resolveEffectiveAvatar(user, profile),
                role,
                toClientPresence(user.presenceStatus),
                user.isVerifiedStudent() ? "Student" : null
            ));
        }

        result.sort(
            Comparator.comparing((ChatDtos.ChatContactDto c) -> !"online".equals(c.status()))
                .thenComparing(ChatDtos.ChatContactDto::name, String.CASE_INSENSITIVE_ORDER)
        );

        return result.size() > safeLimit ? result.subList(0, safeLimit) : result;
    }

    @Transactional
    public ChatDtos.ChatDetailDto createDirectChat(Long currentUserId, ChatDtos.CreateDirectChatRequest request) {
        if (request == null || request.lens() == null || request.targetUserId() == null) {
            throw new BadRequestException("lens and targetUserId are required.");
        }
        if (currentUserId.equals(request.targetUserId())) {
            throw new BadRequestException("Cannot create a direct chat with yourself.");
        }
        User target = User.findById(request.targetUserId());
        if (target == null) {
            throw new NotFoundException("Target user not found.");
        }
        if (isBlockedBetween(currentUserId, request.targetUserId())) {
            throw new ForbiddenException("Cannot start a conversation because one of the users is blocked.");
        }

        Long chatId = ensureDirectChat(request.lens(), currentUserId, request.targetUserId(), request.initialMessage())
            .orElseThrow(() -> new BadRequestException("Unable to create direct conversation."));
        return getChatDetails(currentUserId, chatId);
    }

    @Transactional
    public ChatDtos.ChatDetailDto createGroupChatFromApi(Long currentUserId, ChatDtos.CreateGroupChatRequest request) {
        if (request == null || request.lens() == null) {
            throw new BadRequestException("lens is required.");
        }
        if (request.name() == null || request.name().isBlank()) {
            throw new BadRequestException("Group name is required.");
        }

        Long chatId = createGroupChat(
            request.lens(),
            currentUserId,
            request.name(),
            request.description(),
            request.memberIds()
        ).orElseThrow(() -> new BadRequestException("Unable to create group conversation."));

        Conversation conversation = Conversation.findById(chatId);
        if (conversation != null && request.avatarUrl() != null && !request.avatarUrl().isBlank()) {
            conversation.avatarUrl = request.avatarUrl().trim();
        }
        if (conversation != null && request.initialMessage() != null && !request.initialMessage().isBlank()) {
            User creator = User.findById(currentUserId);
            if (creator != null) {
                createTextMessageInternal(conversation, creator, request.initialMessage().trim());
            }
        }

        return getChatDetails(currentUserId, chatId);
    }

    public ChatDtos.ChatDetailDto getChatDetails(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        Conversation conv = myRow.conversation;
        List<ConversationParticipant> members = ConversationParticipant.list(
            "conversation.id",
            Sort.by("joinedAt").and("id"),
            chatId
        );

        Message lastMsg = conv.lastMessageId != null ? Message.findById(conv.lastMessageId) : null;
        if (lastMsg != null && myRow.clearedAt != null && !lastMsg.createdAt.isAfter(myRow.clearedAt)) {
            lastMsg = null;
        }
        List<MessageAttachment> lastAtts = lastMsg != null
            ? MessageAttachment.list("message.id", Sort.by("sortOrder").and("id"), lastMsg.id)
            : List.of();

        if (!conv.isGroup) {
            Optional<ConversationParticipant> otherOpt = findOtherParticipant(members, currentUserId);
            User otherUser = otherOpt.map(p -> p.user).orElse(null);
            Profile otherProfile = otherUser != null
                ? Profile.find("user.id = ?1 and profileType = ?2", otherUser.id, conv.lens).firstResult()
                : null;
            Map<Long, Profile> profileMap = (otherUser != null && otherProfile != null)
                ? Map.of(otherUser.id, otherProfile)
                : Map.of();

            ChatDtos.ChatListItemDto chatItem = buildChatListItemDto(
                currentUserId, myRow, members, lastMsg, lastAtts, profileMap
            );

            boolean isBlocked = otherUser != null && isUserBlockedBy(currentUserId, otherUser.id);
            boolean blockedByOther = otherUser != null && isUserBlockedBy(otherUser.id, currentUserId);

            ChatDtos.ChatProfileDetailsDto profileDetails = buildDirectProfileDetails(
                currentUserId, conv.lens, otherUser, otherProfile
            );

            return new ChatDtos.ChatDetailDto(chatItem, isBlocked, blockedByOther, profileDetails, null);
        }

        ChatDtos.ChatListItemDto chatItem = buildChatListItemDto(
            currentUserId, myRow, members, lastMsg, lastAtts, Map.of()
        );

        Set<Long> memberUserIds = members.stream().map(m -> m.user.id).collect(Collectors.toSet());
        Map<Long, Profile> memberProfiles = loadLensProfiles(memberUserIds, conv.lens);

        List<ChatDtos.ChatGroupMemberDto> memberDtos = new ArrayList<>();
        List<Long> adminIds = new ArrayList<>();
        int onlineCount = 0;

        for (ConversationParticipant member : members) {
            User u = member.user;
            boolean isAdmin = member.role == ParticipantRole.ADMIN;
            if (isAdmin) {
                adminIds.add(u.id);
            }
            if (u.presenceStatus == PresenceStatus.ONLINE) {
                onlineCount++;
            }
            memberDtos.add(new ChatDtos.ChatGroupMemberDto(
                u.id,
                u.displayName(),
                u.username,
                resolveEffectiveAvatar(u, memberProfiles.get(u.id)),
                toClientPresence(u.presenceStatus),
                isAdmin
            ));
        }

        ChatDtos.ChatGroupDto groupDto = new ChatDtos.ChatGroupDto(
            conv.id,
            conv.name,
            conv.avatarUrl,
            members.size(),
            onlineCount,
            memberDtos,
            myRow.isMuted
        );

        ChatDtos.ChatProfileDetailsDto groupProfile = new ChatDtos.ChatProfileDetailsDto(
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            conv.description,
            conv.createdAt,
            adminIds
        );

        return new ChatDtos.ChatDetailDto(chatItem, false, false, groupProfile, groupDto);
    }

    // =========================================================================
    // Messages, Reactions, Media & Files
    // =========================================================================

    public List<ChatDtos.ChatMessageDto> getMessages(Long currentUserId, Long chatId, Long beforeId, int size) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size > 0 ? size : DEFAULT_PAGE_SIZE));

        StringBuilder hql = new StringBuilder("conversation.id = ?1");
        List<Object> params = new ArrayList<>();
        params.add(chatId);
        int idx = 2;

        if (beforeId != null && beforeId > 0) {
            hql.append(" and id < ?").append(idx++);
            params.add(beforeId);
        }
        if (myRow.clearedAt != null) {
            hql.append(" and createdAt > ?").append(idx++);
            params.add(myRow.clearedAt);
        }

        List<Message> descList = Message.find(hql.toString(), Sort.by("id").descending(), params.toArray())
            .page(0, safeSize)
            .list();
        if (descList.isEmpty()) {
            return List.of();
        }

        List<Message> chronological = new ArrayList<>(descList);
        Collections.reverse(chronological);

        List<Long> msgIds = chronological.stream().map(m -> m.id).toList();
        Map<Long, List<MessageAttachment>> attsByMsg = MessageAttachment
            .list("message.id in ?1", Sort.by("sortOrder").and("id"), msgIds)
            .stream()
            .map(a -> (MessageAttachment) a)
            .collect(Collectors.groupingBy(a -> a.message.id));

        Map<Long, List<MessageReaction>> reactionsByMsg = MessageReaction
            .list("message.id in ?1", Sort.by("createdAt").and("id"), msgIds)
            .stream()
            .map(r -> (MessageReaction) r)
            .collect(Collectors.groupingBy(r -> r.message.id));

        List<ConversationParticipant> participants = ConversationParticipant.list("conversation.id", chatId);
        long maxOtherReadId = participants.stream()
            .filter(p -> !p.user.id.equals(currentUserId) && p.lastReadMessageId != null)
            .mapToLong(p -> p.lastReadMessageId)
            .max()
            .orElse(0L);

        Set<Long> senderIds = chronological.stream().map(m -> m.sender.id).collect(Collectors.toSet());
        Map<Long, Profile> senderProfiles = loadLensProfiles(senderIds, myRow.conversation.lens);

        return chronological.stream()
            .map(msg -> toMessageDto(
                msg,
                currentUserId,
                attsByMsg.getOrDefault(msg.id, List.of()),
                reactionsByMsg.getOrDefault(msg.id, List.of()),
                senderProfiles.get(msg.sender.id),
                maxOtherReadId
            ))
            .toList();
    }

    @Transactional
    public ChatDtos.ChatMessageDto sendMessage(
        Long currentUserId,
        Long chatId,
        ChatDtos.SendMessageRequest request
    ) {
        if (request == null) {
            throw new BadRequestException("Message payload is required.");
        }
        ConversationParticipant senderRow = requireParticipant(currentUserId, chatId);
        Conversation conv = senderRow.conversation;
        List<ConversationParticipant> participants = ConversationParticipant.list("conversation.id", chatId);

        if (!conv.isGroup) {
            Optional<ConversationParticipant> otherOpt = findOtherParticipant(participants, currentUserId);
            if (otherOpt.isPresent() && isBlockedBetween(currentUserId, otherOpt.get().user.id)) {
                throw new ForbiddenException("Cannot send messages to a blocked conversation.");
            }
        }

        if (request.replyToId() != null) {
            Message replyTarget = Message.findById(request.replyToId());
            if (replyTarget == null || !replyTarget.conversation.id.equals(chatId)) {
                throw new BadRequestException("Replied message does not exist in this conversation.");
            }
        }

        List<ChatDtos.AttachmentInput> rawAttachments = request.attachments() != null
            ? request.attachments().stream().filter(Objects::nonNull).toList()
            : List.of();
        if (rawAttachments.size() > MAX_ATTACHMENTS_PER_MESSAGE) {
            throw new BadRequestException("Maximum " + MAX_ATTACHMENTS_PER_MESSAGE + " attachments allowed per message.");
        }

        String trimmedText = blankToNull(request.text());
        ChatMessageType requestedType = ChatMessageType.fromString(request.type());
        ChatMessageType resolvedType;

        if (requestedType == ChatMessageType.AUDIO) {
            if (rawAttachments.isEmpty()) {
                throw new BadRequestException("Audio message requires an uploaded audio attachment.");
            }
            resolvedType = ChatMessageType.AUDIO;
        } else if (!rawAttachments.isEmpty()) {
            if (rawAttachments.size() == 1) {
                ChatAttachmentKind singleKind = resolveAttachmentKind(rawAttachments.get(0));
                resolvedType = switch (singleKind) {
                    case IMAGE -> ChatMessageType.IMAGE;
                    case AUDIO -> ChatMessageType.AUDIO;
                    case FILE -> ChatMessageType.FILE;
                };
            } else {
                resolvedType = ChatMessageType.ATTACHMENTS;
            }
        } else {
            if (trimmedText == null) {
                throw new BadRequestException("Message text or at least one attachment is required.");
            }
            resolvedType = ChatMessageType.TEXT;
        }

        Message message = new Message();
        message.conversation = conv;
        message.sender = senderRow.user;
        message.type = resolvedType;
        message.body = trimmedText;
        message.replyToId = request.replyToId();
        if (resolvedType == ChatMessageType.AUDIO) {
            message.audioDuration = request.duration() != null ? Math.max(0, request.duration()) : 0;
            message.audioWaveform = encodeWaveform(request.waveform());
        }
        message.persist();

        List<MessageAttachment> persistedAttachments = new ArrayList<>();
        int sortIdx = 0;
        for (ChatDtos.AttachmentInput input : rawAttachments) {
            MessageAttachment att = persistAttachment(message, input, sortIdx++);
            persistedAttachments.add(att);
        }

        conv.lastMessageId = message.id;
        conv.lastMessageAt = message.createdAt;
        senderRow.lastReadMessageId = message.id;
        senderRow.lastReadAt = message.createdAt;
        senderRow.manualUnread = false;

        Profile senderProfile = Profile.find("user.id = ?1 and profileType = ?2", currentUserId, conv.lens).firstResult();
        ChatDtos.ChatMessageDto senderDto = toMessageDto(
            message, currentUserId, persistedAttachments, List.of(), senderProfile, 0L
        );

        String previewText = resolvePreview(message, persistedAttachments).text();
        for (ConversationParticipant participant : participants) {
            Long recipientId = participant.user.id;
            ChatDtos.ChatMessageDto dtoForUser = recipientId.equals(currentUserId)
                ? senderDto
                : toMessageDto(message, recipientId, persistedAttachments, List.of(), senderProfile, 0L);

            realtimeEventBus.publishToUser(recipientId, "MESSAGE_CREATED", conv.lens, conv.id, dtoForUser);

            if (!recipientId.equals(currentUserId) && !participant.isMuted) {
                String title = conv.isGroup
                    ? conv.name + " · " + senderRow.user.displayName()
                    : senderRow.user.displayName();
                notificationPublisher.publish(
                    recipientId,
                    conv.lens,
                    "CHAT_MESSAGE",
                    title,
                    previewText,
                    String.valueOf(conv.id)
                );
            }
        }

        return senderDto;
    }

    @Transactional
    public ChatDtos.ChatMessageDto editMessage(
        Long currentUserId,
        Long chatId,
        Long messageId,
        ChatDtos.EditMessageRequest request
    ) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (request == null || request.text() == null || request.text().isBlank()) {
            throw new BadRequestException("Edited message text is required.");
        }
        Message message = Message.findById(messageId);
        if (message == null || !message.conversation.id.equals(chatId)) {
            throw new NotFoundException("Message not found.");
        }
        if (!message.sender.id.equals(currentUserId)) {
            throw new ForbiddenException("You can only edit your own messages.");
        }
        if (message.isDeleted) {
            throw new BadRequestException("Deleted messages cannot be edited.");
        }
        if (message.type != ChatMessageType.TEXT) {
            throw new BadRequestException("Only text messages can be edited.");
        }

        message.body = request.text().trim();
        message.isEdited = true;
        message.editedAt = Instant.now();

        List<MessageAttachment> atts = MessageAttachment.list("message.id", Sort.by("sortOrder").and("id"), message.id);
        List<MessageReaction> reactions = MessageReaction.list("message.id", Sort.by("createdAt").and("id"), message.id);
        Profile senderProfile = Profile
            .find("user.id = ?1 and profileType = ?2", message.sender.id, myRow.conversation.lens)
            .firstResult();

        List<ConversationParticipant> participants = ConversationParticipant.list("conversation.id", chatId);
        long maxOtherReadId = participants.stream()
            .filter(p -> !p.user.id.equals(currentUserId) && p.lastReadMessageId != null)
            .mapToLong(p -> p.lastReadMessageId)
            .max()
            .orElse(0L);

        ChatDtos.ChatMessageDto senderDto = toMessageDto(
            message, currentUserId, atts, reactions, senderProfile, maxOtherReadId
        );

        for (ConversationParticipant participant : participants) {
            ChatDtos.ChatMessageDto dtoForUser = participant.user.id.equals(currentUserId)
                ? senderDto
                : toMessageDto(message, participant.user.id, atts, reactions, senderProfile, maxOtherReadId);
            realtimeEventBus.publishToUser(
                participant.user.id,
                "MESSAGE_UPDATED",
                myRow.conversation.lens,
                chatId,
                dtoForUser
            );
        }

        return senderDto;
    }

    @Transactional
    public ChatDtos.ChatMessageDto deleteMessage(Long currentUserId, Long chatId, Long messageId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        Message message = Message.findById(messageId);
        if (message == null || !message.conversation.id.equals(chatId)) {
            throw new NotFoundException("Message not found.");
        }
        if (!message.sender.id.equals(currentUserId)) {
            throw new ForbiddenException("You can only delete your own messages.");
        }

        if (!message.isDeleted) {
            message.isDeleted = true;
            message.deletedAt = Instant.now();
            message.body = null;
            MessageAttachment.delete("message.id", message.id);
            MessageReaction.delete("message.id", message.id);
        }

        Profile senderProfile = Profile
            .find("user.id = ?1 and profileType = ?2", message.sender.id, myRow.conversation.lens)
            .firstResult();
        List<ConversationParticipant> participants = ConversationParticipant.list("conversation.id", chatId);

        ChatDtos.ChatMessageDto senderDto = toMessageDto(
            message, currentUserId, List.of(), List.of(), senderProfile, 0L
        );

        for (ConversationParticipant participant : participants) {
            ChatDtos.ChatMessageDto dtoForUser = participant.user.id.equals(currentUserId)
                ? senderDto
                : toMessageDto(message, participant.user.id, List.of(), List.of(), senderProfile, 0L);
            realtimeEventBus.publishToUser(
                participant.user.id,
                "MESSAGE_DELETED",
                myRow.conversation.lens,
                chatId,
                dtoForUser
            );
        }

        return senderDto;
    }

    @Transactional
    public Map<String, List<Long>> toggleReaction(
        Long currentUserId,
        Long chatId,
        Long messageId,
        ChatDtos.ReactionRequest request
    ) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (request == null || request.emoji() == null || request.emoji().isBlank()) {
            throw new BadRequestException("Emoji is required.");
        }
        String cleanEmoji = truncate(request.emoji().trim(), 32);

        Message message = Message.findById(messageId);
        if (message == null || !message.conversation.id.equals(chatId)) {
            throw new NotFoundException("Message not found.");
        }
        if (message.isDeleted) {
            throw new BadRequestException("Cannot react to a deleted message.");
        }

        MessageReaction existing = MessageReaction
            .find("message.id = ?1 and user.id = ?2", messageId, currentUserId)
            .firstResult();

        if (existing != null) {
            if (existing.emoji.equals(cleanEmoji)) {
                existing.delete();
            } else {
                existing.emoji = cleanEmoji;
            }
        } else {
            MessageReaction reaction = new MessageReaction();
            reaction.message = message;
            reaction.user = myRow.user;
            reaction.emoji = cleanEmoji;
            reaction.persist();
        }

        List<MessageReaction> allReactions = MessageReaction.list(
            "message.id",
            Sort.by("createdAt").and("id"),
            messageId
        );
        Map<String, List<Long>> reactionMap = groupReactions(allReactions);

        List<Long> participantIds = getParticipantUserIds(chatId);
        realtimeEventBus.publishToUsers(
            participantIds,
            "MESSAGE_REACTION",
            myRow.conversation.lens,
            chatId,
            Map.of("messageId", messageId, "reactions", reactionMap)
        );

        return reactionMap;
    }

    public List<ChatDtos.ChatMediaItemDto> getSharedMedia(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        String query = myRow.clearedAt != null
            ? "message.conversation.id = ?1 and message.isDeleted = false and kind = ?2 and message.createdAt > ?3"
            : "message.conversation.id = ?1 and message.isDeleted = false and kind = ?2";
        Object[] params = myRow.clearedAt != null
            ? new Object[]{chatId, ChatAttachmentKind.IMAGE, myRow.clearedAt}
            : new Object[]{chatId, ChatAttachmentKind.IMAGE};

        List<MessageAttachment> images = MessageAttachment.list(
            query,
            Sort.by("message.id").descending().and("sortOrder").descending(),
            params
        );

        return images.stream()
            .map(att -> new ChatDtos.ChatMediaItemDto(
                att.id,
                att.url,
                blankToNull(att.message.body) != null ? att.message.body : (att.fileName != null ? att.fileName : "Shared photo"),
                blankToNull(att.message.body),
                att.fileName,
                att.message.sender.displayName(),
                att.message.createdAt,
                att.message.id
            ))
            .toList();
    }

    public List<ChatDtos.ChatSharedFileItemDto> getSharedFiles(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        String query = myRow.clearedAt != null
            ? "message.conversation.id = ?1 and message.isDeleted = false and kind = ?2 and message.createdAt > ?3"
            : "message.conversation.id = ?1 and message.isDeleted = false and kind = ?2";
        Object[] params = myRow.clearedAt != null
            ? new Object[]{chatId, ChatAttachmentKind.FILE, myRow.clearedAt}
            : new Object[]{chatId, ChatAttachmentKind.FILE};

        List<MessageAttachment> files = MessageAttachment.list(
            query,
            Sort.by("message.id").descending().and("sortOrder").descending(),
            params
        );

        return files.stream()
            .map(att -> new ChatDtos.ChatSharedFileItemDto(
                att.id,
                att.url,
                att.fileName != null ? att.fileName : "Attachment",
                att.fileSize,
                att.mimeType,
                att.message.createdAt,
                att.message.id
            ))
            .toList();
    }

    // =========================================================================
    // Read receipts, Settings, Clear, Blocking & Group Management
    // =========================================================================

    @Transactional
    public void markChatRead(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        Conversation conv = myRow.conversation;

        Long latestId = conv.lastMessageId;
        boolean changed = myRow.manualUnread
            || (latestId != null && !latestId.equals(myRow.lastReadMessageId));

        myRow.manualUnread = false;
        if (latestId != null) {
            myRow.lastReadMessageId = latestId;
        }
        myRow.lastReadAt = Instant.now();

        if (changed && latestId != null) {
            List<Long> otherIds = getParticipantUserIds(chatId).stream()
                .filter(id -> !id.equals(currentUserId))
                .toList();
            realtimeEventBus.publishToUsers(
                otherIds,
                "CHAT_READ",
                conv.lens,
                chatId,
                Map.of("userId", currentUserId, "lastReadMessageId", latestId, "readAt", myRow.lastReadAt)
            );
        }
    }

    @Transactional
    public ChatDtos.ChatListItemDto updateChatSettings(
        Long currentUserId,
        Long chatId,
        ChatDtos.UpdateChatSettingsRequest request
    ) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (request == null) {
            throw new BadRequestException("Settings payload is required.");
        }
        if (request.isPinned() != null) {
            myRow.isPinned = request.isPinned();
        }
        if (request.isMuted() != null) {
            myRow.isMuted = request.isMuted();
        }
        if (request.unread() != null) {
            if (Boolean.TRUE.equals(request.unread())) {
                myRow.manualUnread = true;
            } else {
                myRow.manualUnread = false;
                if (myRow.conversation.lastMessageId != null) {
                    myRow.lastReadMessageId = myRow.conversation.lastMessageId;
                }
                myRow.lastReadAt = Instant.now();
            }
        }
        return getChatDetails(currentUserId, chatId).chat();
    }

    @Transactional
    public void clearChat(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        myRow.clearedAt = Instant.now();
        myRow.manualUnread = false;
        if (myRow.conversation.lastMessageId != null) {
            myRow.lastReadMessageId = myRow.conversation.lastMessageId;
        }
        myRow.lastReadAt = Instant.now();
    }

    @Transactional
    public ChatDtos.ChatDetailDto addGroupMember(Long currentUserId, Long chatId, Long targetUserId) {
        ConversationParticipant myRow = requireGroupAdmin(currentUserId, chatId);
        if (targetUserId == null) {
            throw new BadRequestException("userId is required.");
        }
        User target = User.findById(targetUserId);
        if (target == null) {
            throw new NotFoundException("User not found.");
        }
        addParticipant(myRow.conversation.id, targetUserId);
        return getChatDetails(currentUserId, chatId);
    }

    @Transactional
    public ChatDtos.ChatDetailDto toggleGroupAdmin(
        Long currentUserId,
        Long chatId,
        Long targetUserId,
        Boolean explicitAdmin
    ) {
        ConversationParticipant myRow = requireGroupAdmin(currentUserId, chatId);
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("You cannot change your own admin role.");
        }
        ConversationParticipant target = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", chatId, targetUserId)
            .firstResult();
        if (target == null) {
            throw new NotFoundException("Member not found in this group.");
        }

        boolean makeAdmin = explicitAdmin != null ? explicitAdmin : target.role != ParticipantRole.ADMIN;
        target.role = makeAdmin ? ParticipantRole.ADMIN : ParticipantRole.MEMBER;

        realtimeEventBus.publishToUsers(
            getParticipantUserIds(chatId),
            "CHAT_UPDATED",
            myRow.conversation.lens,
            chatId,
            Map.of("action", "ADMIN_UPDATED", "userId", targetUserId, "isAdmin", makeAdmin)
        );
        return getChatDetails(currentUserId, chatId);
    }

    @Transactional
    public ChatDtos.ChatDetailDto removeGroupMember(Long currentUserId, Long chatId, Long targetUserId) {
        requireGroupAdmin(currentUserId, chatId);
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Use the leave endpoint to leave the group.");
        }
        removeParticipant(chatId, targetUserId);
        return getChatDetails(currentUserId, chatId);
    }

    @Transactional
    public void leaveGroup(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (!myRow.conversation.isGroup) {
            throw new BadRequestException("Cannot leave a direct conversation.");
        }
        removeParticipant(chatId, currentUserId);
    }

    @Transactional
    public void blockDirectChatUser(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (myRow.conversation.isGroup) {
            throw new BadRequestException("Cannot block a group conversation.");
        }
        List<ConversationParticipant> members = ConversationParticipant.list("conversation.id", chatId);
        User other = findOtherParticipant(members, currentUserId)
            .map(p -> p.user)
            .orElseThrow(() -> new NotFoundException("Conversation partner not found."));

        if (!isUserBlockedBy(currentUserId, other.id)) {
            UserBlock block = new UserBlock();
            block.userId = currentUserId;
            block.blockedUserId = other.id;
            block.createdAt = Instant.now();
            block.persist();
        }
    }

    @Transactional
    public void unblockDirectChatUser(Long currentUserId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(currentUserId, chatId);
        if (myRow.conversation.isGroup) {
            throw new BadRequestException("Cannot unblock a group conversation.");
        }
        List<ConversationParticipant> members = ConversationParticipant.list("conversation.id", chatId);
        User other = findOtherParticipant(members, currentUserId)
            .map(p -> p.user)
            .orElseThrow(() -> new NotFoundException("Conversation partner not found."));

        UserBlock.delete("userId = ?1 and blockedUserId = ?2", currentUserId, other.id);
    }

    // =========================================================================
    // Real-time WebSocket helpers (Typing & Presence)
    // =========================================================================

    @Transactional
    public void handlePresenceChange(Long userId, PresenceStatus status, boolean onlyIfCurrentlyOffline) {
        User user = User.findById(userId);
        if (user == null) {
            return;
        }
        if (onlyIfCurrentlyOffline && user.presenceStatus != PresenceStatus.OFFLINE) {
            return;
        }
        user.presenceStatus = status;
        user.lastActiveAt = Instant.now();

        Set<Long> peerIds = findChatPeerIds(userId);
        if (!peerIds.isEmpty()) {
            realtimeEventBus.publishToUsers(
                peerIds,
                "PRESENCE_CHANGED",
                null,
                null,
                Map.of(
                    "userId", userId,
                    "status", toClientPresence(status),
                    "lastSeenAt", user.lastActiveAt
                )
            );
        }
    }

    public void broadcastTyping(Long senderId, Long chatId, boolean isTyping) {
        ConversationParticipant senderRow = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", chatId, senderId)
            .firstResult();
        if (senderRow == null) {
            return;
        }
        List<Long> otherIds = getParticipantUserIds(chatId).stream()
            .filter(id -> !id.equals(senderId))
            .toList();
        if (otherIds.isEmpty()) {
            return;
        }
        realtimeEventBus.publishToUsers(
            otherIds,
            isTyping ? "TYPING_START" : "TYPING_STOP",
            senderRow.conversation.lens,
            chatId,
            Map.of(
                "userId", senderId,
                "userName", senderRow.user.displayName(),
                "isTyping", isTyping
            )
        );
    }

    @Transactional
    public void relayCallSignal(
        Long senderId,
        Long chatId,
        String signalType,
        Long targetUserId,
        String mode,
        Object signalPayload
    ) {
        if (senderId == null || chatId == null || signalType == null) {
            return;
        }
        String normalizedType = signalType.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CALL_SIGNAL_TYPES.contains(normalizedType)) {
            return;
        }
        ConversationParticipant senderRow = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", chatId, senderId)
            .firstResult();
        if (senderRow == null) {
            return;
        }

        List<Long> recipientIds;
        if (targetUserId != null) {
            if (targetUserId.equals(senderId)) {
                return;
            }
            ConversationParticipant targetRow = ConversationParticipant
                .find("conversation.id = ?1 and user.id = ?2", chatId, targetUserId)
                .firstResult();
            if (targetRow == null || isBlockedBetween(senderId, targetUserId)) {
                return;
            }
            recipientIds = List.of(targetUserId);
        } else {
            recipientIds = getParticipantUserIds(chatId).stream()
                .filter(id -> !id.equals(senderId) && !isBlockedBetween(senderId, id))
                .toList();
        }

        if (recipientIds.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("senderId", senderId);
        payload.put("senderName", senderRow.user.displayName());
        if (targetUserId != null) {
            payload.put("targetUserId", targetUserId);
        }
        if (mode != null && !mode.isBlank()) {
            String normalizedMode = mode.trim().toLowerCase(Locale.ROOT);
            if ("voice".equals(normalizedMode) || "video".equals(normalizedMode)) {
                payload.put("mode", normalizedMode);
            }
        }
        if (signalPayload != null) {
            payload.put("signal", signalPayload);
        }

        realtimeEventBus.publishToUsers(
            recipientIds,
            normalizedType,
            senderRow.conversation.lens,
            chatId,
            payload
        );
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private ConversationParticipant requireParticipant(Long userId, Long chatId) {
        ConversationParticipant participant = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", chatId, userId)
            .firstResult();
        if (participant == null) {
            if (Conversation.findById(chatId) == null) {
                throw new NotFoundException("Conversation not found.");
            }
            throw new ForbiddenException("You are not a participant in this conversation.");
        }
        return participant;
    }

    private ConversationParticipant requireGroupAdmin(Long userId, Long chatId) {
        ConversationParticipant myRow = requireParticipant(userId, chatId);
        if (!myRow.conversation.isGroup) {
            throw new BadRequestException("This action is only available for group chats.");
        }
        if (myRow.role != ParticipantRole.ADMIN) {
            throw new ForbiddenException("Only group admins can perform this action.");
        }
        return myRow;
    }

    private boolean ensureParticipantRow(Conversation conversation, User user, ParticipantRole role) {
        ConversationParticipant existing = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", conversation.id, user.id)
            .firstResult();
        if (existing != null) {
            return false;
        }
        ConversationParticipant row = new ConversationParticipant();
        row.conversation = conversation;
        row.user = user;
        row.role = role;
        row.persist();
        return true;
    }

    private void createTextMessageInternal(Conversation conv, User sender, String text) {
        Message msg = new Message();
        msg.conversation = conv;
        msg.sender = sender;
        msg.type = ChatMessageType.TEXT;
        msg.body = text;
        msg.persist();

        conv.lastMessageId = msg.id;
        conv.lastMessageAt = msg.createdAt;

        ConversationParticipant senderRow = ConversationParticipant
            .find("conversation.id = ?1 and user.id = ?2", conv.id, sender.id)
            .firstResult();
        if (senderRow != null) {
            senderRow.lastReadMessageId = msg.id;
            senderRow.lastReadAt = msg.createdAt;
        }
    }

    private void notifyChatCreated(Conversation conv, Collection<Long> participantIds) {
        realtimeEventBus.publishToUsers(
            participantIds,
            "CHAT_CREATED",
            conv.lens,
            conv.id,
            Map.of("chatId", conv.id, "lens", conv.lens, "isGroup", conv.isGroup)
        );
    }

    private MessageAttachment persistAttachment(Message message, ChatDtos.AttachmentInput input, int sortOrder) {
        String url = blankToNull(input.url());
        String fileName = blankToNull(input.fileName());
        Long fileSize = input.fileSize();
        String mimeType = blankToNull(input.mimeType());
        ChatAttachmentKind kind = input.kind() != null ? ChatAttachmentKind.fromString(input.kind()) : null;

        String mediaAssetId = blankToNull(input.mediaAssetId());
        if (mediaAssetId != null) {
            MediaAsset asset = MediaAsset.findById(mediaAssetId);
            if (asset != null) {
                if (url == null) {
                    url = "/api/media/" + asset.id;
                }
                if (fileName == null) {
                    fileName = asset.originalFileName;
                }
                if (fileSize == null) {
                    fileSize = asset.fileSize;
                }
                if (mimeType == null) {
                    mimeType = asset.mimeType;
                }
                if (kind == null) {
                    kind = ChatAttachmentKind.fromString(asset.kind.name());
                }
            }
        }

        if (url == null) {
            throw new BadRequestException("Each attachment must include a valid url or mediaAssetId.");
        }
        if (kind == null) {
            kind = (mimeType != null && mimeType.startsWith("image/"))
                ? ChatAttachmentKind.IMAGE
                : (mimeType != null && mimeType.startsWith("audio/"))
                    ? ChatAttachmentKind.AUDIO
                    : ChatAttachmentKind.FILE;
        }

        MessageAttachment att = new MessageAttachment();
        att.message = message;
        att.mediaAssetId = mediaAssetId;
        att.url = truncate(url, 500);
        att.kind = kind;
        att.fileName = truncate(fileName, 255);
        att.fileSize = fileSize;
        att.mimeType = truncate(mimeType, 150);
        att.width = input.width();
        att.height = input.height();
        att.sortOrder = sortOrder;
        att.persist();
        return att;
    }

    private ChatAttachmentKind resolveAttachmentKind(ChatDtos.AttachmentInput input) {
        if (input.kind() != null && !input.kind().isBlank()) {
            return ChatAttachmentKind.fromString(input.kind());
        }
        if (input.mimeType() != null) {
            String mime = input.mimeType().toLowerCase(Locale.ROOT);
            if (mime.startsWith("image/")) {
                return ChatAttachmentKind.IMAGE;
            }
            if (mime.startsWith("audio/")) {
                return ChatAttachmentKind.AUDIO;
            }
        }
        return ChatAttachmentKind.FILE;
    }

    private ChatDtos.ChatListItemDto buildChatListItemDto(
        Long currentUserId,
        ConversationParticipant myRow,
        List<ConversationParticipant> members,
        Message lastMsg,
        List<MessageAttachment> lastAtts,
        Map<Long, Profile> partnerProfiles
    ) {
        Conversation conv = myRow.conversation;
        String name;
        String avatarUrl;
        String status = null;
        Long otherUserId = null;

        if (conv.isGroup) {
            name = conv.name != null ? conv.name : "Group Chat";
            avatarUrl = conv.avatarUrl;
        } else {
            Optional<ConversationParticipant> otherOpt = findOtherParticipant(members, currentUserId);
            if (otherOpt.isPresent()) {
                User other = otherOpt.get().user;
                otherUserId = other.id;
                name = other.displayName();
                avatarUrl = resolveEffectiveAvatar(other, partnerProfiles.get(other.id));
                status = toClientPresence(other.presenceStatus);
            } else {
                name = "Unknown User";
                avatarUrl = null;
            }
        }

        String previewText = null;
        String previewKind = "text";
        String lastSenderName = null;
        boolean isLastMine = false;
        String deliveryStatus = null;

        if (lastMsg != null) {
            MessagePreview preview = resolvePreview(lastMsg, lastAtts);
            previewText = preview.text();
            previewKind = preview.kind();
            isLastMine = lastMsg.sender.id.equals(currentUserId);
            if (conv.isGroup && !isLastMine) {
                String full = lastMsg.sender.displayName();
                lastSenderName = full.contains(" ") ? full.substring(0, full.indexOf(' ')) : full;
            }
            if (isLastMine) {
                boolean readBySomeone = members.stream()
                    .filter(p -> !p.user.id.equals(currentUserId) && p.lastReadMessageId != null)
                    .anyMatch(p -> p.lastReadMessageId >= lastMsg.id);
                deliveryStatus = readBySomeone ? "read" : "sent";
            }
        }

        int unread = countUnreadMessages(currentUserId, myRow);

        return new ChatDtos.ChatListItemDto(
            conv.id,
            conv.lens,
            name,
            previewText,
            previewKind,
            lastSenderName,
            lastMsg != null ? lastMsg.createdAt : conv.createdAt,
            unread,
            avatarUrl,
            conv.isGroup,
            status,
            myRow.isPinned,
            myRow.isMuted,
            isLastMine,
            deliveryStatus,
            otherUserId
        );
    }

    private int countUnreadMessages(Long currentUserId, ConversationParticipant myRow) {
        long afterId = myRow.lastReadMessageId != null ? myRow.lastReadMessageId : 0L;
        long count;
        if (myRow.clearedAt != null) {
            count = Message.count(
                "conversation.id = ?1 and sender.id != ?2 and isDeleted = false and id > ?3 and createdAt > ?4",
                myRow.conversation.id,
                currentUserId,
                afterId,
                myRow.clearedAt
            );
        } else {
            count = Message.count(
                "conversation.id = ?1 and sender.id != ?2 and isDeleted = false and id > ?3",
                myRow.conversation.id,
                currentUserId,
                afterId
            );
        }
        if (count == 0 && myRow.manualUnread) {
            return 1;
        }
        return (int) Math.min(Integer.MAX_VALUE, count);
    }

    private ChatDtos.ChatMessageDto toMessageDto(
        Message msg,
        Long viewerUserId,
        List<MessageAttachment> attachments,
        List<MessageReaction> reactions,
        Profile senderProfile,
        long maxOtherReadId
    ) {
        boolean isMine = msg.sender.id.equals(viewerUserId);
        String status = isMine
            ? (maxOtherReadId >= msg.id ? "read" : "sent")
            : "read";

        List<ChatDtos.ChatAttachmentDto> attachmentDtos = msg.isDeleted
            ? List.of()
            : attachments.stream()
                .map(a -> new ChatDtos.ChatAttachmentDto(
                    a.id,
                    a.mediaAssetId,
                    a.url,
                    a.kind.toClientValue(),
                    a.fileName,
                    a.fileSize,
                    a.mimeType,
                    a.width,
                    a.height
                ))
                .toList();

        ChatDtos.ChatAttachmentDto single = attachmentDtos.size() == 1 ? attachmentDtos.get(0) : null;

        return new ChatDtos.ChatMessageDto(
            msg.id,
            msg.conversation.id,
            msg.isDeleted ? "" : msg.body,
            isMine,
            msg.createdAt,
            status,
            msg.type.toClientValue(),
            msg.isDeleted ? Map.of() : groupReactions(reactions),
            single != null ? single.url() : null,
            attachmentDtos.isEmpty() ? null : attachmentDtos,
            single != null ? single.fileName() : null,
            single != null ? single.fileSize() : null,
            msg.audioDuration,
            decodeWaveform(msg.audioWaveform),
            msg.replyToId,
            msg.isEdited,
            msg.isDeleted,
            msg.sender.id,
            msg.sender.displayName(),
            resolveEffectiveAvatar(msg.sender, senderProfile)
        );
    }

    private ChatDtos.ChatProfileDetailsDto buildDirectProfileDetails(
        Long currentUserId,
        LensType lens,
        User otherUser,
        Profile otherProfile
    ) {
        if (otherUser == null) {
            return null;
        }
        boolean hideUniversity = lens == LensType.DATE && otherProfile != null && !otherProfile.showUniversity;

        List<String> tags = List.of();
        if (otherProfile != null) {
            tags = lens == LensType.PRO
                ? (otherProfile.skills != null ? List.copyOf(otherProfile.skills) : List.of())
                : (otherProfile.interests != null ? List.copyOf(otherProfile.interests) : List.of());
        }

        List<ProfileLinkDto> links = (otherProfile != null && otherProfile.links != null)
            ? otherProfile.links.stream().map(ProfileLinkDto::from).toList()
            : List.of();

        String organization = null;
        if (otherProfile != null && otherProfile.organization != null && !otherProfile.organization.isBlank()) {
            organization = otherProfile.organization;
        } else if (!hideUniversity) {
            organization = otherUser.university;
        }

        List<String> mutualGroups = findMutualGroupNames(currentUserId, otherUser.id, lens);

        return new ChatDtos.ChatProfileDetailsDto(
            otherUser.id,
            otherUser.username,
            otherProfile != null ? otherProfile.bio : null,
            otherProfile != null ? (otherProfile.role != null ? otherProfile.role : otherProfile.vibe) : null,
            organization,
            otherUser.city,
            otherUser.isVerifiedStudent(),
            tags,
            links,
            mutualGroups,
            otherProfile != null ? otherProfile.promptQuestion : null,
            otherProfile != null ? otherProfile.promptAnswer : null,
            null,
            null,
            null
        );
    }

    private List<String> findMutualGroupNames(Long userAId, Long userBId, LensType lens) {
        return Conversation.getEntityManager()
            .createQuery(
                "SELECT c.name FROM Conversation c " +
                "WHERE c.isGroup = true AND c.lens = :lens " +
                "AND EXISTS (SELECT 1 FROM ConversationParticipant p1 WHERE p1.conversation = c AND p1.user.id = :u1) " +
                "AND EXISTS (SELECT 1 FROM ConversationParticipant p2 WHERE p2.conversation = c AND p2.user.id = :u2) " +
                "ORDER BY c.name ASC",
                String.class
            )
            .setParameter("lens", lens)
            .setParameter("u1", userAId)
            .setParameter("u2", userBId)
            .getResultList();
    }

    private Set<Long> findChatPeerIds(Long userId) {
        List<Long> peers = ConversationParticipant.getEntityManager()
            .createQuery(
                "SELECT DISTINCT p2.user.id FROM ConversationParticipant p1 " +
                "JOIN ConversationParticipant p2 ON p1.conversation.id = p2.conversation.id " +
                "WHERE p1.user.id = :userId AND p2.user.id != :userId",
                Long.class
            )
            .setParameter("userId", userId)
            .getResultList();
        return new HashSet<>(peers);
    }

    private List<Long> getParticipantUserIds(Long conversationId) {
        return ConversationParticipant.getEntityManager()
            .createQuery(
                "SELECT p.user.id FROM ConversationParticipant p WHERE p.conversation.id = :convId",
                Long.class
            )
            .setParameter("convId", conversationId)
            .getResultList();
    }

    private Map<Long, Profile> loadLensProfiles(Set<Long> userIds, LensType lens) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<Profile> list = Profile.list("user.id in ?1 and profileType = ?2", userIds, lens);
        Map<Long, Profile> map = new HashMap<>();
        for (Profile p : list) {
            map.put(p.user.id, p);
        }
        return map;
    }

    private boolean isUserBlockedBy(Long blockerId, Long targetId) {
        return UserBlock.count("userId = ?1 and blockedUserId = ?2", blockerId, targetId) > 0;
    }

    private boolean isBlockedBetween(Long userAId, Long userBId) {
        return UserBlock.count(
            "(userId = ?1 and blockedUserId = ?2) or (userId = ?2 and blockedUserId = ?1)",
            userAId,
            userBId
        ) > 0;
    }

    private Set<Long> findAllBlockedRelatedUserIds(Long userId) {
        List<UserBlock> blocks = UserBlock.list("userId = ?1 or blockedUserId = ?1", userId);
        Set<Long> ids = new HashSet<>();
        for (UserBlock block : blocks) {
            if (!block.userId.equals(userId)) {
                ids.add(block.userId);
            }
            if (!block.blockedUserId.equals(userId)) {
                ids.add(block.blockedUserId);
            }
        }
        return ids;
    }

    private static Optional<ConversationParticipant> findOtherParticipant(
        List<ConversationParticipant> members,
        Long currentUserId
    ) {
        return members.stream().filter(m -> !m.user.id.equals(currentUserId)).findFirst();
    }

    private static String resolveEffectiveAvatar(User user, Profile lensProfile) {
        if (lensProfile != null && lensProfile.avatarOverrideUrl != null && !lensProfile.avatarOverrideUrl.isBlank()) {
            return lensProfile.avatarOverrideUrl;
        }
        return user != null ? user.avatarUrl : null;
    }

    private static String resolveContactSubtitle(LensType lens, Profile profile, User user) {
        return switch (lens) {
            case PRO -> {
                if (profile.role != null && !profile.role.isBlank()) {
                    yield profile.organization != null && !profile.organization.isBlank()
                        ? profile.role + " · " + profile.organization
                        : profile.role;
                }
                yield user.university;
            }
            case SOCIAL -> {
                if (profile.vibe != null && !profile.vibe.isBlank()) {
                    yield profile.vibe;
                }
                yield user.city;
            }
            case DATE -> {
                if (user.city != null && !user.city.isBlank()) {
                    yield user.city;
                }
                yield profile.showUniversity ? user.university : null;
            }
        };
    }

    private static Map<String, List<Long>> groupReactions(List<MessageReaction> reactions) {
        if (reactions == null || reactions.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Long>> map = new LinkedHashMap<>();
        for (MessageReaction r : reactions) {
            map.computeIfAbsent(r.emoji, ignored -> new ArrayList<>()).add(r.user.id);
        }
        return map;
    }

    private record MessagePreview(String text, String kind) {
    }

    private static MessagePreview resolvePreview(Message msg, List<MessageAttachment> atts) {
        if (msg.isDeleted) {
            return new MessagePreview("This message was deleted", "text");
        }
        String text = blankToNull(msg.body);
        if (msg.type == ChatMessageType.AUDIO) {
            int secs = msg.audioDuration != null ? Math.max(0, msg.audioDuration) : 0;
            String formatted = (secs / 60) + ":" + String.format("%02d", secs % 60);
            return new MessagePreview("Voice message (" + formatted + ")", "audio");
        }
        if (atts != null && !atts.isEmpty()) {
            long imgCount = atts.stream().filter(a -> a.kind == ChatAttachmentKind.IMAGE).count();
            boolean allImages = imgCount == atts.size();
            String kind = allImages ? "image" : "file";
            if (text != null) {
                return new MessagePreview(text, kind);
            }
            if (atts.size() == 1) {
                MessageAttachment first = atts.get(0);
                return new MessagePreview(
                    allImages ? "Photo" : (first.fileName != null ? first.fileName : "File attachment"),
                    kind
                );
            }
            return new MessagePreview(allImages ? atts.size() + " photos" : atts.size() + " files", kind);
        }
        return new MessagePreview(text != null ? text : "", "text");
    }

    private static String toClientPresence(PresenceStatus status) {
        return status != null ? status.name().toLowerCase(Locale.ROOT) : "offline";
    }

    private static String encodeWaveform(List<Integer> waveform) {
        if (waveform == null || waveform.isEmpty()) {
            return null;
        }
        return waveform.stream()
            .filter(Objects::nonNull)
            .limit(64)
            .map(v -> String.valueOf(Math.max(0, Math.min(100, v))))
            .collect(Collectors.joining(","));
    }

    private static List<Integer> decodeWaveform(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(s -> {
                try {
                    return Integer.parseInt(s);
                } catch (NumberFormatException ex) {
                    return null;
                }
            })
            .filter(Objects::nonNull)
            .toList();
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}