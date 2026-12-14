import api from './api';

export interface BackendSocialProfileDto {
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
  roleLabel: string | null;
  age: number | null;
  isVerified: boolean;
  faculties: string[];
  interests: string[];
  distanceKm: number;
  isWaved: boolean;
  isSaved: boolean;
  isOnline: boolean;
}

export interface BackendSocialSquadDto {
  id: number;
  name: string;
  description: string | null;
  category: string | null;
  imageUrl: string | null;
  tags: string[];
  creatorId: number;
  chatRoomId: number | null;
  memberCount: number;
  isJoined: boolean;
  createdAt: string | null;
}

export interface BackendSocialMetadataDto {
  faculties: string[];
  interests: string[];
  categories: string[];
}

export interface UpsertSquadApiPayload {
  name: string;
  description?: string;
  category?: string;
  imageUrl?: string | null;
  tags?: string[];
}

export const socialService = {
  async explore(params?: Record<string, string | number | boolean>): Promise<BackendSocialProfileDto[]> {
    const { data } = await api.get<BackendSocialProfileDto[]>('/api/social/explore', {
      params,
    });
    return Array.isArray(data) ? data : [];
  },

  async getMetadata(): Promise<BackendSocialMetadataDto> {
    const { data } = await api.get<BackendSocialMetadataDto>('/api/social/filters/metadata');
    return data;
  },

  async wave(targetUserId: number): Promise<void> {
    await api.post(`/api/social/waves/${encodeURIComponent(String(targetUserId))}`);
  },

  async unwave(targetUserId: number): Promise<void> {
    await api.delete(`/api/social/waves/${encodeURIComponent(String(targetUserId))}`);
  },

  async bookmark(targetUserId: number): Promise<void> {
    await api.post(`/api/social/bookmarks/${encodeURIComponent(String(targetUserId))}`);
  },

  async unbookmark(targetUserId: number): Promise<void> {
    await api.delete(`/api/social/bookmarks/${encodeURIComponent(String(targetUserId))}`);
  },

  async getSquads(params?: {
    q?: string;
    category?: string;
    membership?: string;
  }): Promise<BackendSocialSquadDto[]> {
    const { data } = await api.get<BackendSocialSquadDto[]>('/api/social/squads', {
      params,
    });
    return Array.isArray(data) ? data : [];
  },

  async createSquad(payload: UpsertSquadApiPayload): Promise<BackendSocialSquadDto> {
    const { data } = await api.post<BackendSocialSquadDto>('/api/social/squads', payload);
    return data;
  },

  async joinSquad(squadId: number): Promise<void> {
    await api.post(`/api/social/squads/${encodeURIComponent(String(squadId))}/join`);
  },

  async leaveSquad(squadId: number): Promise<void> {
    await api.post(`/api/social/squads/${encodeURIComponent(String(squadId))}/leave`);
  },
};