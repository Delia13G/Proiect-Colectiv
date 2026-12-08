package com.proiect.pro;

import com.proiect.common.CurrentUserService;
import com.proiect.common.PageResponse;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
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

@Path("/api/pro")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "PRO Lens")
public class ProResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ProService proService;

    // =========================================================
    // TALENT DISCOVERY
    // =========================================================

    @GET
    @Path("/talents")
    public PageResponse<TalentDto> getTalents(
        @QueryParam("q") String q,
        @QueryParam("domain") String domain,
        @QueryParam("skills") List<String> skills,
        @QueryParam("maxAge") Integer maxAge,
        @QueryParam("maxDistance") Integer maxDistance,
        @QueryParam("availableForInternship") Boolean availableForInternship,
        @QueryParam("onlyVerifiedStudents") Boolean onlyVerifiedStudents,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("size") @DefaultValue("20") int size
    ) {
        return proService.discoverTalents(
            currentUserService.requireCurrentUserId(),
            q,
            domain,
            skills,
            maxAge,
            maxDistance,
            availableForInternship,
            onlyVerifiedStudents,
            page,
            size
        );
    }

    // =========================================================
    // PRO CONNECTIONS & PITCHES
    // =========================================================

    @POST
    @Path("/connect")
    public Response sendConnection(ConnectRequest request) {
        ProConnectionDto created = proService.sendConnection(currentUserService.requireCurrentUserId(), request);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @GET
    @Path("/connections")
    public List<ProConnectionDto> listConnections(
        @QueryParam("type") @DefaultValue("incoming") String type
    ) {
        return proService.listConnections(currentUserService.requireCurrentUserId(), type);
    }

    @PUT
    @Path("/connections/{id}/accept")
    @Consumes(MediaType.WILDCARD)
    public ProConnectionDto acceptConnection(@PathParam("id") Long id) {
        return proService.acceptConnection(currentUserService.requireCurrentUserId(), id);
    }

    @PUT
    @Path("/connections/{id}/decline")
    @Consumes(MediaType.WILDCARD)
    public ProConnectionDto declineConnection(@PathParam("id") Long id) {
        return proService.declineConnection(currentUserService.requireCurrentUserId(), id);
    }

    // =========================================================
    // PROJECTS WORKSPACE
    // =========================================================

    @GET
    @Path("/projects")
    public List<ProProjectDto> listProjects() {
        return proService.listProjects(currentUserService.requireCurrentUserId());
    }

    @POST
    @Path("/projects")
    public Response createProject(CreateProjectRequest request) {
        ProProjectDto created = proService.createProject(currentUserService.requireCurrentUserId(), request);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @PUT
    @Path("/projects/{id}")
    public ProProjectDto updateProject(@PathParam("id") Long id, UpdateProjectRequest request) {
        return proService.updateProject(currentUserService.requireCurrentUserId(), id, request);
    }

    @DELETE
    @Path("/projects/{id}")
    public Response deleteProject(@PathParam("id") Long id) {
        proService.deleteProject(currentUserService.requireCurrentUserId(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/projects/{id}/members")
    public Response addProjectMember(@PathParam("id") Long projectId, AddProjectMemberRequest request) {
        ProProjectDto updated = proService.addProjectMember(currentUserService.requireCurrentUserId(), projectId, request);
        return Response.status(Response.Status.CREATED).entity(updated).build();
    }

    @DELETE
    @Path("/projects/{id}/members/{userId}")
    public Response removeProjectMember(@PathParam("id") Long projectId, @PathParam("userId") Long memberUserId) {
        proService.removeProjectMember(currentUserService.requireCurrentUserId(), projectId, memberUserId);
        return Response.noContent().build();
    }

    // =========================================================
    // OPPORTUNITIES & JOBS BOARD
    // =========================================================

    @GET
    @Path("/opportunities")
    public PageResponse<OpportunityDto> listOpportunities(
        @QueryParam("q") String q,
        @QueryParam("category") String category,
        @QueryParam("domain") String domain,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("size") @DefaultValue("20") int size
    ) {
        return proService.listOpportunities(
            currentUserService.requireCurrentUserId(),
            q,
            category,
            domain,
            page,
            size
        );
    }

    @POST
    @Path("/opportunities")
    public Response createOpportunity(CreateOpportunityRequest request) {
        OpportunityDto created = proService.createOpportunity(currentUserService.requireCurrentUserId(), request);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @PUT
    @Path("/opportunities/{id}")
    public OpportunityDto updateOpportunity(@PathParam("id") Long id, UpdateOpportunityRequest request) {
        return proService.updateOpportunity(currentUserService.requireCurrentUserId(), id, request);
    }

    @DELETE
    @Path("/opportunities/{id}")
    public Response deleteOpportunity(@PathParam("id") Long id) {
        proService.deleteOpportunity(currentUserService.requireCurrentUserId(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/opportunities/{id}/apply")
    public Response applyToOpportunity(@PathParam("id") Long id, ApplyOpportunityRequest request) {
        OpportunityApplicationDto app = proService.applyToOpportunity(
            currentUserService.requireCurrentUserId(),
            id,
            request
        );
        return Response.status(Response.Status.CREATED).entity(app).build();
    }

    @GET
    @Path("/opportunities/{id}/applications")
    public List<OpportunityApplicationDto> listApplications(@PathParam("id") Long id) {
        return proService.listApplications(currentUserService.requireCurrentUserId(), id);
    }

    @PUT
    @Path("/opportunities/{id}/applications/{applicationId}")
    public OpportunityApplicationDto updateApplicationStatus(
        @PathParam("id") Long opportunityId,
        @PathParam("applicationId") Long applicationId,
        UpdateApplicationStatusRequest request
    ) {
        return proService.updateApplicationStatus(
            currentUserService.requireCurrentUserId(),
            opportunityId,
            applicationId,
            request
        );
    }
}
