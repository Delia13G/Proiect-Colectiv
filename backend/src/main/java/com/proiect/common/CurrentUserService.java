package com.proiect.common;

import com.proiect.profile.User;
import io.quarkus.security.UnauthorizedException;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.jwt.JsonWebToken;

@RequestScoped
public class CurrentUserService {

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    JsonWebToken jwt;

    public Long requireCurrentUserId() {
        if (securityIdentity == null || securityIdentity.isAnonymous() || jwt == null || jwt.getName() == null) {
            throw new UnauthorizedException("Valid authentication token is required.");
        }

        Object rawClaim = jwt.getClaim("userId");
        if (rawClaim instanceof Number num) {
            return num.longValue();
        }
        if (rawClaim != null) {
            try {
                return Long.parseLong(rawClaim.toString());
            } catch (NumberFormatException ignored) {
                // fallback to email lookup below
            }
        }

        String email = jwt.getName().trim().toLowerCase();
        User user = User.find("email", email).firstResult();
        if (user == null) {
            throw new UnauthorizedException("Authenticated user account no longer exists.");
        }
        return user.id;
    }

    public User requireCurrentUser() {
        Long userId = requireCurrentUserId();
        User user = User.findById(userId);
        if (user == null) {
            throw new UnauthorizedException("Authenticated user account no longer exists.");
        }
        return user;
    }

    public boolean isVerifiedStudent() {
        Object claim = jwt != null ? jwt.getClaim("isStudent") : null;
        if (claim instanceof Boolean b) {
            return b;
        }
        return requireCurrentUser().isVerifiedStudent();
    }
}
