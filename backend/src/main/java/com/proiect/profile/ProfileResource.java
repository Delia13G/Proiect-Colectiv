package com.proiect.profile;

import com.proiect.common.CurrentUserService;
import com.proiect.common.LensType;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/profiles")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Profiles")
public class ProfileResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ProfileService profileService;

    @GET
    @Path("/me")
    public List<ProfileDto> getMyProfiles() {
        return profileService.getProfilesForUser(currentUserService.requireCurrentUserId());
    }

    @GET
    @Path("/me/{lens}")
    public ProfileDto getMyProfileByLens(@PathParam("lens") String rawLens) {
        LensType lensType = LensType.fromString(rawLens);
        return profileService.getProfileForUserAndLens(currentUserService.requireCurrentUserId(), lensType);
    }

    @PUT
    @Path("/me/{lens}")
    public ProfileDto updateMyProfileByLens(@PathParam("lens") String rawLens, UpdateProfileRequest request) {
        LensType lensType = LensType.fromString(rawLens);
        return profileService.updateMyProfile(currentUserService.requireCurrentUserId(), lensType, request);
    }

    @PUT
    @Path("/active")
    public ProfileDto updateActiveSession(SessionStateRequest request) {
        if (request == null) {
            throw new BadRequestException("Session state payload is required.");
        }
        return profileService.updateSessionState(
            currentUserService.requireCurrentUserId(),
            request.profileId(),
            request.sessionState()
        );
    }

    @PUT
    @Path("/{id}/lenses")
    public List<LensDto> saveLensPreferences(@PathParam("id") Long profileId, LensPreferencesRequest request) {
        if (request == null) {
            throw new BadRequestException("Lens preferences payload is required.");
        }
        return profileService.saveLensPreferences(
            currentUserService.requireCurrentUserId(),
            profileId,
            request.lensNames()
        );
    }
}
