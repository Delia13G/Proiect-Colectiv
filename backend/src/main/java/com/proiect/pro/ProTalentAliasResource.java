package com.proiect.pro;

import com.proiect.common.CurrentUserService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/**
 * Alias endpoint at {@code GET /api/profiles/talents} living inside {@code com.proiect.pro}
 * so {@code com.proiect.profile} remains 100% untouched.
 */
@Path("/api/profiles/talents")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "PRO Lens")
public class ProTalentAliasResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ProService proService;

    @GET
    public List<TalentDto> getTalentsFlat(
        @QueryParam("q") String q,
        @QueryParam("domain") String domain,
        @QueryParam("skills") List<String> skills,
        @QueryParam("maxAge") Integer maxAge,
        @QueryParam("maxDistance") Integer maxDistance,
        @QueryParam("availableForInternship") Boolean availableForInternship,
        @QueryParam("onlyVerifiedStudents") Boolean onlyVerifiedStudents,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("size") @DefaultValue("50") int size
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
        ).items();
    }
}
