import api from './api';
import type { BackendProfilePhotoDto, BackendProfilePromptDto } from './profileService';

export type SwipeDirection = 'PASS' | 'LIKE' | 'SUPER_LIKE';

export interface BackendDatingProfileDto {
  id: number;
  firstName: string | null;
  lastName: string | null;
  username: string;
  avatarUrl: string | null;
  university: string | null;
  city: string | null;
  latitude: number | null;
  longitude: number | null;
  presenceStatus: string | null;
  bio: string | null;
  vibe: string | null;
  lookingFor: string | null;
  isVerifiedStudent: boolean;
  interests: string[];
  photos: BackendProfilePhotoDto[];
  prompts: BackendProfilePromptDto[];
  age: number | null;
  distanceKm: number;
  isLiked: boolean;
  isSuperLiked: boolean;
  isMatched: boolean;
}

export interface BackendSwipeResultDto {
  matched: boolean;
  matchId: number | null;
  chatId: number | null;
}

export interface BackendDatingMatchDto {
  id: number;
  userOneId: number;
  userTwoId: number;
  chatRoomId: number | null;
  matchedAt: string;
  profile: BackendDatingProfileDto;
}

export interface BackendDatingPreferencesDto {
  minAge: number;
  maxAge: number;
  maxDistanceKm: number;
  interests: string[];
  verifiedStudentsOnly: boolean;
  sameUniversityOnly: boolean;
  isPaused: boolean;
}

export interface DatingExploreParams {
  minAge?: number;
  maxAge?: number;
  maxDistanceKm?: number;
  verifiedStudentsOnly?: boolean;
  sameUniversityOnly?: boolean;
  interest?: string;
}

export const datingService = {
  async explore(params?: DatingExploreParams): Promise<BackendDatingProfileDto[]> {
    const query: Record<string, string | number | boolean> = {};
    if (params) {
      if (params.minAge !== undefined) query.minAge = params.minAge;
      if (params.maxAge !== undefined) query.maxAge = params.maxAge;
      if (params.maxDistanceKm !== undefined) query.maxDistanceKm = params.maxDistanceKm;
      if (params.verifiedStudentsOnly !== undefined) {
        query.verifiedStudentsOnly = params.verifiedStudentsOnly;
      }
      if (params.sameUniversityOnly !== undefined) {
        query.sameUniversityOnly = params.sameUniversityOnly;
      }
      if (params.interest?.trim()) query.interest = params.interest.trim();
    }
    const { data } = await api.get<BackendDatingProfileDto[]>('/api/dating/explore', {
      params: query,
    });
    return Array.isArray(data) ? data : [];
  },

  async swipe(
    targetUserId: number,
    direction: SwipeDirection
  ): Promise<BackendSwipeResultDto> {
    const { data } = await api.post<BackendSwipeResultDto>('/api/dating/swipe', {
      targetUserId,
      direction,
    });
    return data;
  },

  async getMatches(): Promise<BackendDatingMatchDto[]> {
    const { data } = await api.get<BackendDatingMatchDto[]>('/api/dating/matches');
    return Array.isArray(data) ? data : [];
  },

  async unmatch(matchId: number): Promise<void> {
    await api.delete(`/api/dating/matches/${encodeURIComponent(String(matchId))}`);
  },

  async getLikesReceived(): Promise<BackendDatingProfileDto[]> {
    const { data } = await api.get<BackendDatingProfileDto[]>('/api/dating/likes-received');
    return Array.isArray(data) ? data : [];
  },

  async getPreferences(): Promise<BackendDatingPreferencesDto> {
    const { data } = await api.get<BackendDatingPreferencesDto>('/api/dating/preferences');
    return data;
  },

  async updatePreferences(
    payload: BackendDatingPreferencesDto
  ): Promise<BackendDatingPreferencesDto> {
    const { data } = await api.put<BackendDatingPreferencesDto>(
      '/api/dating/preferences',
      payload
    );
    return data;
  },
};