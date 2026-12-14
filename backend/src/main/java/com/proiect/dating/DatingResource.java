package com.proiect.dating;

import com.proiect.common.CurrentUserService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/dating")
@Tag(name = "Dating")
@Authenticated
@SecurityRequirement(name = "bearerAuth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class DatingResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    DatingService datingService;

    @GET
    @Path("/explore")
    public Response explore(
        @QueryParam("minAge") Integer minAge,
        @QueryParam("maxAge") Integer maxAge,
        @QueryParam("maxDistanceKm") Double maxDistanceKm,
        @QueryParam("verifiedStudentsOnly") Boolean verifiedStudentsOnly,
        @QueryParam("sameUniversityOnly") Boolean sameUniversityOnly,
        @QueryParam("interest") String interest
    ) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<DatingService.DatingProfileDto> dtos = datingService.explore(
            currentUserId, minAge, maxAge, maxDistanceKm, verifiedStudentsOnly, sameUniversityOnly, interest
        );
        return Response.ok(dtos).build();
    }

    @GET
    @Path("/discovery")
    public Response discovery(
        @QueryParam("minAge") Integer minAge,
        @QueryParam("maxAge") Integer maxAge,
        @QueryParam("maxDistanceKm") Double maxDistanceKm,
        @QueryParam("verifiedStudentsOnly") Boolean verifiedStudentsOnly,
        @QueryParam("sameUniversityOnly") Boolean sameUniversityOnly,
        @QueryParam("interest") String interest
    ) {
        return explore(minAge, maxAge, maxDistanceKm, verifiedStudentsOnly, sameUniversityOnly, interest);
    }

    @POST
    @Path("/swipe")
    public Response swipe(DatingService.SwipeRequest request) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        DatingService.SwipeResultDto result = datingService.swipe(currentUserId, request);
        return Response.ok(result).build();
    }

    @POST
    @Path("/swipes")
    public Response swipes(DatingService.SwipeRequest request) {
        return swipe(request);
    }

    @GET
    @Path("/matches")
    public Response getMatches() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<DatingService.DatingMatchDto> matches = datingService.getMatches(currentUserId);
        return Response.ok(matches).build();
    }

    @DELETE
    @Path("/matches/{matchId}")
    @Consumes(MediaType.WILDCARD)
    public Response unmatch(@PathParam("matchId") Long matchId) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        datingService.unmatch(currentUserId, matchId);
        return Response.noContent().build();
    }

    @GET
    @Path("/likes-received")
    public Response getLikesReceived() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<DatingService.DatingProfileDto> likes = datingService.getLikesReceived(currentUserId);
        return Response.ok(likes).build();
    }

    @GET
    @Path("/preferences")
    public Response getPreferences() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        DatingService.DatingPreferencesDto prefs = datingService.getPreferences(currentUserId);
        return Response.ok(prefs).build();
    }

    @PUT
    @Path("/preferences")
    public Response updatePreferences(DatingService.DatingPreferencesDto request) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        DatingService.DatingPreferencesDto prefs = datingService.updatePreferences(currentUserId, request);
        return Response.ok(prefs).build();
    }
}