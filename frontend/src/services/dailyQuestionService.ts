import api, { isApiError } from './api';
import { normalizeLens, type AppLens } from '../utils/lensTheme';
import type {
  DailyQuestion,
  DailyQuestionCommunityAnswer,
  DailyQuestionOption,
  DailyQuestionType,
  DailyQuestionUserAnswer,
  SubmitDailyAnswerPayload,
  ToggleDailyAnswerLikeResponse,
} from '../types/dailyQuestion';

const USE_MOCK = import.meta.env.VITE_USE_DAILY_QUESTION_MOCK !== 'false';
const ASSIGNED_STORAGE_PREFIX = 'cliq:daily-q:assigned:';
const ANSWERED_STORAGE_PREFIX = 'cliq:daily-q:answered:';
const LIKES_STORAGE_PREFIX = 'cliq:daily-q:likes:';

interface MockCommunityAnswerTemplate {
  id: string;
  authorId: string;
  authorName: string;
  authorMeta?: string;
  authorAvatarUrl?: string | null;
  text: string;
  minutesAgo: number;
  baseLikesCount: number;
}

interface MockQuestionTemplate {
  id: string;
  type: DailyQuestionType;
  prompt: string;
  subtitle?: string;
  placeholder?: string;
  minLength?: number;
  maxLength?: number;
  options?: DailyQuestionOption[];
  communityAnswers?: MockCommunityAnswerTemplate[];
  baseResponses?: number;
}

const QUESTION_POOLS: Readonly<Record<AppLens, readonly MockQuestionTemplate[]>> = {
  PRO: [
    {
      id: 'pro-q-1',
      type: 'multiple_choice',
      prompt: 'How do you usually kick off a new team project?',
      subtitle: 'See how other students approach day one of a build.',
      options: [
        { id: 'pro-1-a', label: 'Architecture & database schema first', votesCount: 34 },
        { id: 'pro-1-b', label: 'Quick clickable prototype to validate', votesCount: 51 },
        { id: 'pro-1-c', label: 'Split tasks & lock down Git workflow', votesCount: 28 },
        { id: 'pro-1-d', label: 'Research libraries & benchmarks first', votesCount: 19 },
      ],
    },
    {
      id: 'pro-q-2',
      type: 'open_text',
      prompt: 'What is one dev tool or shortcut you wish you had learned earlier?',
      subtitle: 'IDE trick, CLI command, browser extension, or debugging habit.',
      placeholder: 'Share the tool or shortcut that saves you the most time...',
      minLength: 3,
      maxLength: 220,
      baseResponses: 37,
      communityAnswers: [
        {
          id: 'pro-ans-2-1',
          authorId: 'pro-u-101',
          authorName: 'Vlad M.',
          authorMeta: 'CS · Year 3',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=11',
          text: 'git bisect + interactive rebase. Saved me hours during our team sprint last week.',
          minutesAgo: 28,
          baseLikesCount: 14,
        },
        {
          id: 'pro-ans-2-2',
          authorId: 'pro-u-102',
          authorName: 'Teodora P.',
          authorMeta: 'Software Eng · UBB',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=32',
          text: 'Multi-cursor editing (Ctrl+D / Alt+Click) and Vue DevTools timeline profiling.',
          minutesAgo: 95,
          baseLikesCount: 9,
        },
        {
          id: 'pro-ans-2-3',
          authorId: 'pro-u-103',
          authorName: 'Radu C.',
          authorMeta: 'AI & Systems · UTCN',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=53',
          text: 'Docker Compose healthchecks so backend containers actually wait for Postgres before booting.',
          minutesAgo: 210,
          baseLikesCount: 19,
        },
      ],
    },
    {
      id: 'pro-q-3',
      type: 'multiple_choice',
      prompt: 'What kind of side project would you join this semester?',
      subtitle: 'Helps match you with teammates looking for the same momentum.',
      options: [
        { id: 'pro-3-a', label: 'AI / LLM agents & automation', votesCount: 64 },
        { id: 'pro-3-b', label: 'Full-stack web or mobile SaaS', votesCount: 49 },
        { id: 'pro-3-c', label: 'Hackathon weekend sprint', votesCount: 41 },
        { id: 'pro-3-d', label: 'Open-source tool or dev library', votesCount: 22 },
      ],
    },
    {
      id: 'pro-q-4',
      type: 'open_text',
      prompt: 'What technical topic are you actively leveling up in right now?',
      subtitle: 'Could be a framework, systems concept, security, or math area.',
      placeholder: 'E.g. distributed systems, Vue + TypeScript, CTF challenges...',
      minLength: 3,
      maxLength: 220,
      baseResponses: 29,
      communityAnswers: [
        {
          id: 'pro-ans-4-1',
          authorId: 'pro-u-104',
          authorName: 'Alexandru D.',
          authorMeta: 'Math-CS · Year 3',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=15',
          text: 'Offensive security and TryHackMe boxes — trying to automate recon workflows with Python.',
          minutesAgo: 42,
          baseLikesCount: 11,
        },
        {
          id: 'pro-ans-4-2',
          authorId: 'pro-u-105',
          authorName: 'Bianca R.',
          authorMeta: 'Computer Science · UBB',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=47',
          text: 'Quarkus reactive endpoints and cleaning up SQL query plans in PostgreSQL.',
          minutesAgo: 130,
          baseLikesCount: 8,
        },
        {
          id: 'pro-ans-4-3',
          authorId: 'pro-u-106',
          authorName: 'Mihai S.',
          authorMeta: 'Data Science · Year 2',
          authorAvatarUrl: null,
          text: 'Building reliable evals for LLM agents so they do not loop infinitely on tool errors.',
          minutesAgo: 310,
          baseLikesCount: 16,
        },
      ],
    },
  ],

  SOCIAL: [
    {
      id: 'social-q-1',
      type: 'open_text',
      prompt: 'What is one underrated spot in town every student should check out?',
      subtitle: 'A cozy café, study corner, park bench, or late-night food spot.',
      placeholder: 'Share your go-to spot and why it is worth visiting...',
      minLength: 3,
      maxLength: 240,
      baseResponses: 42,
      communityAnswers: [
        {
          id: 'soc-ans-1-1',
          authorId: 'soc-u-201',
          authorName: 'Mara V.',
          authorMeta: 'Architecture · Year 3',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=25',
          text: 'The upstairs quiet room at Meron on a weekday morning — great espresso and fast Wi-Fi.',
          minutesAgo: 19,
          baseLikesCount: 17,
        },
        {
          id: 'soc-ans-1-2',
          authorId: 'soc-u-202',
          authorName: 'Tudor G.',
          authorMeta: 'Economics · UBB',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=59',
          text: 'Cetățuia steps right before sunset with a takeaway sandwich. Zero tourist crowds on Tuesdays.',
          minutesAgo: 74,
          baseLikesCount: 23,
        },
        {
          id: 'soc-ans-1-3',
          authorId: 'soc-u-203',
          authorName: 'Ilinca B.',
          authorMeta: 'Psychology · Year 2',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=44',
          text: 'The small board game café tucked off Eroilor — super friendly staff and student discounts.',
          minutesAgo: 185,
          baseLikesCount: 12,
        },
      ],
    },
    {
      id: 'social-q-2',
      type: 'multiple_choice',
      prompt: 'How do you prefer to spend a free Friday evening?',
      subtitle: 'Find people on the same weekend wavelength.',
      options: [
        { id: 'soc-2-a', label: 'Board games or trivia with a small group', votesCount: 53 },
        { id: 'soc-2-b', label: 'Live music, pub, or city walk', votesCount: 68 },
        { id: 'soc-2-c', label: 'Sports match (padel, gym, running)', votesCount: 44 },
        { id: 'soc-2-d', label: 'Movie night or gaming session', votesCount: 39 },
      ],
    },
    {
      id: 'social-q-3',
      type: 'open_text',
      prompt: 'What hobby or activity have you been wanting to try with new people?',
      subtitle: 'Great way to spark a group plan this week.',
      placeholder: 'E.g. bouldering, weekend hikes, cooking night, photography...',
      minLength: 3,
      maxLength: 220,
      baseResponses: 31,
      communityAnswers: [
        {
          id: 'soc-ans-3-1',
          authorId: 'soc-u-204',
          authorName: 'Denis K.',
          authorMeta: 'Computer Science · Year 3',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=68',
          text: 'Looking for 2 more people for casual padel doubles on Thursday evenings!',
          minutesAgo: 35,
          baseLikesCount: 15,
        },
        {
          id: 'soc-ans-3-2',
          authorId: 'soc-u-205',
          authorName: 'Oana L.',
          authorMeta: 'Biology · UBB',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=29',
          text: 'Beginner bouldering session or a half-day hike to Cheile Turzii this weekend.',
          minutesAgo: 112,
          baseLikesCount: 21,
        },
        {
          id: 'soc-ans-3-3',
          authorId: 'soc-u-206',
          authorName: 'Paul N.',
          authorMeta: 'Automation · UTCN',
          authorAvatarUrl: null,
          text: 'Weekly trivia night team — I cover tech and geography if someone handles movies.',
          minutesAgo: 245,
          baseLikesCount: 9,
        },
      ],
    },
    {
      id: 'social-q-4',
      type: 'multiple_choice',
      prompt: 'Which group plan are you most likely to say yes to last-minute?',
      subtitle: 'No overplanning required.',
      options: [
        { id: 'soc-4-a', label: 'Spontaneous coffee or brunch', votesCount: 74 },
        { id: 'soc-4-b', label: 'Day trip or hike outside the city', votesCount: 48 },
        { id: 'soc-4-c', label: 'Co-working / study sprint at a café', votesCount: 35 },
        { id: 'soc-4-d', label: 'Late-night street food run', votesCount: 57 },
      ],
    },
  ],

  DATE: [
    {
      id: 'date-q-1',
      type: 'multiple_choice',
      prompt: 'What is your ideal low-pressure first date?',
      subtitle: 'Your vibe helps spark better icebreakers.',
      options: [
        { id: 'date-1-a', label: 'Specialty coffee & a long walk', votesCount: 62 },
        { id: 'date-1-b', label: 'Board games or bowling night', votesCount: 39 },
        { id: 'date-1-c', label: 'Street food market & live music', votesCount: 47 },
        { id: 'date-1-d', label: 'Spontaneous bookstore + dessert', votesCount: 25 },
      ],
    },
    {
      id: 'date-q-2',
      type: 'open_text',
      prompt: 'What is an instant green flag for you on a first conversation?',
      subtitle: 'Keep it honest, fun, or unexpectedly specific.',
      placeholder: 'Write what immediately puts you at ease...',
      minLength: 3,
      maxLength: 220,
      baseResponses: 54,
      communityAnswers: [
        {
          id: 'date-ans-2-1',
          authorId: 'date-u-301',
          authorName: 'Irina',
          authorMeta: 'Psychology · UBB',
          authorAvatarUrl: 'https://images.unsplash.com/photo-1529139574466-a303027c1d8b?w=300',
          text: 'When someone actually remembers a small detail you mentioned earlier and asks a curious follow-up.',
          minutesAgo: 24,
          baseLikesCount: 28,
        },
        {
          id: 'date-ans-2-2',
          authorId: 'date-u-302',
          authorName: 'Maria',
          authorMeta: 'Computer Science · UBB',
          authorAvatarUrl: 'https://images.unsplash.com/photo-1524504388940-b1c1722653e1?w=300',
          text: 'Dry humor, zero ego, and being passionate about something niche without trying to impress.',
          minutesAgo: 88,
          baseLikesCount: 19,
        },
        {
          id: 'date-ans-2-3',
          authorId: 'date-u-303',
          authorName: 'Ana',
          authorMeta: 'Automation · UTCN',
          authorAvatarUrl: 'https://images.unsplash.com/photo-1524250502761-1ac6f2e30d43?w=300',
          text: 'Kindness to waiters and not checking their phone every five minutes.',
          minutesAgo: 175,
          baseLikesCount: 34,
        },
      ],
    },
    {
      id: 'date-q-3',
      type: 'multiple_choice',
      prompt: 'How do you like to move from matching to actually meeting?',
      subtitle: 'Everyone has a different pace.',
      options: [
        { id: 'date-3-a', label: 'Chat for a day or two, then grab coffee', votesCount: 71 },
        { id: 'date-3-b', label: 'Meet pretty quickly — better vibes in person', votesCount: 46 },
        { id: 'date-3-c', label: 'Talk for about a week first', votesCount: 33 },
        { id: 'date-3-d', label: 'Voice notes or quick call before meeting', votesCount: 19 },
      ],
    },
    {
      id: 'date-q-4',
      type: 'open_text',
      prompt: 'What is a small everyday thing that instantly makes your day better?',
      subtitle: 'A tiny detail that says a lot about your energy.',
      placeholder: 'E.g. sunny morning walk, good playlist, homemade pasta...',
      minLength: 3,
      maxLength: 220,
      baseResponses: 38,
      communityAnswers: [
        {
          id: 'date-ans-4-1',
          authorId: 'date-u-304',
          authorName: 'Elena',
          authorMeta: 'Literature · UBB',
          authorAvatarUrl: 'https://images.unsplash.com/photo-1531123897727-8f129e1688ce?w=300',
          text: 'Walking home with headphones on right after finishing a tough lab when the sky turns pink.',
          minutesAgo: 51,
          baseLikesCount: 22,
        },
        {
          id: 'date-ans-4-2',
          authorId: 'date-u-305',
          authorName: 'Alexandra',
          authorMeta: 'Design · UAD',
          authorAvatarUrl: 'https://images.unsplash.com/photo-1517841905240-472988babdf9?w=300',
          text: 'A freshly brewed flat white and zero alarms on a Sunday morning.',
          minutesAgo: 140,
          baseLikesCount: 16,
        },
        {
          id: 'date-ans-4-3',
          authorId: 'date-u-306',
          authorName: 'Diana',
          authorMeta: 'Medicine · UMF',
          authorAvatarUrl: 'https://i.pravatar.cc/150?img=12',
          text: 'Finding a song that fits your exact mood and playing it on repeat all afternoon.',
          minutesAgo: 260,
          baseLikesCount: 13,
        },
      ],
    },
  ],
};

export const getLocalDateKey = (): string => {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
};

const getAssignedStorageKey = (userScope: string, lens: AppLens, dateKey: string): string =>
  `${ASSIGNED_STORAGE_PREFIX}${userScope}:${lens}:${dateKey}`;

const getAnsweredStorageKey = (userScope: string, lens: AppLens): string =>
  `${ANSWERED_STORAGE_PREFIX}${userScope}:${lens}`;

const getLikesStorageKey = (userScope: string, lens: AppLens): string =>
  `${LIKES_STORAGE_PREFIX}${userScope}:${lens}`;

const readAssignedQuestionId = (
  userScope: string,
  lens: AppLens,
  dateKey: string
): string | null => {
  if (typeof localStorage === 'undefined') return null;
  try {
    const raw = localStorage.getItem(getAssignedStorageKey(userScope, lens, dateKey));
    return raw && raw.trim() ? raw.trim() : null;
  } catch {
    return null;
  }
};

const writeAssignedQuestionId = (
  userScope: string,
  lens: AppLens,
  dateKey: string,
  questionId: string
): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    localStorage.setItem(getAssignedStorageKey(userScope, lens, dateKey), questionId);
  } catch {
    // Ignore storage quota / privacy mode errors
  }
};

const readAnsweredMap = (
  userScope: string,
  lens: AppLens
): Record<string, DailyQuestionUserAnswer> => {
  if (typeof localStorage === 'undefined') return {};
  try {
    const raw = localStorage.getItem(getAnsweredStorageKey(userScope, lens));
    if (!raw) return {};
    const parsed = JSON.parse(raw) as unknown;
    return parsed && typeof parsed === 'object'
      ? (parsed as Record<string, DailyQuestionUserAnswer>)
      : {};
  } catch {
    return {};
  }
};

const writeAnsweredMap = (
  userScope: string,
  lens: AppLens,
  map: Record<string, DailyQuestionUserAnswer>
): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    localStorage.setItem(getAnsweredStorageKey(userScope, lens), JSON.stringify(map));
  } catch {
    // Ignore storage quota / privacy mode errors
  }
};

const readLikedAnswerIds = (userScope: string, lens: AppLens): Set<string> => {
  if (typeof localStorage === 'undefined') return new Set();
  try {
    const raw = localStorage.getItem(getLikesStorageKey(userScope, lens));
    if (!raw) return new Set();
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return new Set();
    return new Set(parsed.filter((item): item is string => typeof item === 'string'));
  } catch {
    return new Set();
  }
};

const writeLikedAnswerIds = (userScope: string, lens: AppLens, ids: Set<string>): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    localStorage.setItem(getLikesStorageKey(userScope, lens), JSON.stringify(Array.from(ids)));
  } catch {
    // Ignore storage quota / privacy mode errors
  }
};

const pickRandomItem = <T>(items: readonly T[]): T | null => {
  if (items.length === 0) return null;
  const idx = Math.floor(Math.random() * items.length);
  return items[idx] ?? null;
};

const hydrateCommunityAnswers = (
  templates: readonly MockCommunityAnswerTemplate[] | undefined,
  likedIds: Set<string>
): DailyQuestionCommunityAnswer[] => {
  if (!templates || templates.length === 0) return [];
  const now = Date.now();
  return templates.map((item) => {
    const likedByMe = likedIds.has(item.id);
    return {
      id: item.id,
      authorId: item.authorId,
      authorName: item.authorName,
      authorMeta: item.authorMeta,
      authorAvatarUrl: item.authorAvatarUrl ?? null,
      text: item.text,
      createdAt: new Date(now - item.minutesAgo * 60_000).toISOString(),
      likesCount: item.baseLikesCount + (likedByMe ? 1 : 0),
      likedByMe,
    };
  });
};

const hydrateTemplate = (
  lens: AppLens,
  template: MockQuestionTemplate,
  dateKey: string,
  answeredMap: Record<string, DailyQuestionUserAnswer>,
  likedIds: Set<string>
): DailyQuestion => {
  const savedAnswer = answeredMap[template.id] ?? null;
  const pool = QUESTION_POOLS[lens];
  const otherUnansweredCount = pool.filter(
    (item) => item.id !== template.id && !answeredMap[item.id]
  ).length;

  if (template.type === 'multiple_choice') {
    const options = (template.options ?? []).map((opt) => ({
      ...opt,
      votesCount: savedAnswer?.optionId === opt.id ? opt.votesCount + 1 : opt.votesCount,
    }));
    const totalResponses = options.reduce((sum, opt) => sum + opt.votesCount, 0);

    return {
      id: template.id,
      lens,
      date: dateKey,
      type: 'multiple_choice',
      prompt: template.prompt,
      subtitle: template.subtitle,
      options,
      totalResponses,
      userAnswer: savedAnswer,
      canSkip: savedAnswer === null && otherUnansweredCount > 0,
    };
  }

  const base = template.baseResponses ?? 20;
  return {
    id: template.id,
    lens,
    date: dateKey,
    type: 'open_text',
    prompt: template.prompt,
    subtitle: template.subtitle,
    placeholder: template.placeholder,
    minLength: template.minLength ?? 3,
    maxLength: template.maxLength ?? 240,
    communityAnswers: savedAnswer ? hydrateCommunityAnswers(template.communityAnswers, likedIds) : [],
    totalResponses: savedAnswer ? base + 1 : base,
    userAnswer: savedAnswer,
    canSkip: savedAnswer === null && otherUnansweredCount > 0,
  };
};

const isValidQuestionResponse = (data: unknown): data is DailyQuestion =>
  typeof data === 'object' &&
  data !== null &&
  'id' in data &&
  typeof (data as { id?: unknown }).id === 'string';

export const fetchDailyQuestion = async (
  rawLens: AppLens | string,
  userScope = 'guest'
): Promise<DailyQuestion | null> => {
  const lens = normalizeLens(rawLens);

  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 240));
    const dateKey = getLocalDateKey();
    const pool = QUESTION_POOLS[lens];
    const answeredMap = readAnsweredMap(userScope, lens);
    const likedIds = readLikedAnswerIds(userScope, lens);

    const assignedId = readAssignedQuestionId(userScope, lens, dateKey);
    const assignedTemplate = assignedId
      ? pool.find((item) => item.id === assignedId) ?? null
      : null;

    if (assignedTemplate) {
      return hydrateTemplate(lens, assignedTemplate, dateKey, answeredMap, likedIds);
    }

    const unansweredPool = pool.filter((item) => !answeredMap[item.id]);
    const picked = pickRandomItem(unansweredPool);
    if (!picked) return null;

    writeAssignedQuestionId(userScope, lens, dateKey, picked.id);
    return hydrateTemplate(lens, picked, dateKey, answeredMap, likedIds);
  }

  try {
    const response = await api.get<DailyQuestion | null>('/api/daily-questions/next', {
      params: { lens },
    });

    if (response.status === 204 || !isValidQuestionResponse(response.data)) {
      return null;
    }

    return response.data;
  } catch (error) {
    if (isApiError(error) && error.status === 404) {
      return null;
    }
    throw error;
  }
};

export const skipDailyQuestion = async (
  rawLens: AppLens | string,
  currentQuestionId: string,
  userScope = 'guest'
): Promise<DailyQuestion | null> => {
  const lens = normalizeLens(rawLens);

  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 220));
    const dateKey = getLocalDateKey();
    const pool = QUESTION_POOLS[lens];
    const answeredMap = readAnsweredMap(userScope, lens);
    const likedIds = readLikedAnswerIds(userScope, lens);

    const candidates = pool.filter(
      (item) => item.id !== currentQuestionId && !answeredMap[item.id]
    );
    const picked = pickRandomItem(candidates);
    if (!picked) {
      const fallback = pool.find((item) => item.id === currentQuestionId) ?? null;
      return fallback ? hydrateTemplate(lens, fallback, dateKey, answeredMap, likedIds) : null;
    }

    writeAssignedQuestionId(userScope, lens, dateKey, picked.id);
    return hydrateTemplate(lens, picked, dateKey, answeredMap, likedIds);
  }

  try {
    const response = await api.post<DailyQuestion | null>('/api/daily-questions/skip', {
      lens,
      excludeQuestionId: currentQuestionId,
    });

    if (response.status === 204 || !isValidQuestionResponse(response.data)) {
      return null;
    }

    return response.data;
  } catch (error) {
    if (isApiError(error) && error.status === 404) {
      return null;
    }
    throw error;
  }
};

export const submitDailyQuestionAnswer = async (
  question: DailyQuestion,
  payload: SubmitDailyAnswerPayload,
  userScope = 'guest'
): Promise<DailyQuestion> => {
  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 280));
    const answer: DailyQuestionUserAnswer = {
      ...(payload.optionId ? { optionId: payload.optionId } : {}),
      ...(payload.text ? { text: payload.text.trim() } : {}),
      answeredAt: new Date().toISOString(),
    };

    const answeredMap = readAnsweredMap(userScope, question.lens);
    const likedIds = readLikedAnswerIds(userScope, question.lens);
    answeredMap[question.id] = answer;
    writeAnsweredMap(userScope, question.lens, answeredMap);

    const template = QUESTION_POOLS[question.lens].find((item) => item.id === question.id);
    if (!template) {
      return {
        ...question,
        userAnswer: answer,
        totalResponses: question.totalResponses + 1,
        canSkip: false,
      };
    }

    return hydrateTemplate(question.lens, template, question.date, answeredMap, likedIds);
  }

  const { data } = await api.post<DailyQuestion>(
    `/api/daily-questions/${encodeURIComponent(question.id)}/answer`,
    payload
  );
  return data;
};

export const toggleDailyCommunityAnswerLike = async (
  questionId: string,
  answerId: string,
  rawLens: AppLens | string,
  userScope = 'guest'
): Promise<ToggleDailyAnswerLikeResponse> => {
  const lens = normalizeLens(rawLens);

  if (USE_MOCK) {
    await new Promise((resolve) => setTimeout(resolve, 140));
    const likedIds = readLikedAnswerIds(userScope, lens);
    let likedByMe: boolean;
    if (likedIds.has(answerId)) {
      likedIds.delete(answerId);
      likedByMe = false;
    } else {
      likedIds.add(answerId);
      likedByMe = true;
    }
    writeLikedAnswerIds(userScope, lens, likedIds);

    const template = QUESTION_POOLS[lens].find((item) => item.id === questionId);
    const answerTemplate = template?.communityAnswers?.find((item) => item.id === answerId);
    const baseLikes = answerTemplate?.baseLikesCount ?? 0;

    return {
      answerId,
      likedByMe,
      likesCount: baseLikes + (likedByMe ? 1 : 0),
    };
  }

  const { data } = await api.post<ToggleDailyAnswerLikeResponse>(
    `/api/daily-questions/${encodeURIComponent(questionId)}/answers/${encodeURIComponent(answerId)}/like`
  );
  return data;
};