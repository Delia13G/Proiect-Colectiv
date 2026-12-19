package com.proiect.auth;

import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import com.proiect.dating.DatingPreference;
import com.proiect.profile.Lens;
import com.proiect.profile.Profile;
import com.proiect.profile.User;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import io.quarkus.runtime.LaunchMode;
import io.smallrye.jwt.build.Jwt;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class AuthService {

    private static final Logger LOG = Logger.getLogger(AuthService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Duration STANDARD_TOKEN_TTL = Duration.ofHours(24);
    private static final Duration REMEMBER_ME_TOKEN_TTL = Duration.ofDays(14);
    private static final Duration PASSWORD_RESET_TTL = Duration.ofMinutes(30);

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern UPPERCASE_PATTERN = Pattern.compile("[A-Z]");
    private static final Pattern DIGIT_PATTERN = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL_CHAR_PATTERN = Pattern.compile("[^A-Za-z0-9]");

    private static final List<String> VALID_UNIVERSITY_DOMAINS = List.of(
        ".edu",
        ".edu.ro",
        ".ac.uk",
        ".ubbcluj.ro",
        ".utcluj.ro",
        ".umfcluj.ro"
    );

    @ConfigProperty(name = "mp.jwt.verify.issuer", defaultValue = "https://cliq.com/issuer")
    String jwtIssuer;

    @ConfigProperty(name = "app.frontend-url", defaultValue = "http://localhost:5173")
    String frontendUrl;

    @Inject
    Mailer mailer;

    public boolean isAcademicDomain(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String[] parts = email.trim().toLowerCase(Locale.ROOT).split("@");
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return false;
        }
        String domain = parts[1];
        return VALID_UNIVERSITY_DOMAINS.stream().anyMatch(domain::endsWith)
            || domain.contains(".edu")
            || domain.contains(".ac.")
            || domain.contains("stud")
            || domain.contains("univ")
            || domain.endsWith("ubbcluj.ro");
    }

    public String inferUniversity(String studentEmail) {
        if (studentEmail == null || studentEmail.isBlank()) {
            return null;
        }
        String domain = studentEmail.trim().toLowerCase(Locale.ROOT);
        int atIdx = domain.indexOf('@');
        if (atIdx >= 0) {
            domain = domain.substring(atIdx + 1);
        }
        if (domain.contains("ubbcluj")) {
            return "UBB";
        }
        if (domain.contains("utcluj")) {
            return "UTCN";
        }
        if (domain.contains("umfcluj")) {
            return "UMF";
        }
        return domain;
    }

    public void validatePasswordStrength(String password) {
        if (password == null || password.isEmpty()) {
            throw new BadRequestException("Password is required.");
        }
        if (password.length() < 8) {
            throw new BadRequestException("Password must be at least 8 characters long.");
        }
        if (!UPPERCASE_PATTERN.matcher(password).find()) {
            throw new BadRequestException("Password must contain at least one uppercase letter.");
        }
        if (!DIGIT_PATTERN.matcher(password).find()) {
            throw new BadRequestException("Password must contain at least one digit.");
        }
        if (!SPECIAL_CHAR_PATTERN.matcher(password).find()) {
            throw new BadRequestException("Password must contain at least one special character.");
        }
    }

    @Transactional
    public User registerUser(RegisterRequest request) {
        if (request == null) {
            throw new BadRequestException("Registration payload is required.");
        }
        return registerUser(
            request.username(),
            request.firstName(),
            request.lastName(),
            request.email(),
            request.studentEmail(),
            request.phone(),
            request.password()
        );
    }

    @Transactional
    public User registerUser(
        String username,
        String firstName,
        String lastName,
        String email,
        String studentEmail,
        String phone,
        String password
    ) {
        if (email == null || email.trim().isEmpty()) {
            throw new BadRequestException("Email is required.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new BadRequestException("Invalid email format.");
        }

        validatePasswordStrength(password);

        String resolvedUsername = (username != null && !username.trim().isEmpty())
            ? username.trim().toLowerCase(Locale.ROOT)
            : normalizedEmail.split("@")[0];

        if (User.count("email", normalizedEmail) > 0) {
            throw conflict("This email is already registered.");
        }

        if (User.count("username", resolvedUsername) > 0) {
            if (username == null || username.trim().isEmpty()) {
                resolvedUsername = resolvedUsername + "_" + System.currentTimeMillis();
            } else {
                throw conflict("This username is already taken.");
            }
        }

        String normalizedStudentEmail = null;
        if (studentEmail != null && !studentEmail.trim().isEmpty()) {
            normalizedStudentEmail = studentEmail.trim().toLowerCase(Locale.ROOT);
            if (!EMAIL_PATTERN.matcher(normalizedStudentEmail).matches() || !isAcademicDomain(normalizedStudentEmail)) {
                throw new BadRequestException(
                    "Academic email must belong to a recognized university domain (.edu, .ac.*, stud.*, ubbcluj.ro, etc.)."
                );
            }
            if (User.count("studentEmail", normalizedStudentEmail) > 0) {
                throw conflict("This academic email is already registered.");
            }
        }

        User newUser = new User();
        newUser.username = resolvedUsername;
        newUser.firstName = blankToNull(firstName);
        newUser.lastName = blankToNull(lastName);
        newUser.email = normalizedEmail;
        newUser.studentEmail = normalizedStudentEmail;
        newUser.university = inferUniversity(normalizedStudentEmail);
        newUser.phone = blankToNull(phone);
        newUser.passwordHash = BcryptUtil.bcryptHash(password);
        newUser.presenceStatus = PresenceStatus.OFFLINE;
        newUser.activeLens = LensType.SOCIAL;
        newUser.persist();

        // Atomically initialize all 3 canonical lens profiles (PRO, SOCIAL, DATE) + active Lens entries
        for (LensType lensType : LensType.values()) {
            Profile profile = new Profile();
            profile.user = newUser;
            profile.profileType = lensType;
            profile.persist();

            Lens lens = new Lens();
            lens.profile = profile;
            lens.lensType = lensType;
            lens.name = lensType.name();
            lens.active = true;
            lens.persist();
        }

        // Atomically initialize default DatingPreference record
        DatingPreference datingPreference = new DatingPreference();
        datingPreference.user = newUser;
        datingPreference.minAge = 18;
        datingPreference.maxAge = 30;
        datingPreference.maxDistanceKm = 50;
        datingPreference.verifiedStudentsOnly = false;
        datingPreference.sameUniversityOnly = false;
        datingPreference.isPaused = false;
        datingPreference.persist();

        return newUser;
    }

    @Transactional
    public Optional<LoginResponse> authenticate(String email, String password, boolean rememberMe) {
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            return Optional.empty();
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = User.find("email", normalizedEmail).firstResult();
        if (user == null || !BcryptUtil.matches(password, user.passwordHash)) {
            return Optional.empty();
        }

        user.presenceStatus = PresenceStatus.ONLINE;
        user.lastActiveAt = Instant.now();

        boolean isStudent = user.isVerifiedStudent();
        Duration ttl = rememberMe ? REMEMBER_ME_TOKEN_TTL : STANDARD_TOKEN_TTL;

        String token = Jwt.issuer(jwtIssuer)
            .upn(user.email)
            .groups("User")
            .claim("userId", user.id)
            .claim("isStudent", isStudent)
            .expiresIn(ttl)
            .sign();

        return Optional.of(new LoginResponse(token, isStudent, user.id, user.username, ttl.toSeconds()));
    }

    @Transactional
    public Optional<String> requestPasswordReset(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new BadRequestException("Email is required.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = User.find("email", normalizedEmail).firstResult();
        if (user == null) {
            return Optional.empty();
        }

        // Invalidate any previous unused reset tokens for this user
        Instant now = Instant.now();
        PasswordResetToken.update("usedAt = ?1 where user = ?2 and usedAt is null", now, user);

        byte[] rawBytes = new byte[32];
        SECURE_RANDOM.nextBytes(rawBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.user = user;
        resetToken.tokenHash = sha256Hex(rawToken);
        resetToken.expiresAt = now.plus(PASSWORD_RESET_TTL);
        resetToken.persist();

        LOG.infof("Password reset requested for userId=%d (token valid until %s)", user.id, resetToken.expiresAt);
        if (LaunchMode.current() == LaunchMode.DEVELOPMENT) {
            LOG.infof("[DEV ONLY] Password reset link for %s: %s/reset-password?token=%s",
                normalizedEmail, frontendUrl, rawToken);
        }
        sendPasswordResetEmail(user, rawToken);
        return Optional.of(rawToken);
    }

    private void sendPasswordResetEmail(User user, String rawToken) {
        String normalizedBase = frontendUrl != null ? frontendUrl.trim() : "http://localhost:5173";
        while (normalizedBase.endsWith("/")) {
            normalizedBase = normalizedBase.substring(0, normalizedBase.length() - 1);
        }
        String resetUrl = normalizedBase + "/reset-password?token=" + rawToken;
        String greetingName = (user.firstName != null && !user.firstName.isBlank()) ? user.firstName : user.username;
        String body = "Hi " + greetingName + ",\n\n"
            + "We received a request to reset your Cliq password.\n"
            + "Use the link below (valid for 30 minutes):\n"
            + resetUrl + "\n\n"
            + "Reset token: " + rawToken + "\n\n"
            + "If you did not request a password reset, you can safely ignore this email.\n";

        mailer.send(Mail.withText(user.email, "Cliq - Reset your password", body));
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("Reset token is required.");
        }
        validatePasswordStrength(newPassword);

        String hash = sha256Hex(rawToken.trim());
        PasswordResetToken resetToken = PasswordResetToken.find("tokenHash", hash).firstResult();
        Instant now = Instant.now();
        if (resetToken == null || !resetToken.isValidAt(now)) {
            throw new BadRequestException("Reset token is invalid or has expired.");
        }

        resetToken.user.passwordHash = BcryptUtil.bcryptHash(newPassword);
        resetToken.usedAt = now;
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new BadRequestException("Current password is required.");
        }
        User user = User.findById(userId);
        if (user == null) {
            throw new BadRequestException("User account not found.");
        }
        if (!BcryptUtil.matches(currentPassword, user.passwordHash)) {
            throw new BadRequestException("Current password is incorrect.");
        }
        validatePasswordStrength(newPassword);
        user.passwordHash = BcryptUtil.bcryptHash(newPassword);
    }

    @Transactional
    public void logout(Long userId) {
        User user = User.findById(userId);
        if (user != null) {
            user.presenceStatus = PresenceStatus.OFFLINE;
            user.lastActiveAt = Instant.now();
        }
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static WebApplicationException conflict(String message) {
        return new WebApplicationException(
            Response.status(Response.Status.CONFLICT)
                .entity(Map.of("message", message))
                .build()
        );
    }
}
