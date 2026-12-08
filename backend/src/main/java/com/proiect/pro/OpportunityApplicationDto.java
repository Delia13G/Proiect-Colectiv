package com.proiect.pro;

import com.proiect.profile.User;
import java.time.Instant;

public record OpportunityApplicationDto(
    Long id,
    Long opportunityId,
    String opportunityTitle,
    Long applicantId,
    String applicantName,
    String applicantAvatar,
    boolean verifiedStudent,
    String message,
    String resumeMediaId,
    OpportunityApplicationStatus status,
    Instant createdAt,
    Instant updatedAt
) {
    public static OpportunityApplicationDto from(ProOpportunityApplication app) {
        User applicant = app.applicant;
        return new OpportunityApplicationDto(
            app.id,
            app.opportunity.id,
            app.opportunity.title,
            applicant.id,
            applicant.displayName(),
            applicant.avatarUrl,
            applicant.isVerifiedStudent(),
            app.message,
            app.resumeMediaId,
            app.status,
            app.createdAt,
            app.updatedAt
        );
    }
}
