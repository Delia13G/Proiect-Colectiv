package com.proiect.profile;

import com.proiect.common.CurrentUserService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/lenses")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Lenses")
public class LensResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    ProfileService profileService;

    @GET
    public List<LensDto> getLenses() {
        return profileService.getLensesForUser(currentUserService.requireCurrentUserId());
    }
}
