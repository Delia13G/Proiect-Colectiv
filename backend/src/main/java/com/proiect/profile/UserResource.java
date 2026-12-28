package com.proiect.profile;

import com.proiect.common.CurrentUserService;
import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/users")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users")
public class UserResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ProfileService profileService;

    @GET
    @Path("/me")
    public UserDto getMe() {
        return profileService.getUserDto(currentUserService.requireCurrentUserId());
    }

    @PUT
    @Path("/me")
    public UserDto updateMe(UpdateUserRequest request) {
        return profileService.updateCurrentUser(currentUserService.requireCurrentUserId(), request);
    }

    @PUT
    @Path("/me/status")
    public UserDto updateMyStatus(UpdatePresenceStatusRequest request) {
        if (request == null) {
            throw new BadRequestException("presenceStatus payload is required.");
        }
        PresenceStatus status = PresenceStatus.fromString(request.presenceStatus());
        return profileService.updatePresenceStatus(currentUserService.requireCurrentUserId(), status);
    }

    @GET
    @Path("/{id}/profile/{lens}")
    public ProfileDto getUserProfileByLens(@PathParam("id") Long targetUserId, @PathParam("lens") String rawLens) {
        Long requesterId = currentUserService.requireCurrentUserId();
        LensType lensType = LensType.fromString(rawLens);
        return profileService.getPublicProfile(requesterId, targetUserId, lensType);
    }

    @GET
    @Path("/me/blocks")
    public List<BlockedUserDto> listBlockedUsers() {
        return profileService.listBlockedUsers(currentUserService.requireCurrentUserId());
    }

    @POST
    @Path("/blocks/{userId}")
    @Consumes(MediaType.WILDCARD)
    public Response blockUser(@PathParam("userId") Long targetUserId) {
        profileService.blockUser(currentUserService.requireCurrentUserId(), targetUserId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/blocks/{userId}")
    @Consumes(MediaType.WILDCARD)
    public Response unblockUser(@PathParam("userId") Long targetUserId) {
        profileService.unblockUser(currentUserService.requireCurrentUserId(), targetUserId);
        return Response.noContent().build();
    }
}
