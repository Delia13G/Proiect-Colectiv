package com.proiect.dailyquestion;

import java.time.Instant;
import java.util.List;

import com.proiect.common.LensType;

public final class DailyQuestionDtos {

    private DailyQuestionDtos() {
    }

    public record OptionDto(
        String id,
        String label,
        long votesCount
    ) {
    }

    public record UserAnswerDto(
        String optionId,
        String text,
        Instant answeredAt
    ) {
    }

    public record CommunityAnswerDto(
        String id,
        String authorId,
        String authorName,
        String authorMeta,
        String authorAvatarUrl,
        String text,
        Instant createdAt,
        long likesCount,
        boolean likedByMe
    ) {
    }

    public record DailyQuestionDto(
        String id,
        LensType lens,
        String date,
        String type,
        String prompt,
        String subtitle,
        String placeholder,
        Integer minLength,
        Integer maxLength,
        List<OptionDto> options,
        List<CommunityAnswerDto> communityAnswers,
        long totalResponses,
        UserAnswerDto userAnswer,
        boolean canSkip
    ) {
    }

    public record SkipQuestionRequest(
        String lens,
        String excludeQuestionId
    ) {
    }

    public record SubmitAnswerRequest(
        String optionId,
        String text
    ) {
    }

    public record ToggleLikeResponse(
        String answerId,
        boolean likedByMe,
        long likesCount
    ) {
    }
}