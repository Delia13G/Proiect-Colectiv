package com.proiect.chat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.proiect.common.LensType;
import com.proiect.profile.ProfileLinkDto;

/**
 * Contract DTOs and request payloads for the multi-lens Chat & Real-Time module.
 */
public final class ChatDtos {

    private ChatDtos() {
    }

    // ---------- Response DTOs ----------

    public record ChatListItemDto(
        Long id,
        LensType lens,
        String name,
        String message,
        String lastMessageKind,
        String lastMessageSenderName,
        Instant lastMessageAt,
        int unread,
        String avatarUrl,
        boolean isGroup,
        String status,
        boolean isPinned,
        boolean isMuted,
        boolean isLastMessageMine,
        String deliveryStatus,
        Long otherUserId
    ) {
    }

    public record ChatAttachmentDto(
        Long id,
        String mediaAssetId,
        String url,
        String kind,
        String fileName,
        Long fileSize,
        String mimeType,
        Integer width,
        Integer height
    ) {
    }

    public record ChatMessageDto(
        Long id,
        Long chatId,
        String text,
        boolean isMine,
        Instant timestamp,
        String status,
        String type,
        Map<String, List<Long>> reactions,
        String attachment,
        List<ChatAttachmentDto> attachments,
        String fileName,
        Long fileSize,
        Integer duration,
        List<Integer> waveform,
        Long replyToId,
        boolean isEdited,
        boolean isDeleted,
        Long senderId,
        String senderName,
        String senderAvatar
    ) {
    }

    public record ChatGroupMemberDto(
        Long id,
        String name,
        String username,
        String avatarUrl,
        String status,
        boolean isAdmin
    ) {
    }

    public record ChatGroupDto(
        Long id,
        String name,
        String avatarUrl,
        int membersCount,
        int onlineCount,
        List<ChatGroupMemberDto> members,
        boolean isMuted
    ) {
    }

    public record ChatProfileDetailsDto(
        Long userId,
        String username,
        String bio,
        String role,
        String organization,
        String location,
        boolean verified,
        List<String> tags,
        List<ProfileLinkDto> links,
        List<String> mutualGroups,
        String promptQuestion,
        String promptAnswer,
        String description,
        Instant createdAt,
        List<Long> adminIds
    ) {
    }

    public record ChatDetailDto(
        ChatListItemDto chat,
        boolean isBlocked,
        boolean blockedByOther,
        ChatProfileDetailsDto profile,
        ChatGroupDto group
    ) {
    }

    public record ChatContactDto(
        Long id,
        String name,
        String username,
        String avatarUrl,
        String role,
        String status,
        String badge
    ) {
    }

    public record ChatMediaItemDto(
        Long id,
        String src,
        String alt,
        String caption,
        String fileName,
        String senderName,
        Instant timestamp,
        Long messageId
    ) {
    }

    public record ChatSharedFileItemDto(
        Long id,
        String url,
        String fileName,
        Long fileSize,
        String mimeType,
        Instant timestamp,
        Long messageId
    ) {
    }

    public record RealtimeEventEnvelope(
        String eventType,
        LensType lens,
        Long chatId,
        Instant timestamp,
        Object payload
    ) {
    }

    // ---------- Request Payloads ----------

    public record CreateDirectChatRequest(
        LensType lens,
        Long targetUserId,
        String initialMessage
    ) {
    }

    public record CreateGroupChatRequest(
        LensType lens,
        String name,
        String description,
        String avatarUrl,
        List<Long> memberIds,
        String initialMessage
    ) {
    }

    public record AttachmentInput(
        String mediaAssetId,
        String url,
        String kind,
        String fileName,
        Long fileSize,
        String mimeType,
        Integer width,
        Integer height
    ) {
    }

    public record SendMessageRequest(
        String type,
        String text,
        Long replyToId,
        Integer duration,
        List<Integer> waveform,
        List<AttachmentInput> attachments
    ) {
    }

    public record EditMessageRequest(String text) {
    }

    public record ReactionRequest(String emoji) {
    }

    public record UpdateChatSettingsRequest(
        Boolean isPinned,
        Boolean isMuted,
        Boolean unread
    ) {
    }

    public record AddMemberRequest(Long userId) {
    }

    public record ToggleAdminRequest(Boolean admin) {
    }
}