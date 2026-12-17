package com.proiect.profile;

public record ProfilePromptDto(
    Long id,
    String question,
    String answer,
    int sortOrder
) {
    public static ProfilePromptDto from(ProfilePrompt prompt) {
        return new ProfilePromptDto(
            prompt.id,
            prompt.question,
            prompt.answer,
            prompt.sortOrder
        );
    }
}