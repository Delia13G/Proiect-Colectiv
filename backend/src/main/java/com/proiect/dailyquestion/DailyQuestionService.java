package com.proiect.dailyquestion;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import com.proiect.common.LensType;
import com.proiect.common.NotificationPublisher;
import com.proiect.dating.UserBlock;
import com.proiect.profile.Profile;
import com.proiect.profile.User;

import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

@ApplicationScoped
public class DailyQuestionService {

    private static final String TYPE_MULTIPLE_CHOICE = "multiple_choice";
    private static final String TYPE_OPEN_TEXT = "open_text";
    private static final int MAX_COMMUNITY_ANSWERS = 30;

    @Inject
    NotificationPublisher notificationPublisher;

    @Transactional
    public Optional<DailyQuestionDtos.DailyQuestionDto> getNextQuestion(Long currentUserId, LensType lens) {
        User user = requireUser(currentUserId);
        LocalDate today = LocalDate.now();

        List<DailyQuestion> pool = DailyQuestion.list("lens = ?1 and active = true", lens);
        if (pool.isEmpty()) {
            return Optional.empty();
        }

        Set<String> answeredIds = findAnsweredQuestionIds(currentUserId, lens);

        DailyQuestionAssignment assignment = DailyQuestionAssignment
            .find("user.id = ?1 and lens = ?2 and assignedDate = ?3", currentUserId, lens, today)
            .firstResult();

        if (assignment != null && assignment.question != null && assignment.question.active) {
            return Optional.of(buildQuestionDto(assignment.question, currentUserId, today, pool, answeredIds));
        }

        List<DailyQuestion> unanswered = pool.stream()
            .filter(q -> !answeredIds.contains(q.id))
            .toList();
        if (unanswered.isEmpty()) {
            return Optional.empty();
        }

        DailyQuestion picked = pickRandom(unanswered);
        upsertAssignment(user, lens, today, picked, assignment);
        return Optional.of(buildQuestionDto(picked, currentUserId, today, pool, answeredIds));
    }

    @Transactional
    public Optional<DailyQuestionDtos.DailyQuestionDto> skipQuestion(
        Long currentUserId,
        LensType lens,
        String excludeQuestionId
    ) {
        User user = requireUser(currentUserId);
        LocalDate today = LocalDate.now();

        List<DailyQuestion> pool = DailyQuestion.list("lens = ?1 and active = true", lens);
        if (pool.isEmpty()) {
            return Optional.empty();
        }

        Set<String> answeredIds = findAnsweredQuestionIds(currentUserId, lens);

        DailyQuestionAssignment assignment = DailyQuestionAssignment
            .find("user.id = ?1 and lens = ?2 and assignedDate = ?3", currentUserId, lens, today)
            .firstResult();

        if (assignment != null && answeredIds.contains(assignment.question.id)) {
            return Optional.of(buildQuestionDto(assignment.question, currentUserId, today, pool, answeredIds));
        }

        String normalizedExclude = excludeQuestionId != null ? excludeQuestionId.trim() : "";
        List<DailyQuestion> candidates = pool.stream()
            .filter(q -> !answeredIds.contains(q.id) && !q.id.equals(normalizedExclude))
            .toList();

        if (candidates.isEmpty()) {
            DailyQuestion fallback = pool.stream()
                .filter(q -> q.id.equals(normalizedExclude) && !answeredIds.contains(q.id))
                .findFirst()
                .orElse(null);
            if (fallback == null) {
                return Optional.empty();
            }
            upsertAssignment(user, lens, today, fallback, assignment);
            return Optional.of(buildQuestionDto(fallback, currentUserId, today, pool, answeredIds));
        }

        DailyQuestion picked = pickRandom(candidates);
        upsertAssignment(user, lens, today, picked, assignment);
        return Optional.of(buildQuestionDto(picked, currentUserId, today, pool, answeredIds));
    }

    @Transactional
    public DailyQuestionDtos.DailyQuestionDto submitAnswer(
        Long currentUserId,
        String questionId,
        DailyQuestionDtos.SubmitAnswerRequest request
    ) {
        if (request == null) {
            throw new BadRequestException("Answer payload is required.");
        }
        User user = requireUser(currentUserId);
        DailyQuestion question = DailyQuestion.findById(questionId);
        if (question == null || !question.active) {
            throw new NotFoundException("Daily question not found.");
        }

        if (DailyQuestionAnswer.count("question.id = ?1 and user.id = ?2", question.id, currentUserId) > 0) {
            throw new WebApplicationException(
                Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("message", "You have already answered this question."))
                    .build()
            );
        }

        DailyQuestionAnswer answer = new DailyQuestionAnswer();
        answer.question = question;
        answer.user = user;

        if (TYPE_MULTIPLE_CHOICE.equals(question.questionType)) {
            String optionId = request.optionId() != null ? request.optionId().trim() : "";
            if (optionId.isEmpty()) {
                throw new BadRequestException("optionId is required for multiple choice questions.");
            }
            DailyQuestionOption option = DailyQuestionOption
                .find("id = ?1 and question.id = ?2", optionId, question.id)
                .firstResult();
            if (option == null) {
                throw new BadRequestException("Selected option does not belong to this question.");
            }
            answer.optionId = option.id;
        } else {
            String text = request.text() != null ? request.text().trim() : "";
            if (text.length() < question.minLength) {
                throw new BadRequestException("Answer must be at least " + question.minLength + " characters long.");
            }
            if (text.length() > question.maxLength) {
                throw new BadRequestException("Answer cannot exceed " + question.maxLength + " characters.");
            }
            answer.answerText = text;
        }

        answer.persist();

        LocalDate today = LocalDate.now();
        DailyQuestionAssignment assignment = DailyQuestionAssignment
            .find("user.id = ?1 and lens = ?2 and assignedDate = ?3", currentUserId, question.lens, today)
            .firstResult();
        upsertAssignment(user, question.lens, today, question, assignment);

        List<DailyQuestion> pool = DailyQuestion.list("lens = ?1 and active = true", question.lens);
        Set<String> answeredIds = findAnsweredQuestionIds(currentUserId, question.lens);
        answeredIds.add(question.id);

        return buildQuestionDto(question, currentUserId, today, pool, answeredIds);
    }

    @Transactional
    public DailyQuestionDtos.ToggleLikeResponse toggleAnswerLike(
        Long currentUserId,
        String questionId,
        String rawAnswerId
    ) {
        Long answerId;
        try {
            answerId = Long.parseLong(rawAnswerId);
        } catch (NumberFormatException ex) {
            throw new NotFoundException("Community answer not found.");
        }

        User user = requireUser(currentUserId);
        DailyQuestionAnswer answer = DailyQuestionAnswer.findById(answerId);
        if (answer == null || !answer.question.id.equals(questionId)) {
            throw new NotFoundException("Community answer not found for this question.");
        }

        DailyQuestionAnswerLike existing = DailyQuestionAnswerLike
            .find("answer.id = ?1 and user.id = ?2", answerId, currentUserId)
            .firstResult();

        boolean likedByMe;
        if (existing != null) {
            existing.delete();
            likedByMe = false;
        } else {
            DailyQuestionAnswerLike like = new DailyQuestionAnswerLike();
            like.answer = answer;
            like.user = user;
            like.persist();
            likedByMe = true;

            if (!answer.user.id.equals(currentUserId)) {
                notificationPublisher.publish(
                    answer.user.id,
                    answer.question.lens,
                    "DAILY_QUESTION_LIKE",
                    "Someone liked your Daily Question answer",
                    user.displayName() + " liked your answer to \"" + answer.question.prompt + "\"",
                    answer.question.id
                );
            }
        }

        long likesCount = DailyQuestionAnswerLike.count("answer.id", answerId);
        return new DailyQuestionDtos.ToggleLikeResponse(String.valueOf(answerId), likedByMe, likesCount);
    }

    // ---------- Helpers ----------

    private DailyQuestionDtos.DailyQuestionDto buildQuestionDto(
        DailyQuestion question,
        Long currentUserId,
        LocalDate assignedDate,
        List<DailyQuestion> pool,
        Set<String> answeredIds
    ) {
        DailyQuestionAnswer myAnswer = DailyQuestionAnswer
            .find("question.id = ?1 and user.id = ?2", question.id, currentUserId)
            .firstResult();

        DailyQuestionDtos.UserAnswerDto userAnswerDto = myAnswer != null
            ? new DailyQuestionDtos.UserAnswerDto(myAnswer.optionId, myAnswer.answerText, myAnswer.answeredAt)
            : null;

        long otherUnansweredCount = pool.stream()
            .filter(q -> !q.id.equals(question.id) && !answeredIds.contains(q.id))
            .count();
        boolean canSkip = (myAnswer == null) && (otherUnansweredCount > 0);

        long totalResponses = DailyQuestionAnswer.count("question.id", question.id);

        if (TYPE_MULTIPLE_CHOICE.equals(question.questionType)) {
            List<DailyQuestionOption> options = DailyQuestionOption.list(
                "question.id",
                Sort.by("sortOrder").and("id"),
                question.id
            );

            Map<String, Long> votesByOption = new HashMap<>();
            List<Object[]> rows = DailyQuestionAnswer.getEntityManager()
                .createQuery(
                    "SELECT a.optionId, COUNT(a) FROM DailyQuestionAnswer a " +
                    "WHERE a.question.id = :qId AND a.optionId IS NOT NULL GROUP BY a.optionId",
                    Object[].class
                )
                .setParameter("qId", question.id)
                .getResultList();
            for (Object[] row : rows) {
                votesByOption.put((String) row[0], ((Number) row[1]).longValue());
            }

            List<DailyQuestionDtos.OptionDto> optionDtos = options.stream()
                .map(opt -> new DailyQuestionDtos.OptionDto(
                    opt.id,
                    opt.label,
                    votesByOption.getOrDefault(opt.id, 0L)
                ))
                .toList();

            return new DailyQuestionDtos.DailyQuestionDto(
                question.id,
                question.lens,
                assignedDate.toString(),
                question.questionType,
                question.prompt,
                question.subtitle,
                null,
                null,
                null,
                optionDtos,
                null,
                totalResponses,
                userAnswerDto,
                canSkip
            );
        }

        List<DailyQuestionDtos.CommunityAnswerDto> communityAnswers = myAnswer != null
            ? loadCommunityAnswers(question, currentUserId)
            : List.of();

        return new DailyQuestionDtos.DailyQuestionDto(
            question.id,
            question.lens,
            assignedDate.toString(),
            question.questionType,
            question.prompt,
            question.subtitle,
            question.placeholder,
            question.minLength,
            question.maxLength,
            null,
            communityAnswers,
            totalResponses,
            userAnswerDto,
            canSkip
        );
    }

    private List<DailyQuestionDtos.CommunityAnswerDto> loadCommunityAnswers(
        DailyQuestion question,
        Long currentUserId
    ) {
        List<DailyQuestionAnswer> answers = DailyQuestionAnswer
            .find(
                "question.id = ?1 and user.id != ?2 and answerText is not null",
                Sort.by("answeredAt").descending().and("id").descending(),
                question.id,
                currentUserId
            )
            .page(0, MAX_COMMUNITY_ANSWERS)
            .list();

        if (answers.isEmpty()) {
            return List.of();
        }

        Set<Long> blockedIds = findBlockedRelatedIds(currentUserId);
        List<DailyQuestionAnswer> visible = answers.stream()
            .filter(a -> !blockedIds.contains(a.user.id))
            .toList();
        if (visible.isEmpty()) {
            return List.of();
        }

        List<Long> answerIds = visible.stream().map(a -> a.id).toList();
        Set<Long> authorIds = visible.stream().map(a -> a.user.id).collect(Collectors.toSet());

        Map<Long, Long> likesCountByAnswer = new HashMap<>();
        List<Object[]> countRows = DailyQuestionAnswerLike.getEntityManager()
            .createQuery(
                "SELECT l.answer.id, COUNT(l) FROM DailyQuestionAnswerLike l " +
                "WHERE l.answer.id IN :ids GROUP BY l.answer.id",
                Object[].class
            )
            .setParameter("ids", answerIds)
            .getResultList();
        for (Object[] row : countRows) {
            likesCountByAnswer.put((Long) row[0], ((Number) row[1]).longValue());
        }

        Set<Long> likedByMeIds = new HashSet<>(
            DailyQuestionAnswerLike.getEntityManager()
                .createQuery(
                    "SELECT l.answer.id FROM DailyQuestionAnswerLike l " +
                    "WHERE l.user.id = :userId AND l.answer.id IN :ids",
                    Long.class
                )
                .setParameter("userId", currentUserId)
                .setParameter("ids", answerIds)
                .getResultList()
        );

        Map<Long, Profile> profilesByAuthor = new HashMap<>();
        List<Profile> profiles = Profile.list("user.id in ?1 and profileType = ?2", authorIds, question.lens);
        for (Profile p : profiles) {
            profilesByAuthor.put(p.user.id, p);
        }

        List<DailyQuestionDtos.CommunityAnswerDto> result = new ArrayList<>();
        for (DailyQuestionAnswer ans : visible) {
            User author = ans.user;
            Profile profile = profilesByAuthor.get(author.id);
            String avatar = (profile != null && profile.avatarOverrideUrl != null && !profile.avatarOverrideUrl.isBlank())
                ? profile.avatarOverrideUrl
                : author.avatarUrl;

            result.add(new DailyQuestionDtos.CommunityAnswerDto(
                String.valueOf(ans.id),
                String.valueOf(author.id),
                author.displayName(),
                buildAuthorMeta(question.lens, author, profile),
                avatar,
                ans.answerText,
                ans.answeredAt,
                likesCountByAnswer.getOrDefault(ans.id, 0L),
                likedByMeIds.contains(ans.id)
            ));
        }

        return result;
    }

    private String buildAuthorMeta(LensType lens, User author, Profile profile) {
        boolean hideUni = lens == LensType.DATE && profile != null && !profile.showUniversity;
        String uni = !hideUni && author.university != null && !author.university.isBlank()
            ? author.university
            : null;
        String roleOrFaculty = null;
        if (profile != null) {
            if (lens == LensType.PRO && profile.role != null && !profile.role.isBlank()) {
                roleOrFaculty = profile.role;
            } else if (profile.faculties != null && !profile.faculties.isEmpty()) {
                roleOrFaculty = profile.faculties.get(0);
            }
        }
        if (roleOrFaculty != null && uni != null) {
            return roleOrFaculty + " · " + uni;
        }
        if (roleOrFaculty != null) {
            return roleOrFaculty;
        }
        if (uni != null) {
            return uni;
        }
        return author.city;
    }

    private Set<String> findAnsweredQuestionIds(Long userId, LensType lens) {
        List<String> ids = DailyQuestionAnswer.getEntityManager()
            .createQuery(
                "SELECT a.question.id FROM DailyQuestionAnswer a " +
                "WHERE a.user.id = :userId AND a.question.lens = :lens",
                String.class
            )
            .setParameter("userId", userId)
            .setParameter("lens", lens)
            .getResultList();
        return new HashSet<>(ids);
    }

    private Set<Long> findBlockedRelatedIds(Long userId) {
        List<UserBlock> blocks = UserBlock.list("userId = ?1 or blockedUserId = ?1", userId);
        Set<Long> ids = new HashSet<>();
        for (UserBlock block : blocks) {
            if (!block.userId.equals(userId)) {
                ids.add(block.userId);
            }
            if (!block.blockedUserId.equals(userId)) {
                ids.add(block.blockedUserId);
            }
        }
        return ids;
    }

    private void upsertAssignment(
        User user,
        LensType lens,
        LocalDate date,
        DailyQuestion question,
        DailyQuestionAssignment existing
    ) {
        if (existing != null) {
            existing.question = question;
        } else {
            DailyQuestionAssignment created = new DailyQuestionAssignment();
            created.user = user;
            created.lens = lens;
            created.assignedDate = date;
            created.question = question;
            created.persist();
        }
    }

    private static DailyQuestion pickRandom(List<DailyQuestion> items) {
        int idx = ThreadLocalRandom.current().nextInt(items.size());
        return items.get(idx);
    }

    private static User requireUser(Long userId) {
        User user = User.findById(userId);
        if (user == null) {
            throw new NotFoundException("User not found.");
        }
        return user;
    }
}