import type { AppLens } from '../utils/lensTheme';

export type DailyQuestionType = 'multiple_choice' | 'open_text';

export interface DailyQuestionOption {
  id: string;
  label: string;
  votesCount: number;
}

export interface DailyQuestionUserAnswer {
  optionId?: string;
  text?: string;
  answeredAt: string;
}

export interface DailyQuestionCommunityAnswer {
  id: string;
  authorId: string;
  authorName: string;
  authorMeta?: string;
  authorAvatarUrl?: string | null;
  text: string;
  createdAt: string;
  likesCount: number;
  likedByMe: boolean;
}

export interface DailyQuestion {
  id: string;
  lens: AppLens;
  date: string; // YYYY-MM-DD (ziua in care a fost asignata utilizatorului)
  type: DailyQuestionType;
  prompt: string;
  subtitle?: string;
  placeholder?: string;
  minLength?: number;
  maxLength?: number;
  options?: DailyQuestionOption[];
  communityAnswers?: DailyQuestionCommunityAnswer[];
  totalResponses: number;
  userAnswer: DailyQuestionUserAnswer | null;
  canSkip?: boolean;
}

export interface SubmitDailyAnswerPayload {
  optionId?: string;
  text?: string;
}

export interface ToggleDailyAnswerLikeResponse {
  answerId: string;
  likedByMe: boolean;
  likesCount: number;
}