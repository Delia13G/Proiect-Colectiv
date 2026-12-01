package com.proiect.common;

import io.quarkus.security.ForbiddenException;
import io.quarkus.security.UnauthorizedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

@ApplicationScoped
public class GlobalExceptionMapper {

    private static final Logger LOG = Logger.getLogger(GlobalExceptionMapper.class);

    @ServerExceptionMapper
    public Response handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath() != null ? violation.getPropertyPath().toString() : "field";
            int lastDot = path.lastIndexOf('.');
            String field = lastDot >= 0 ? path.substring(lastDot + 1) : path;
            fieldErrors.put(field, violation.getMessage());
        }
        return jsonResponse(
            Response.Status.BAD_REQUEST.getStatusCode(),
            "VALIDATION_ERROR",
            "Request validation failed.",
            fieldErrors
        );
    }

    @ServerExceptionMapper
    public Response handleBadRequest(BadRequestException ex) {
        return jsonResponse(
            Response.Status.BAD_REQUEST.getStatusCode(),
            "BAD_REQUEST",
            ex.getMessage() != null ? ex.getMessage() : "Bad request.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleIllegalArgument(IllegalArgumentException ex) {
        return jsonResponse(
            Response.Status.BAD_REQUEST.getStatusCode(),
            "BAD_REQUEST",
            ex.getMessage() != null ? ex.getMessage() : "Invalid argument.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleUnauthorized(UnauthorizedException ex) {
        return jsonResponse(
            Response.Status.UNAUTHORIZED.getStatusCode(),
            "UNAUTHORIZED",
            ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Authentication required.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleQuarkusForbidden(ForbiddenException ex) {
        return jsonResponse(
            Response.Status.FORBIDDEN.getStatusCode(),
            "FORBIDDEN",
            ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Access denied.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleJaxRsForbidden(jakarta.ws.rs.ForbiddenException ex) {
        return jsonResponse(
            Response.Status.FORBIDDEN.getStatusCode(),
            "FORBIDDEN",
            ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Access denied.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleNotFound(NotFoundException ex) {
        return jsonResponse(
            Response.Status.NOT_FOUND.getStatusCode(),
            "NOT_FOUND",
            ex.getMessage() != null ? ex.getMessage() : "Resource not found.",
            Map.of()
        );
    }

    @ServerExceptionMapper
    public Response handleWebApplication(WebApplicationException ex) {
        Response existing = ex.getResponse();
        int status = existing != null ? existing.getStatus() : Response.Status.INTERNAL_SERVER_ERROR.getStatusCode();
        String message = ex.getMessage();
        if (existing != null && existing.hasEntity()) {
            Object entity = existing.getEntity();
            if (entity instanceof ErrorResponse) {
                return existing;
            }
            if (entity instanceof Map<?, ?> map && map.get("message") != null) {
                message = String.valueOf(map.get("message"));
            } else if (entity instanceof String str && !str.isBlank()) {
                message = str;
            }
        }
        String code = Response.Status.fromStatusCode(status) != null
            ? Response.Status.fromStatusCode(status).name()
            : "HTTP_" + status;
        return jsonResponse(status, code, message != null ? message : "Request failed.", Map.of());
    }

    @ServerExceptionMapper
    public Response handleUnexpected(Throwable ex) {
        LOG.error("Unhandled server exception", ex);
        return jsonResponse(
            Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
            "INTERNAL_SERVER_ERROR",
            "An unexpected internal error occurred.",
            Map.of()
        );
    }

    private Response jsonResponse(int status, String code, String message, Map<String, String> fieldErrors) {
        return Response.status(status)
            .type(MediaType.APPLICATION_JSON)
            .entity(ErrorResponse.of(status, code, message, fieldErrors))
            .build();
    }
}
