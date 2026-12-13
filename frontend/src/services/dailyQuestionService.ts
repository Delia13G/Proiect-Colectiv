import api from './api';
import { normalizeLens, type AppLens } from '../utils/lensTheme';
import type {
  DailyQuestion,
  DailyQuestionUserAnswer,
  SubmitDailyAnswerPayload,
} from '../types/dailyQuestion';

const USE_MOCK = import.meta.env.VITE_USE_DAILY_QUESTION_MOCK !== 'false';
const MOCK_ANSWERS_STORAGE_PREFIX = 'cliq:daily-q:mock-answer:';

export const getLocalDateKey = (): string => {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
};

const getMockStorageKey = (userScope: string, lens: AppLens, dateKey: string): string =>
  `${MOCK_ANSWERS_STORAGE_PREFIX}${userScope}:${lens}:${dateKey}`;

const readMockAnswer = (
  userScope: string,
  lens: AppLens,
  dateKey: string
): DailyQuestionUserAnswer | null => {
  if (typeof localStorage === 'undefined') return null;
  try {
    const raw = localStorage.getItem(getMockStorageKey(userScope, lens, dateKey));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as DailyQuestionUserAnswer;
    return parsed && typeof parsed.answeredAt === 'string' ? parsed : null;
  } catch {
    return null;
  }
};

const writeMockAnswer = (
  userScope: string,
  lens: AppLens,
  dateKey: string,
  answer: DailyQuestionUserAnswer
): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    localStorage.setItem(getMockStorageKey(userScope, lens, dateKey), JSON.stringify(answer));
  } catch {
    // Ignore storage quota / privacy mode errors
  }
};

const buildMockQuestion = (
  lens: AppLens,
  dateKey: string,
  savedAnswer: DailyQuestionUserAnswer | null
): DailyQuestion => {
  if (lens === 'PRO') {
    const baseOptions = [
      { id: 'pro-opt-1', label: 'Architecture & database design first', votesCount: 34 },
      { id: 'pro-opt-2', label: 'Quick clickable prototype to validate', votesCount: 51 },
      { id: 'pro-opt-3', label: 'Split tasks clearly & set Git workflow', votesCount: 28 },
      { id: 'pro-opt-4', label: 'Research existing libs & benchmarks', votesCount: 19 },
    ];
    const options = baseOptions.map((opt) => ({
      ...opt,
      votesCount: savedAnswer?.optionId === opt.id ? opt.votesCount + 1 : opt.votesCount,
    }));
    const totalResponses = options.reduce((sum, opt) => sum + opt.votesCount, 0);

    return {
      id: `daily-pro-${dateKey}`,
      lens: 'PRO',
      date: dateKey,
      type: 'multiple_choice',
      prompt: 'How do you usually kick off a new team project?',
      subtitle: 'See how other students approach day one of a build.',
      options,
      totalResponses,
      userAnswer: savedAnswer,
    };
  }

  if (lens === 'SOCIAL') {
    return {
      id: `daily-social-${dateKey}`,
      lens: 'SOCIAL',
      date: dateKey,
      type: 'open_text',
      prompt: 'What is one underrated spot in town every student should check out?',
      subtitle: 'A cozy café, study corner, park bench, or late-night food spot.',
      placeholder: 'Share your go-to spot and why it is worth visiting...',
      maxLength: 240,
      totalResponses: savedAnswer ? 43 : 42,
      userAnswer: savedAnswer,
    };
  }

  const baseDateOptions = [
    { id: 'date-opt-1', label: 'Specialty coffee & a long walk', votesCount: 62 },
    { id: 'date-opt-2', label: 'Board games or bowling night', votesCount: 39 },
    { id: 'date-opt-3', label: 'Street food market & live music', votesCount: 47 },
    { id: 'date-opt-4', label: 'Spontaneous bookstore + dessert', votesCount: 25 },
  ];
  const dateOptions = baseDateOptions.map((opt) => ({
    ...opt,
    votesCount: savedAnswer?.optionId === opt.id ? opt.votesCount + 1 : opt.votesCount,
  }));
  const totalDateResponses = dateOptions.reduce((sum, opt) => sum + opt.votesCount, 0);

  return {
    id: `daily-date-${dateKey}`,
    lens: 'DATE',
    date: dateKey,
    type: 'multiple_choice',
    prompt: 'What is your ideal low-pressure first date?',
    subtitle: 'Your vibe helps spark better icebreakers.',
    options: dateOptions,
    totalResponses: totalDateResponses,
    userAnswer: savedAnswer,
  };
};

export const fetchDailyQuestion = async (
  rawLens: AppLens | string,
  userScope = 'guest'
): Promise<DailyQuestion> => {
  const lens = normalizeLens(rawLens);

  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 260));
    const dateKey = getLocalDateKey();
    const saved = readMockAnswer(userScope, lens, dateKey);
    return buildMockQuestion(lens, dateKey, saved);
  }

  const { data } = await api.get<DailyQuestion>('/api/daily-questions/today', {
    params: { lens },
  });
  return data;
};

export const submitDailyQuestionAnswer = async (
  question: DailyQuestion,
  payload: SubmitDailyAnswerPayload,
  userScope = 'guest'
): Promise<DailyQuestion> => {
  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 300));
    const answer: DailyQuestionUserAnswer = {
      ...(payload.optionId ? { optionId: payload.optionId } : {}),
      ...(payload.text ? { text: payload.text.trim() } : {}),
      answeredAt: new Date().toISOString(),
    };
    writeMockAnswer(userScope, question.lens, question.date, answer);
    return buildMockQuestion(question.lens, question.date, answer);
  }

  const { data } = await api.post<DailyQuestion>(
    `/api/daily-questions/${encodeURIComponent(question.id)}/answer`,
    payload
  );
  return data;
};