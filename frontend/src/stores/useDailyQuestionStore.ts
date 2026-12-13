import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { getApiErrorMessage, isApiError } from '../services/api';
import {
  fetchDailyQuestion,
  getLocalDateKey,
  skipDailyQuestion,
  submitDailyQuestionAnswer,
  toggleDailyCommunityAnswerLike,
} from '../services/dailyQuestionService';
import { normalizeLens, type AppLens } from '../utils/lensTheme';
import type { DailyQuestion, SubmitDailyAnswerPayload } from '../types/dailyQuestion';

export type DailyQuestionBadgeStatus = 'loading' | 'new' | 'done' | 'empty';

const STORAGE_PREFIX = 'cliq:daily-q:';
const DISMISSED_STORAGE_PREFIX = `${STORAGE_PREFIX}dismissed:`;
const DATE_SUFFIX_RE = /(\d{4}-\d{2}-\d{2})$/;

const createLensRecord = <T>(initial: () => T): Record<AppLens, T> => ({
  PRO: initial(),
  SOCIAL: initial(),
  DATE: initial(),
});

const hasBlockingOpenDialog = (): boolean => {
  if (typeof document === 'undefined') return false;
  return Boolean(document.querySelector('[role="dialog"][aria-modal="true"]'));
};

const pruneStaleDailyStorage = (todayKey: string): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    const keysToRemove: string[] = [];
    for (let i = 0; i < localStorage.length; i += 1) {
      const key = localStorage.key(i);
      if (!key || !key.startsWith(STORAGE_PREFIX)) continue;
      // Only remove dated keys (assigned & dismissed); keep answered history & likes per lens
      const match = DATE_SUFFIX_RE.exec(key);
      if (match && match[1] !== todayKey) {
        keysToRemove.push(key);
      }
    }
    for (const key of keysToRemove) {
      localStorage.removeItem(key);
    }
  } catch {
    // Ignore storage restrictions
  }
};

export const useDailyQuestionStore = defineStore('dailyQuestion', () => {
  const userScope = ref<string>('guest');
  const questionsByLens = ref<Record<AppLens, DailyQuestion | null>>(
    createLensRecord(() => null)
  );
  const loadedDateByLens = ref<Record<AppLens, string | null>>(
    createLensRecord(() => null)
  );
  const loadingByLens = ref<Record<AppLens, boolean>>(createLensRecord(() => false));
  const submittingByLens = ref<Record<AppLens, boolean>>(createLensRecord(() => false));
  const skippingByLens = ref<Record<AppLens, boolean>>(createLensRecord(() => false));
  const errorByLens = ref<Record<AppLens, string | null>>(createLensRecord(() => null));

  const draftsByQuestionId = ref<Record<string, string>>({});
  const likingAnswerIds = ref<Set<string>>(new Set());

  const isModalOpen = ref(false);
  const modalLens = ref<AppLens>('PRO');
  const dismissedToday = ref<Set<string>>(new Set());

  let autoOpenSeq = 0;
  let scopeSeq = 0;
  const lensRequestSeq: Record<AppLens, number> = { PRO: 0, SOCIAL: 0, DATE: 0 };

  pruneStaleDailyStorage(getLocalDateKey());

  const getDismissStorageKey = (lens: AppLens, dateKey: string): string =>
    `${DISMISSED_STORAGE_PREFIX}${userScope.value}:${lens}:${dateKey}`;

  const isDismissedToday = (lens: AppLens): boolean => {
    const dateKey = getLocalDateKey();
    const key = getDismissStorageKey(lens, dateKey);
    if (dismissedToday.value.has(key)) return true;

    if (typeof localStorage === 'undefined') return false;
    try {
      const exists = localStorage.getItem(key) === '1';
      if (exists) {
        const next = new Set(dismissedToday.value);
        next.add(key);
        dismissedToday.value = next;
      }
      return exists;
    } catch {
      return false;
    }
  };

  const markDismissedToday = (lens: AppLens): void => {
    const dateKey = getLocalDateKey();
    const key = getDismissStorageKey(lens, dateKey);
    const next = new Set(dismissedToday.value);
    next.add(key);
    dismissedToday.value = next;

    if (typeof localStorage !== 'undefined') {
      try {
        localStorage.setItem(key, '1');
      } catch {
        // Ignore storage restrictions
      }
    }
  };

  const activeQuestion = computed<DailyQuestion | null>(() => {
    const q = questionsByLens.value[modalLens.value];
    if (!q || q.date !== getLocalDateKey()) return null;
    return q;
  });

  const isActiveLoading = computed<boolean>(() => loadingByLens.value[modalLens.value]);
  const isActiveSubmitting = computed<boolean>(() => submittingByLens.value[modalLens.value]);
  const isActiveSkipping = computed<boolean>(() => skippingByLens.value[modalLens.value]);
  const activeError = computed<string | null>(() => errorByLens.value[modalLens.value]);

  const getStatusForLens = (rawLens: AppLens): DailyQuestionBadgeStatus => {
    const lens = normalizeLens(rawLens);
    const today = getLocalDateKey();

    if (loadingByLens.value[lens] && loadedDateByLens.value[lens] !== today) {
      return 'loading';
    }

    const q = questionsByLens.value[lens];
    if (!q || q.date !== today) {
      return 'empty';
    }

    return q.userAnswer !== null ? 'done' : 'new';
  };

  const isAnsweredForLens = (lens: AppLens): boolean => getStatusForLens(lens) === 'done';
  const hasUnansweredForLens = (lens: AppLens): boolean => getStatusForLens(lens) === 'new';

  const getDraft = (questionId: string): string => draftsByQuestionId.value[questionId] ?? '';

  const setDraft = (questionId: string, value: string): void => {
    draftsByQuestionId.value = {
      ...draftsByQuestionId.value,
      [questionId]: value,
    };
  };

  const clearDraft = (questionId: string): void => {
    if (!(questionId in draftsByQuestionId.value)) return;
    const { [questionId]: _removed, ...rest } = draftsByQuestionId.value;
    draftsByQuestionId.value = rest;
  };

  const isLikingAnswer = (answerId: string): boolean => likingAnswerIds.value.has(answerId);

  const setUserScope = (rawUserId: string | number | null | undefined): void => {
    const normalized =
      rawUserId !== null && rawUserId !== undefined && String(rawUserId).trim()
        ? String(rawUserId).trim()
        : 'guest';

    if (normalized === userScope.value) return;

    scopeSeq += 1;
    autoOpenSeq += 1;
    lensRequestSeq.PRO += 1;
    lensRequestSeq.SOCIAL += 1;
    lensRequestSeq.DATE += 1;

    userScope.value = normalized;
    questionsByLens.value = createLensRecord(() => null);
    loadedDateByLens.value = createLensRecord(() => null);
    loadingByLens.value = createLensRecord(() => false);
    submittingByLens.value = createLensRecord(() => false);
    skippingByLens.value = createLensRecord(() => false);
    errorByLens.value = createLensRecord(() => null);
    draftsByQuestionId.value = {};
    likingAnswerIds.value = new Set();
    dismissedToday.value = new Set();
    isModalOpen.value = false;
  };

  const ensureQuestionLoaded = async (
    rawLens: AppLens,
    force = false
  ): Promise<DailyQuestion | null> => {
    const lens = normalizeLens(rawLens);
    const today = getLocalDateKey();

    if (!force && loadedDateByLens.value[lens] === today) {
      const existing = questionsByLens.value[lens];
      return existing && existing.date === today ? existing : null;
    }

    if (!force && loadingByLens.value[lens]) {
      return questionsByLens.value[lens];
    }

    const reqSeq = ++lensRequestSeq[lens];
    const currentScopeSeq = scopeSeq;
    const activeUserScope = userScope.value;

    loadingByLens.value[lens] = true;
    errorByLens.value[lens] = null;

    try {
      const question = await fetchDailyQuestion(lens, activeUserScope);
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return null;
      }

      questionsByLens.value[lens] = question;
      loadedDateByLens.value[lens] = today;
      return question;
    } catch (error) {
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return null;
      }

      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not load a question for this lens. Please try again.'
      );
      return null;
    } finally {
      if (reqSeq === lensRequestSeq[lens] && currentScopeSeq === scopeSeq) {
        loadingByLens.value[lens] = false;
      }
    }
  };

  const openModal = (rawLens: AppLens): void => {
    const lens = normalizeLens(rawLens);
    autoOpenSeq += 1;
    modalLens.value = lens;
    isModalOpen.value = true;
    void ensureQuestionLoaded(lens);
  };

  const closeModal = (rememberDismissal = true): void => {
    const lens = modalLens.value;
    isModalOpen.value = false;
    if (rememberDismissal) {
      markDismissedToday(lens);
    }
  };

  const maybeAutoOpen = async (rawLens: AppLens): Promise<void> => {
    const lens = normalizeLens(rawLens);
    const seq = ++autoOpenSeq;
    const currentScopeSeq = scopeSeq;

    if (
      isModalOpen.value ||
      hasBlockingOpenDialog() ||
      isDismissedToday(lens) ||
      isAnsweredForLens(lens)
    ) {
      return;
    }

    const question = await ensureQuestionLoaded(lens);
    if (seq !== autoOpenSeq || currentScopeSeq !== scopeSeq || !question) return;

    if (
      isModalOpen.value ||
      hasBlockingOpenDialog() ||
      question.userAnswer !== null ||
      isDismissedToday(lens)
    ) {
      return;
    }

    modalLens.value = lens;
    isModalOpen.value = true;
  };

  const skipCurrentQuestion = async (rawLens: AppLens): Promise<boolean> => {
    const lens = normalizeLens(rawLens);
    const current = questionsByLens.value[lens];
    if (
      !current ||
      current.userAnswer !== null ||
      skippingByLens.value[lens] ||
      submittingByLens.value[lens]
    ) {
      return false;
    }

    const reqSeq = ++lensRequestSeq[lens];
    const currentScopeSeq = scopeSeq;
    const activeUserScope = userScope.value;

    skippingByLens.value[lens] = true;
    errorByLens.value[lens] = null;

    try {
      const nextQuestion = await skipDailyQuestion(lens, current.id, activeUserScope);
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return false;
      }

      questionsByLens.value[lens] = nextQuestion;
      loadedDateByLens.value[lens] = getLocalDateKey();
      return Boolean(nextQuestion);
    } catch (error) {
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return false;
      }

      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not load another question right now.'
      );
      return false;
    } finally {
      if (reqSeq === lensRequestSeq[lens] && currentScopeSeq === scopeSeq) {
        skippingByLens.value[lens] = false;
      }
    }
  };

  const submitAnswer = async (
    rawLens: AppLens,
    payload: SubmitDailyAnswerPayload
  ): Promise<boolean> => {
    const lens = normalizeLens(rawLens);
    const current = questionsByLens.value[lens];
    if (
      !current ||
      submittingByLens.value[lens] ||
      skippingByLens.value[lens] ||
      current.userAnswer !== null
    ) {
      return false;
    }

    const reqSeq = ++lensRequestSeq[lens];
    const currentScopeSeq = scopeSeq;
    const activeUserScope = userScope.value;

    submittingByLens.value[lens] = true;
    errorByLens.value[lens] = null;

    try {
      const updated = await submitDailyQuestionAnswer(current, payload, activeUserScope);
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return false;
      }

      questionsByLens.value[lens] = updated;
      loadedDateByLens.value[lens] = getLocalDateKey();
      clearDraft(current.id);
      markDismissedToday(lens);
      return true;
    } catch (error) {
      if (reqSeq !== lensRequestSeq[lens] || currentScopeSeq !== scopeSeq) {
        return false;
      }

      if (isApiError(error) && error.status === 409) {
        clearDraft(current.id);
        await ensureQuestionLoaded(lens, true);
        markDismissedToday(lens);
        return true;
      }

      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not submit your answer. Please try again.'
      );
      return false;
    } finally {
      if (reqSeq === lensRequestSeq[lens] && currentScopeSeq === scopeSeq) {
        submittingByLens.value[lens] = false;
      }
    }
  };

  const toggleCommunityAnswerLike = async (
    rawLens: AppLens,
    answerId: string
  ): Promise<void> => {
    const lens = normalizeLens(rawLens);
    const current = questionsByLens.value[lens];
    if (!current || !current.communityAnswers || likingAnswerIds.value.has(answerId)) {
      return;
    }

    const targetIndex = current.communityAnswers.findIndex((item) => item.id === answerId);
    if (targetIndex === -1) return;

    const existingAnswer = current.communityAnswers[targetIndex];
    if (!existingAnswer) return;

    const currentScopeSeq = scopeSeq;
    const questionId = current.id;
    const prevLiked = existingAnswer.likedByMe;
    const prevCount = existingAnswer.likesCount;

    const nextLiking = new Set(likingAnswerIds.value);
    nextLiking.add(answerId);
    likingAnswerIds.value = nextLiking;

    // Optimistic update
    const optimisticAnswers = [...current.communityAnswers];
    optimisticAnswers[targetIndex] = {
      ...existingAnswer,
      likedByMe: !prevLiked,
      likesCount: Math.max(0, prevCount + (prevLiked ? -1 : 1)),
    };
    questionsByLens.value[lens] = {
      ...current,
      communityAnswers: optimisticAnswers,
    };

    try {
      const serverResult = await toggleDailyCommunityAnswerLike(
        questionId,
        answerId,
        lens,
        userScope.value
      );
      if (currentScopeSeq !== scopeSeq) return;

      const latest = questionsByLens.value[lens];
      if (!latest || latest.id !== questionId || !latest.communityAnswers) return;

      questionsByLens.value[lens] = {
        ...latest,
        communityAnswers: latest.communityAnswers.map((item) =>
          item.id === answerId
            ? {
                ...item,
                likedByMe: serverResult.likedByMe,
                likesCount: serverResult.likesCount,
              }
            : item
        ),
      };
    } catch (error) {
      if (currentScopeSeq !== scopeSeq) return;

      const latest = questionsByLens.value[lens];
      if (latest && latest.id === questionId && latest.communityAnswers) {
        questionsByLens.value[lens] = {
          ...latest,
          communityAnswers: latest.communityAnswers.map((item) =>
            item.id === answerId
              ? { ...item, likedByMe: prevLiked, likesCount: prevCount }
              : item
          ),
        };
      }
      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not update like right now.'
      );
    } finally {
      if (currentScopeSeq === scopeSeq) {
        const cleared = new Set(likingAnswerIds.value);
        cleared.delete(answerId);
        likingAnswerIds.value = cleared;
      }
    }
  };

  const resetState = (): void => {
    scopeSeq += 1;
    autoOpenSeq += 1;
    lensRequestSeq.PRO += 1;
    lensRequestSeq.SOCIAL += 1;
    lensRequestSeq.DATE += 1;

    isModalOpen.value = false;
    questionsByLens.value = createLensRecord(() => null);
    loadedDateByLens.value = createLensRecord(() => null);
    loadingByLens.value = createLensRecord(() => false);
    submittingByLens.value = createLensRecord(() => false);
    skippingByLens.value = createLensRecord(() => false);
    errorByLens.value = createLensRecord(() => null);
    draftsByQuestionId.value = {};
    likingAnswerIds.value = new Set();
    dismissedToday.value = new Set();
    userScope.value = 'guest';
  };

  return {
    userScope,
    questionsByLens,
    isModalOpen,
    modalLens,
    activeQuestion,
    isActiveLoading,
    isActiveSubmitting,
    isActiveSkipping,
    activeError,
    getStatusForLens,
    isAnsweredForLens,
    hasUnansweredForLens,
    getDraft,
    setDraft,
    clearDraft,
    isLikingAnswer,
    setUserScope,
    ensureQuestionLoaded,
    openModal,
    closeModal,
    maybeAutoOpen,
    skipCurrentQuestion,
    submitAnswer,
    toggleCommunityAnswerLike,
    resetState,
  };
});