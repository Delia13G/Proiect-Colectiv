package com.proiect.notification;

import com.proiect.common.CurrentUserService;
import com.proiect.common.LensType;
import com.proiect.common.PageResponse;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/notifications")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Notifications")
public class NotificationResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    NotificationService notificationService;

    @GET
    @Path("/unread")
    public UnreadCountsResponse getUnreadCounts() {
        return notificationService.getUnreadCounts(currentUserService.requireCurrentUserId());
    }

    @POST
    @Path("/mark-read/{lens}")
    @Consumes(MediaType.WILDCARD)
    public UnreadCountsResponse markLensRead(@PathParam("lens") String rawLens) {
        LensType lens = LensType.fromString(rawLens);
        return notificationService.markLensRead(currentUserService.requireCurrentUserId(), lens);
    }

    @GET
    public PageResponse<NotificationDto> listNotifications(
        @QueryParam("lens") String rawLens,
        @QueryParam("unreadOnly") Boolean unreadOnly,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("size") @DefaultValue("20") int size
    ) {
        LensType lens = (rawLens != null && !rawLens.isBlank()) ? LensType.fromString(rawLens) : null;
        return notificationService.listNotifications(
            currentUserService.requireCurrentUserId(),
            lens,
            unreadOnly,
            page,
            size
        );
    }

    @PUT
    @Path("/{id}/read")
    @Consumes(MediaType.WILDCARD)
    public NotificationDto markSingleRead(@PathParam("id") Long id) {
        return notificationService.markNotificationRead(currentUserService.requireCurrentUserId(), id);
    }
}
