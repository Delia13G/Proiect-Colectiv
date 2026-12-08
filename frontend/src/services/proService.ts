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

export const proService = {
  async getTalents(filters?: TalentFilterParams): Promise<PageResponse<Talent>> {
    const params: Record<string, string | number | boolean> = {};
    if (filters) {
      if (filters.q && filters.q.trim() !== '') params.q = filters.q.trim();
      if (filters.domain && filters.domain.trim() !== '') params.domain = filters.domain.trim();
      if (filters.skills && filters.skills.length > 0) params.skills = filters.skills.join(',');
      if (filters.maxAge !== undefined) params.maxAge = filters.maxAge;
      if (filters.maxDistance !== undefined) params.maxDistance = filters.maxDistance;
      if (filters.availableForInternship) params.availableForInternship = true;
      if (filters.onlyVerifiedStudents) params.onlyVerifiedStudents = true;
      if (filters.page !== undefined) params.page = filters.page;
      if (filters.size !== undefined) params.size = filters.size;
    }
    const { data } = await api.get<PageResponse<Talent>>('/api/pro/talents', { params });
    return data;
  },

  async sendConnection(payload: ConnectionPayload): Promise<ProConnectionItem> {
    const { data } = await api.post<ProConnectionItem>('/api/pro/connect', payload);
    return data;
  },

  async getConnections(type: 'incoming' | 'outgoing' | 'accepted' = 'incoming'): Promise<ProConnectionItem[]> {
    const { data } = await api.get<ProConnectionItem[]>('/api/pro/connections', {
      params: { type }
    });
    return data;
  },

  async acceptConnection(connectionId: number): Promise<ProConnectionItem> {
    const { data } = await api.put<ProConnectionItem>(`/api/pro/connections/${connectionId}/accept`);
    return data;
  },

  async declineConnection(connectionId: number): Promise<ProConnectionItem> {
    const { data } = await api.put<ProConnectionItem>(`/api/pro/connections/${connectionId}/decline`);
    return data;
  },

  async getProjects(): Promise<Project[]> {
    const { data } = await api.get<Project[]>('/api/pro/projects');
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
    const { data } = await api.post<Project>('/api/pro/projects', payload);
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
    const { data } = await api.put<Project>(`/api/pro/projects/${projectId}`, payload);
    return data;
  },

  async deleteProject(projectId: number): Promise<void> {
    await api.delete(`/api/pro/projects/${projectId}`);
  },

  async addProjectMember(projectId: number, userId: number, role = 'MEMBER'): Promise<Project> {
    const { data } = await api.post<Project>(`/api/pro/projects/${projectId}/members`, {
      userId,
      role
    });
    return data;
  },

  async removeProjectMember(projectId: number, userId: number): Promise<void> {
    await api.delete(`/api/pro/projects/${projectId}/members/${userId}`);
  },

  async getOpportunities(params?: {
    q?: string;
    category?: string;
    domain?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<Opportunity>> {
    const { data } = await api.get<PageResponse<Opportunity>>('/api/pro/opportunities', {
      params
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
    const { data } = await api.post<Opportunity>('/api/pro/opportunities', payload);
    return data;
  },

  async applyToOpportunity(opportunityId: number, message?: string): Promise<void> {
    await api.post(`/api/pro/opportunities/${opportunityId}/apply`, {
      message: message || null,
      resumeMediaId: null
    });
  }
};
