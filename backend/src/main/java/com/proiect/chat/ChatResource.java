package com.proiect.chat;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.proiect.common.CurrentUserService;
import com.proiect.common.LensType;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/chats")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Chat")
public class ChatResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ChatService chatService;

    @GET
    public List<ChatDtos.ChatListItemDto> listChats(@QueryParam("lens") @DefaultValue("PRO") String rawLens) {
        LensType lens = LensType.fromString(rawLens);
        return chatService.listChats(currentUserService.requireCurrentUserId(), lens);
    }

    @GET
    @Path("/contacts")
    public List<ChatDtos.ChatContactDto> listContacts(
        @QueryParam("lens") @DefaultValue("PRO") String rawLens,
        @QueryParam("q") String query,
        @QueryParam("limit") @DefaultValue("50") int limit
    ) {
        LensType lens = LensType.fromString(rawLens);
        return chatService.listContacts(currentUserService.requireCurrentUserId(), lens, query, limit);
    }

    @POST
    @Path("/direct")
    public Response createDirectChat(ChatDtos.CreateDirectChatRequest request) {
        ChatDtos.ChatDetailDto detail = chatService.createDirectChat(currentUserService.requireCurrentUserId(), request);
        return Response.status(Response.Status.CREATED).entity(detail).build();
    }

    @POST
    @Path("/groups")
    public Response createGroupChat(ChatDtos.CreateGroupChatRequest request) {
        ChatDtos.ChatDetailDto detail = chatService.createGroupChatFromApi(currentUserService.requireCurrentUserId(), request);
        return Response.status(Response.Status.CREATED).entity(detail).build();
    }

    @GET
    @Path("/{chatId}")
    public ChatDtos.ChatDetailDto getChatDetails(@PathParam("chatId") Long chatId) {
        return chatService.getChatDetails(currentUserService.requireCurrentUserId(), chatId);
    }

    @GET
    @Path("/{chatId}/messages")
    public List<ChatDtos.ChatMessageDto> getMessages(
        @PathParam("chatId") Long chatId,
        @QueryParam("beforeId") Long beforeId,
        @QueryParam("size") @DefaultValue("50") int size
    ) {
        return chatService.getMessages(currentUserService.requireCurrentUserId(), chatId, beforeId, size);
    }

    @POST
    @Path("/{chatId}/messages")
    public Response sendMessage(
        @PathParam("chatId") Long chatId,
        ChatDtos.SendMessageRequest request
    ) {
        ChatDtos.ChatMessageDto created = chatService.sendMessage(
            currentUserService.requireCurrentUserId(),
            chatId,
            request
        );
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @PATCH
    @Path("/{chatId}/messages/{messageId}")
    public ChatDtos.ChatMessageDto editMessage(
        @PathParam("chatId") Long chatId,
        @PathParam("messageId") Long messageId,
        ChatDtos.EditMessageRequest request
    ) {
        return chatService.editMessage(currentUserService.requireCurrentUserId(), chatId, messageId, request);
    }

    @DELETE
    @Path("/{chatId}/messages/{messageId}")
    public ChatDtos.ChatMessageDto deleteMessage(
        @PathParam("chatId") Long chatId,
        @PathParam("messageId") Long messageId
    ) {
        return chatService.deleteMessage(currentUserService.requireCurrentUserId(), chatId, messageId);
    }

    @POST
    @Path("/{chatId}/messages/{messageId}/reactions")
    public Map<String, List<Long>> toggleReaction(
        @PathParam("chatId") Long chatId,
        @PathParam("messageId") Long messageId,
        ChatDtos.ReactionRequest request
    ) {
        return chatService.toggleReaction(currentUserService.requireCurrentUserId(), chatId, messageId, request);
    }

    @GET
    @Path("/{chatId}/media")
    public List<ChatDtos.ChatMediaItemDto> getSharedMedia(@PathParam("chatId") Long chatId) {
        return chatService.getSharedMedia(currentUserService.requireCurrentUserId(), chatId);
    }

    @GET
    @Path("/{chatId}/files")
    public List<ChatDtos.ChatSharedFileItemDto> getSharedFiles(@PathParam("chatId") Long chatId) {
        return chatService.getSharedFiles(currentUserService.requireCurrentUserId(), chatId);
    }

    @POST
    @Path("/{chatId}/read")
    @Consumes(MediaType.WILDCARD)
    public Response markRead(@PathParam("chatId") Long chatId) {
        chatService.markChatRead(currentUserService.requireCurrentUserId(), chatId);
        return Response.noContent().build();
    }

    @PATCH
    @Path("/{chatId}/settings")
    public ChatDtos.ChatListItemDto updateSettings(
        @PathParam("chatId") Long chatId,
        ChatDtos.UpdateChatSettingsRequest request
    ) {
        return chatService.updateChatSettings(currentUserService.requireCurrentUserId(), chatId, request);
    }

    @POST
    @Path("/{chatId}/clear")
    @Consumes(MediaType.WILDCARD)
    public Response clearChat(@PathParam("chatId") Long chatId) {
        chatService.clearChat(currentUserService.requireCurrentUserId(), chatId);
        return Response.noContent().build();
    }

    @POST
    @Path("/{chatId}/members")
    public ChatDtos.ChatDetailDto addMember(
        @PathParam("chatId") Long chatId,
        ChatDtos.AddMemberRequest request
    ) {
        return chatService.addGroupMember(
            currentUserService.requireCurrentUserId(),
            chatId,
            request != null ? request.userId() : null
        );
    }

    @PATCH
    @Path("/{chatId}/members/{userId}/admin")
    @Consumes(MediaType.WILDCARD)
    public ChatDtos.ChatDetailDto toggleAdmin(
        @PathParam("chatId") Long chatId,
        @PathParam("userId") Long targetUserId,
        ChatDtos.ToggleAdminRequest request
    ) {
        return chatService.toggleGroupAdmin(
            currentUserService.requireCurrentUserId(),
            chatId,
            targetUserId,
            request != null ? request.admin() : null
        );
    }

    @DELETE
    @Path("/{chatId}/members/{userId}")
    public ChatDtos.ChatDetailDto removeMember(
        @PathParam("chatId") Long chatId,
        @PathParam("userId") Long targetUserId
    ) {
        return chatService.removeGroupMember(currentUserService.requireCurrentUserId(), chatId, targetUserId);
    }

    @POST
    @Path("/{chatId}/leave")
    @Consumes(MediaType.WILDCARD)
    public Response leaveGroup(@PathParam("chatId") Long chatId) {
        chatService.leaveGroup(currentUserService.requireCurrentUserId(), chatId);
        return Response.noContent().build();
    }

    @POST
    @Path("/{chatId}/block")
    @Consumes(MediaType.WILDCARD)
    public Response blockUser(@PathParam("chatId") Long chatId) {
        chatService.blockDirectChatUser(currentUserService.requireCurrentUserId(), chatId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{chatId}/block")
    @Consumes(MediaType.WILDCARD)
    public Response unblockUser(@PathParam("chatId") Long chatId) {
        chatService.unblockDirectChatUser(currentUserService.requireCurrentUserId(), chatId);
        return Response.noContent().build();
    }
}