import api from './api';

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
}

export interface Talent {
  id: number;
  userId?: number;
  name: string;
  age: number | null;
  role: string;
  verified: boolean;
  avatar: string | null;
  skills: string[];
  bio?: string | null;
  domain?: string | null;
  university?: string | null;
  city?: string | null;
  availableForInternship?: boolean;
  distanceKm?: number | null;
  connected?: boolean;
  connectionStatus?: string;
}

export interface ConnectionPayload {
  targetProfileId: number;
  targetName?: string;
  pitchMessage: string;
}

export interface ProConnectionItem {
  id: number;
  requesterId: number;
  requesterName: string;
  requesterRole: string | null;
  requesterAvatar: string | null;
  targetUserId: number;
  targetProfileId: number;
  targetName: string;
  targetRole: string | null;
  targetAvatar: string | null;
  pitchMessage: string;
  status: 'PENDING' | 'ACCEPTED' | 'DECLINED';
  conversationId: number | null;
  createdAt: string;
  respondedAt: string | null;
}

export interface ProjectMember {
  id: number;
  userId: number;
  username: string;
  displayName: string;
  avatarUrl: string | null;
  role: string;
  joinedAt: string;
}

export interface Project {
  id: number;
  ownerId?: number;
  ownerName?: string;
  title: string;
  category: string;
  description?: string;
  icon?: string;
  progress: number;
  dueDate?: string | null;
  isNew?: boolean;
  dueSoon?: boolean;
  conversationId?: number | null;
  members?: ProjectMember[];
}

export interface Opportunity {
  id: number;
  authorId?: number;
  authorName?: string;
  avatar?: string | null;
  title: string;
  category: string;
  description: string;
  organization?: string | null;
  domain?: string | null;
  isActive?: boolean;
  tags: string[];
  applied: boolean;
  createdAt?: string;
}

export interface TalentFilterParams {
  q?: string;
  domain?: string;
  skills?: string[];
  maxAge?: number;
  maxDistance?: number;
  availableForInternship?: boolean;
  onlyVerifiedStudents?: boolean;
  page?: number;
  size?: number;
}

const encodeId = (id: number): string => encodeURIComponent(String(id));

export const proService = {
  async getTalents(
    filters?: TalentFilterParams,
    signal?: AbortSignal
  ): Promise<PageResponse<Talent>> {
    const params: Record<string, string | number | boolean> = {};
    if (filters) {
      const q = filters.q?.trim();
      if (q) params.q = q;

      const domain = filters.domain?.trim();
      if (domain) params.domain = domain;

      const skills = filters.skills?.map((s) => s.trim()).filter(Boolean) ?? [];
      if (skills.length > 0) params.skills = skills.join(',');

      if (typeof filters.maxAge === 'number' && Number.isFinite(filters.maxAge)) {
        params.maxAge = filters.maxAge;
      }
      if (typeof filters.maxDistance === 'number' && Number.isFinite(filters.maxDistance)) {
        params.maxDistance = filters.maxDistance;
      }
      if (filters.availableForInternship) params.availableForInternship = true;
      if (filters.onlyVerifiedStudents) params.onlyVerifiedStudents = true;
      if (typeof filters.page === 'number' && Number.isFinite(filters.page)) {
        params.page = filters.page;
      }
      if (typeof filters.size === 'number' && Number.isFinite(filters.size)) {
        params.size = filters.size;
      }
    }

    const { data } = await api.get<PageResponse<Talent>>('/api/pro/talents', {
      params,
      signal,
    });
    return data;
  },

  async sendConnection(payload: ConnectionPayload): Promise<ProConnectionItem> {
    const { data } = await api.post<ProConnectionItem>('/api/pro/connect', {
      ...payload,
      targetName: payload.targetName?.trim() || undefined,
      pitchMessage: payload.pitchMessage.trim(),
    });
    return data;
  },

  async getConnections(
    type: 'incoming' | 'outgoing' | 'accepted' = 'incoming',
    signal?: AbortSignal
  ): Promise<ProConnectionItem[]> {
    const { data } = await api.get<ProConnectionItem[]>('/api/pro/connections', {
      params: { type },
      signal,
    });
    return data;
  },

  async acceptConnection(connectionId: number): Promise<ProConnectionItem> {
    const { data } = await api.put<ProConnectionItem>(
      `/api/pro/connections/${encodeId(connectionId)}/accept`
    );
    return data;
  },

  async declineConnection(connectionId: number): Promise<ProConnectionItem> {
    const { data } = await api.put<ProConnectionItem>(
      `/api/pro/connections/${encodeId(connectionId)}/decline`
    );
    return data;
  },

  async getProjects(signal?: AbortSignal): Promise<Project[]> {
    const { data } = await api.get<Project[]>('/api/pro/projects', { signal });
    return data;
  },

  async createProject(payload: {
    title: string;
    category: string;
    description?: string;
    icon?: string;
    dueDate?: string | null;
    dueSoon?: boolean;
  }): Promise<Project> {
    const { data } = await api.post<Project>('/api/pro/projects', {
      ...payload,
      title: payload.title.trim(),
      category: payload.category.trim(),
      description: payload.description?.trim() ?? '',
      dueDate: payload.dueDate || null,
    });
    return data;
  },

  async updateProject(
    projectId: number,
    payload: {
      title?: string;
      category?: string;
      description?: string;
      icon?: string;
      progress?: number;
      dueDate?: string | null;
      dueSoon?: boolean;
    }
  ): Promise<Project> {
    const { data } = await api.put<Project>(
      `/api/pro/projects/${encodeId(projectId)}`,
      payload
    );
    return data;
  },

  async deleteProject(projectId: number): Promise<void> {
    await api.delete(`/api/pro/projects/${encodeId(projectId)}`);
  },

  async addProjectMember(
    projectId: number,
    userId: number,
    role = 'MEMBER'
  ): Promise<Project> {
    const { data } = await api.post<Project>(
      `/api/pro/projects/${encodeId(projectId)}/members`,
      { userId, role }
    );
    return data;
  },

  async removeProjectMember(projectId: number, userId: number): Promise<void> {
    await api.delete(
      `/api/pro/projects/${encodeId(projectId)}/members/${encodeId(userId)}`
    );
  },

  async getOpportunities(
    params?: {
      q?: string;
      category?: string;
      domain?: string;
      page?: number;
      size?: number;
    },
    signal?: AbortSignal
  ): Promise<PageResponse<Opportunity>> {
    const cleanParams: Record<string, string | number> = {};
    if (params) {
      const q = params.q?.trim();
      if (q) cleanParams.q = q;
      const category = params.category?.trim();
      if (category) cleanParams.category = category;
      const domain = params.domain?.trim();
      if (domain) cleanParams.domain = domain;
      if (typeof params.page === 'number' && Number.isFinite(params.page)) {
        cleanParams.page = params.page;
      }
      if (typeof params.size === 'number' && Number.isFinite(params.size)) {
        cleanParams.size = params.size;
      }
    }

    const { data } = await api.get<PageResponse<Opportunity>>('/api/pro/opportunities', {
      params: cleanParams,
      signal,
    });
    return data;
  },

  async createOpportunity(payload: {
    title: string;
    category: string;
    description: string;
    organization?: string;
    domain?: string;
    tags?: string[];
  }): Promise<Opportunity> {
    const { data } = await api.post<Opportunity>('/api/pro/opportunities', {
      ...payload,
      title: payload.title.trim(),
      category: payload.category.trim(),
      description: payload.description.trim(),
      organization: payload.organization?.trim() || undefined,
      domain: payload.domain?.trim() || undefined,
      tags: payload.tags?.map((t) => t.trim()).filter(Boolean) ?? [],
    });
    return data;
  },

  async applyToOpportunity(opportunityId: number, message?: string): Promise<void> {
    await api.post(`/api/pro/opportunities/${encodeId(opportunityId)}/apply`, {
      message: message?.trim() || null,
      resumeMediaId: null,
    });
  },
};