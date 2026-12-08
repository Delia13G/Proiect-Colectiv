package com.proiect.auth;

import com.proiect.common.CurrentUserService;
import com.proiect.common.ErrorResponse;
import com.proiect.profile.User;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Authentication")
public class AuthResource {

    @Inject
    AuthService authService;

    @Inject
    CurrentUserService currentUserService;

    @POST
    @Path("/register")
    @PermitAll
    public Response register(RegisterRequest request) {
        if (request == null) {
            throw new BadRequestException("Registration payload is required.");
        }
        User created = authService.registerUser(request);
        return Response.status(Response.Status.CREATED)
            .entity(AuthMeResponse.from(created))
            .build();
    }

    @POST
    @Path("/login")
    @PermitAll
    public Response login(LoginRequest request) {
        if (request == null) {
            throw new BadRequestException("Login payload is required.");
        }
        boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());
        Optional<LoginResponse> result = authService.authenticate(request.email(), request.password(), rememberMe);
        if (result.isEmpty()) {
            return Response.status(Response.Status.UNAUTHORIZED)
                .entity(ErrorResponse.of(401, "INVALID_CREDENTIALS", "Invalid email or password."))
                .build();
        }
        return Response.ok(result.get()).build();
    }

    @GET
    @Path("/me")
    @Authenticated
    @SecurityRequirement(name = "bearerAuth")
    public AuthMeResponse me() {
        User currentUser = currentUserService.requireCurrentUser();
        return AuthMeResponse.from(currentUser);
    }

    @POST
    @Path("/forgot-password")
    @PermitAll
    public Response forgotPassword(ForgotPasswordRequest request) {
        if (request == null) {
            throw new BadRequestException("Email is required.");
        }
        authService.requestPasswordReset(request.email());
        return Response.ok(
            Map.of("message", "If an account with that email exists, a password reset link has been sent.")
        ).build();
    }

    @POST
    @Path("/reset-password")
    @PermitAll
    public Response resetPassword(ResetPasswordRequest request) {
        if (request == null) {
            throw new BadRequestException("Reset password payload is required.");
        }
        authService.resetPassword(request.token(), request.newPassword());
        return Response.ok(Map.of("message", "Password has been reset successfully.")).build();
    }

    @POST
    @Path("/change-password")
    @Authenticated
    @SecurityRequirement(name = "bearerAuth")
    public Response changePassword(ChangePasswordRequest request) {
        if (request == null) {
            throw new BadRequestException("Change password payload is required.");
        }
        Long currentUserId = currentUserService.requireCurrentUserId();
        authService.changePassword(currentUserId, request.currentPassword(), request.newPassword());
        return Response.ok(Map.of("message", "Password changed successfully.")).build();
    }

    @POST
    @Path("/logout")
    @Authenticated
    @Consumes(MediaType.WILDCARD)
    @SecurityRequirement(name = "bearerAuth")
    public Response logout() {
        Long currentUserId = currentUserService.requireCurrentUserId();
        authService.logout(currentUserId);
        return Response.ok(Map.of("message", "Logged out successfully.")).build();
    }
}
