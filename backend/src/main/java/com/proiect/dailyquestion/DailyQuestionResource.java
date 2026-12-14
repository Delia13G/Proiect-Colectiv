package com.proiect.dailyquestion;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import com.proiect.common.CurrentUserService;
import com.proiect.common.LensType;

import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/daily-questions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Daily Questions")
public class DailyQuestionResource {

    @Inject
    CurrentUserService currentUserService;

    @Inject
    DailyQuestionService dailyQuestionService;

    @GET
    @Path("/next")
    public Response getNext(@QueryParam("lens") @DefaultValue("PRO") String rawLens) {
        LensType lens = LensType.fromString(rawLens);
        Optional<DailyQuestionDtos.DailyQuestionDto> question =
            dailyQuestionService.getNextQuestion(currentUserService.requireCurrentUserId(), lens);
        if (question.isEmpty()) {
            return Response.noContent().build();
        }
        return Response.ok(question.get()).build();
    }

    @POST
    @Path("/skip")
    public Response skip(DailyQuestionDtos.SkipQuestionRequest request) {
        if (request == null) {
            throw new BadRequestException("Skip request payload is required.");
        }
        LensType lens = LensType.fromString(request.lens());
        Optional<DailyQuestionDtos.DailyQuestionDto> next = dailyQuestionService.skipQuestion(
            currentUserService.requireCurrentUserId(),
            lens,
            request.excludeQuestionId()
        );
        if (next.isEmpty()) {
            return Response.noContent().build();
        }
        return Response.ok(next.get()).build();
    }

    @POST
    @Path("/{questionId}/answer")
    public DailyQuestionDtos.DailyQuestionDto answer(
        @PathParam("questionId") String questionId,
        DailyQuestionDtos.SubmitAnswerRequest request
    ) {
        return dailyQuestionService.submitAnswer(
            currentUserService.requireCurrentUserId(),
            questionId,
            request
        );
    }

    @POST
    @Path("/{questionId}/answers/{answerId}/like")
    @Consumes(MediaType.WILDCARD)
    public DailyQuestionDtos.ToggleLikeResponse toggleLike(
        @PathParam("questionId") String questionId,
        @PathParam("answerId") String answerId
    ) {
        return dailyQuestionService.toggleAnswerLike(
            currentUserService.requireCurrentUserId(),
            questionId,
            answerId
        );
    }
}