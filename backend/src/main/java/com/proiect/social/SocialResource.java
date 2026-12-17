package com.proiect.social;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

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

@Path("/api/social")
@Tag(name = "Social")
@Authenticated
@SecurityRequirement(name = "bearerAuth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SocialResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    SocialService socialService;

    @GET
    @Path("/explore")
    public Response explore(
        @QueryParam("q") String q,
        @QueryParam("minAge") Integer minAge,
        @QueryParam("maxAge") Integer maxAge,
        @QueryParam("maxDistanceKm") Double maxDistanceKm,
        @QueryParam("verifiedOnly") Boolean verifiedOnly,
        @QueryParam("onlineOnly") Boolean onlineOnly,
        @QueryParam("faculty") String faculty,
        @QueryParam("interest") String interest,
        @QueryParam("sortBy") String sortBy
    ) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<SocialService.SocialProfileDto> dtos = socialService.explore(
            currentUserId, q, minAge, maxAge, maxDistanceKm, verifiedOnly, onlineOnly, faculty, interest, sortBy
        );
        return Response.ok(dtos).build();
    }

    @GET
    @Path("/filters/metadata")
    public Response getMetadata() {
        SocialService.SocialMetadataDto metadata = socialService.getMetadata();
        return Response.ok(metadata).build();
    }

    @POST
    @Path("/waves/{targetUserId}")
    @Consumes(MediaType.WILDCARD)
    public Response waveUser(@PathParam("targetUserId") Long targetUserId) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.waveUser(currentUserId, targetUserId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/waves/{targetUserId}")
    @Consumes(MediaType.WILDCARD)
    public Response unwaveUser(@PathParam("targetUserId") Long targetUserId) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.unwaveUser(currentUserId, targetUserId);
        return Response.noContent().build();
    }

    @GET
    @Path("/waves")
    public Response getWaves() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<SocialService.SocialProfileDto> dtos = socialService.getWaves(currentUserId);
        return Response.ok(dtos).build();
    }

    @POST
    @Path("/bookmarks/{targetUserId}")
    @Consumes(MediaType.WILDCARD)
    public Response bookmarkUser(@PathParam("targetUserId") Long targetUserId) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.bookmarkUser(currentUserId, targetUserId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/bookmarks/{targetUserId}")
    @Consumes(MediaType.WILDCARD)
    public Response unbookmarkUser(@PathParam("targetUserId") Long targetUserId) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.unbookmarkUser(currentUserId, targetUserId);
        return Response.noContent().build();
    }

    @GET
    @Path("/bookmarks")
    public Response getBookmarks() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<SocialService.SocialProfileDto> dtos = socialService.getBookmarks(currentUserId);
        return Response.ok(dtos).build();
    }

    @GET
    @Path("/squads")
    public Response getSquads(
        @QueryParam("q") String q,
        @QueryParam("category") String category,
        @QueryParam("membership") String membership
    ) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        List<SocialService.SocialSquadDto> squads = socialService.getSquads(currentUserId, q, category, membership);
        return Response.ok(squads).build();
    }

    @POST
    @Path("/squads")
    public Response createSquad(SocialService.UpsertSquadRequest req) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        SocialService.SocialSquadDto squad = socialService.createSquad(currentUserId, req);
        return Response.status(Response.Status.CREATED).entity(squad).build();
    }

    @PUT
    @Path("/squads/{id}")
    public Response updateSquad(@PathParam("id") Long id, SocialService.UpsertSquadRequest req) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        SocialService.SocialSquadDto squad = socialService.updateSquad(currentUserId, id, req);
        return Response.ok(squad).build();
    }

    @DELETE
    @Path("/squads/{id}")
    @Consumes(MediaType.WILDCARD)
    public Response deleteSquad(@PathParam("id") Long id) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.deleteSquad(currentUserId, id);
        return Response.noContent().build();
    }

    @POST
    @Path("/squads/{id}/join")
    @Consumes(MediaType.WILDCARD)
    public Response joinSquad(@PathParam("id") Long id) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.joinSquad(currentUserId, id);
        return Response.noContent().build();
    }

    @POST
    @Path("/squads/{id}/leave")
    @Consumes(MediaType.WILDCARD)
    public Response leaveSquad(@PathParam("id") Long id) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        socialService.leaveSquad(currentUserId, id);
        return Response.noContent().build();
    }
}