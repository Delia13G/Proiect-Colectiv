package com.proiect.media;

import com.proiect.common.CurrentUserService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path("/api/media")
@Tag(name = "Media")
public class MediaResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    MediaService mediaService;

    @POST
    @Path("/upload")
    @Authenticated
    @SecurityRequirement(name = "bearerAuth")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    public Response upload(@RestForm("file") FileUpload file) {
        Long ownerId = currentUserService.requireCurrentUserId();
        MediaAssetDto dto = mediaService.upload(ownerId, file);
        return Response.status(Response.Status.CREATED).entity(dto).build();
    }

    @GET
    @Path("/{id}")
    @PermitAll
    public Response download(@PathParam("id") String id) {
        MediaService.MediaContent content = mediaService.getMediaContent(id);
        MediaAsset asset = content.asset();
        String dispositionType = asset.kind == MediaKind.FILE ? "attachment" : "inline";
        return Response.ok(content.filePath().toFile())
            .type(asset.mimeType)
            .header("Content-Disposition", dispositionType + "; filename=\"" + asset.originalFileName + "\"")
            .header("Cache-Control", "public, max-age=86400")
            .build();
    }

    @DELETE
    @Path("/{id}")
    @Authenticated
    @SecurityRequirement(name = "bearerAuth")
    public Response delete(@PathParam("id") String id) {
        Long currentUserId = currentUserService.requireCurrentUserId();
        mediaService.delete(currentUserId, id);
        return Response.noContent().build();
    }
}
