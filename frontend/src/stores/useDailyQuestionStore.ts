import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { getApiErrorMessage } from '../services/api';
import {
  fetchDailyQuestion,
  getLocalDateKey,
  submitDailyQuestionAnswer,
} from '../services/dailyQuestionService';
import { normalizeLens, type AppLens } from '../utils/lensTheme';
import type { DailyQuestion, SubmitDailyAnswerPayload } from '../types/dailyQuestion';

const DISMISSED_STORAGE_PREFIX = 'cliq:daily-q:dismissed:';

const createLensRecord = <T>(initial: () => T): Record<AppLens, T> => ({
  PRO: initial(),
  SOCIAL: initial(),
  DATE: initial(),
});

export const useDailyQuestionStore = defineStore('dailyQuestion', () => {
  const userScope = ref<string>('guest');
  const questionsByLens = ref<Record<AppLens, DailyQuestion | null>>(
    createLensRecord(() => null)
  );
  const loadingByLens = ref<Record<AppLens, boolean>>(createLensRecord(() => false));
  const submittingByLens = ref<Record<AppLens, boolean>>(createLensRecord(() => false));
  const errorByLens = ref<Record<AppLens, string | null>>(createLensRecord(() => null));

  const isModalOpen = ref(false);
  const modalLens = ref<AppLens>('PRO');
  const dismissedToday = ref<Set<string>>(new Set());

  let autoOpenSeq = 0;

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

  const activeQuestion = computed<DailyQuestion | null>(
    () => questionsByLens.value[modalLens.value]
  );

  const isActiveLoading = computed<boolean>(() => loadingByLens.value[modalLens.value]);
  const isActiveSubmitting = computed<boolean>(() => submittingByLens.value[modalLens.value]);
  const activeError = computed<string | null>(() => errorByLens.value[modalLens.value]);

  const isAnsweredForLens = (lens: AppLens): boolean => {
    const q = questionsByLens.value[normalizeLens(lens)];
    return Boolean(q && q.date === getLocalDateKey() && q.userAnswer !== null);
  };

  const hasUnansweredForLens = (lens: AppLens): boolean => !isAnsweredForLens(lens);

  const setUserScope = (rawUserId: string | number | null | undefined): void => {
    const normalized =
      rawUserId !== null && rawUserId !== undefined && String(rawUserId).trim()
        ? String(rawUserId).trim()
        : 'guest';

    if (normalized === userScope.value) return;

    userScope.value = normalized;
    questionsByLens.value = createLensRecord(() => null);
    errorByLens.value = createLensRecord(() => null);
    dismissedToday.value = new Set();
    isModalOpen.value = false;
  };

  const ensureQuestionLoaded = async (
    rawLens: AppLens,
    force = false
  ): Promise<DailyQuestion | null> => {
    const lens = normalizeLens(rawLens);
    const existing = questionsByLens.value[lens];
    const today = getLocalDateKey();

    if (!force && existing && existing.date === today) {
      return existing;
    }

    if (loadingByLens.value[lens]) {
      return existing;
    }

    loadingByLens.value[lens] = true;
    errorByLens.value[lens] = null;

    try {
      const question = await fetchDailyQuestion(lens, userScope.value);
      questionsByLens.value[lens] = question;
      return question;
    } catch (error) {
      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not load today’s question. Please try again.'
      );
      return null;
    } finally {
      loadingByLens.value[lens] = false;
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

    if (isModalOpen.value || isDismissedToday(lens) || isAnsweredForLens(lens)) {
      return;
    }

    const question = await ensureQuestionLoaded(lens);
    if (seq !== autoOpenSeq || !question) return;

    if (question.userAnswer !== null || isDismissedToday(lens)) {
      return;
    }

    modalLens.value = lens;
    isModalOpen.value = true;
  };

  const submitAnswer = async (
    rawLens: AppLens,
    payload: SubmitDailyAnswerPayload
  ): Promise<boolean> => {
    const lens = normalizeLens(rawLens);
    const current = questionsByLens.value[lens];
    if (!current || submittingByLens.value[lens] || current.userAnswer !== null) {
      return false;
    }

    submittingByLens.value[lens] = true;
    errorByLens.value[lens] = null;

    try {
      const updated = await submitDailyQuestionAnswer(current, payload, userScope.value);
      questionsByLens.value[lens] = updated;
      markDismissedToday(lens);
      return true;
    } catch (error) {
      errorByLens.value[lens] = getApiErrorMessage(
        error,
        'Could not submit your answer. Please try again.'
      );
      return false;
    } finally {
      submittingByLens.value[lens] = false;
    }
  };

  const resetState = (): void => {
    autoOpenSeq += 1;
    isModalOpen.value = false;
    questionsByLens.value = createLensRecord(() => null);
    loadingByLens.value = createLensRecord(() => false);
    submittingByLens.value = createLensRecord(() => false);
    errorByLens.value = createLensRecord(() => null);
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
    activeError,
    isAnsweredForLens,
    hasUnansweredForLens,
    setUserScope,
    ensureQuestionLoaded,
    openModal,
    closeModal,
    maybeAutoOpen,
    submitAnswer,
    resetState,
  };
});