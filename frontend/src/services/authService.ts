import api from './api';
import type { ChatLens } from '../types/chat';

export interface LoginPayload {
  email: string;
  password: string;
  rememberMe?: boolean;
}

export interface LoginResponse {
  token: string;
  isStudent: boolean;
  userId: number;
  username: string;
  expiresInSeconds: number;
}

export interface RegisterPayload {
  username?: string | null;
  firstName: string;
  lastName: string;
  email: string;
  studentEmail?: string | null;
  phone?: string | null;
  password: string;
}

export interface AuthMeResponse {
  id: number;
  username: string;
  firstName: string | null;
  lastName: string | null;
  displayName: string;
  email: string;
  emailVerified: boolean;
  studentEmail: string | null;
  isStudent: boolean;
  university: string | null;
  avatarUrl: string | null;
  presenceStatus: string;
  activeLens: ChatLens;
  lastActiveAt: string | null;
}

export const authService = {
  async login(payload: LoginPayload): Promise<LoginResponse> {
    const { data } = await api.post<LoginResponse>(
      '/api/auth/login',
      {
        email: payload.email.trim(),
        password: payload.password,
        rememberMe: Boolean(payload.rememberMe),
      },
      { skipUnauthorizedHandler: true }
    );
    return data;
  },

  async register(payload: RegisterPayload): Promise<AuthMeResponse> {
    const { data } = await api.post<AuthMeResponse>(
      '/api/auth/register',
      {
        username: payload.username?.trim() || null,
        firstName: payload.firstName.trim(),
        lastName: payload.lastName.trim(),
        email: payload.email.trim(),
        studentEmail: payload.studentEmail?.trim() || null,
        phone: payload.phone?.trim() || null,
        password: payload.password,
      },
      { skipUnauthorizedHandler: true }
    );
    return data;
  },

  async getMe(): Promise<AuthMeResponse> {
    const { data } = await api.get<AuthMeResponse>('/api/auth/me', {
      skipUnauthorizedHandler: true,
    });
    return data;
  },

  async logout(): Promise<void> {
    await api.post('/api/auth/logout', undefined, {
      skipUnauthorizedHandler: true,
    });
  },

  async forgotPassword(email: string): Promise<void> {
    await api.post(
      '/api/auth/forgot-password',
      { email: email.trim() },
      { skipUnauthorizedHandler: true }
    );
  },

  async resetPassword(token: string, newPassword: string): Promise<void> {
    await api.post(
      '/api/auth/reset-password',
      { token: token.trim(), newPassword },
      { skipUnauthorizedHandler: true }
    );
  },

  async changePassword(currentPassword: string, newPassword: string): Promise<void> {
    await api.post('/api/auth/change-password', {
      currentPassword,
      newPassword,
    });
  },
};