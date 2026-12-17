import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import {
  authService,
  type AuthMeResponse,
  type LoginPayload,
  type LoginResponse,
  type RegisterPayload,
} from '../services/authService';
import { useChatStore } from './useChatStore';
import { useDailyQuestionStore } from './useDailyQuestionStore';
import { useProfileStore } from './useProfileStore';
import { useChatDrafts } from '../composables/useChatDrafts';
import { normalizePresenceStatus } from '../utils/presence';
import { useDatingStore } from './useDatingStore';
import { useSocialStore } from './useSocialStore';
import { useSocialExploreStore } from './useSocialExploreStore';
import { useNotificationStore } from './useNotificationStore';

const TOKEN_STORAGE_KEY = 'token';
const IS_STUDENT_STORAGE_KEY = 'isStudent';

const readStoredToken = (): string | null => {
  if (typeof localStorage === 'undefined') return null;
  try {
    const raw = localStorage.getItem(TOKEN_STORAGE_KEY);
    return raw && raw.trim() ? raw.trim() : null;
  } catch {
    return null;
  }
};

const writeStoredSession = (token: string | null, isStudent?: boolean): void => {
  if (typeof localStorage === 'undefined') return;
  try {
    if (token) {
      localStorage.setItem(TOKEN_STORAGE_KEY, token);
      if (isStudent !== undefined) {
        localStorage.setItem(IS_STUDENT_STORAGE_KEY, String(Boolean(isStudent)));
      }
    } else {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      localStorage.removeItem(IS_STUDENT_STORAGE_KEY);
    }
  } catch {
    // Ignore storage quota / privacy restrictions
  }
};

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(readStoredToken());
  const user = ref<AuthMeResponse | null>(null);
  const isInitialized = ref(false);
  const isInitializing = ref(false);

  let initPromise: Promise<boolean> | null = null;

  const isAuthenticated = computed(() => Boolean(token.value && user.value));
  const isVerifiedStudent = computed(() => Boolean(user.value?.isStudent));

  const syncUserToAppStores = (me: AuthMeResponse): void => {
    const chatStore = useChatStore();
    const profileStore = useProfileStore();

    chatStore.currentUserId = String(me.id);
    chatStore.currentUserName = me.displayName || me.username;
    chatStore.currentUsername = me.username;
    chatStore.currentUserAvatarUrl = me.avatarUrl ?? null;

    profileStore.profile.core.fullName = me.displayName || me.username;
    profileStore.profile.core.username = me.username;
    profileStore.profile.core.email = me.email;
    profileStore.profile.core.emailVerified = Boolean(me.emailVerified);
    if (me.university !== null && me.university !== undefined) {
      profileStore.profile.core.university = me.university;
    }
    profileStore.profile.core.defaultAvatarUrl = me.avatarUrl ?? null;
    profileStore.profile.core.presenceStatus =
      normalizePresenceStatus(me.presenceStatus) ?? 'online';
  };

  const clearLocalSession = (): void => {
    const chatStore = useChatStore();
    const dailyQuestionStore = useDailyQuestionStore();
    const profileStore = useProfileStore();
    const { clearAllDrafts } = useChatDrafts();

    token.value = null;
    user.value = null;
    isInitialized.value = true;
    initPromise = null;

    writeStoredSession(null);

    chatStore.cleanupResources();
    dailyQuestionStore.resetState();
    profileStore.resetProfile();
    useDatingStore().resetState();
    useSocialStore().resetState();
    useSocialExploreStore().resetState();
    useNotificationStore().resetState();
    clearAllDrafts();
  };

  const initializeSession = async (force = false): Promise<boolean> => {
    if (!force && isInitialized.value) {
      return isAuthenticated.value;
    }
    if (!force && initPromise) {
      return initPromise;
    }

    const storedToken = token.value ?? readStoredToken();
    if (!storedToken) {
      token.value = null;
      user.value = null;
      isInitialized.value = true;
      return false;
    }

    token.value = storedToken;
    isInitializing.value = true;

    const run = (async (): Promise<boolean> => {
      try {
        const me = await authService.getMe();
        user.value = me;
        writeStoredSession(storedToken, me.isStudent);
        syncUserToAppStores(me);
        void useProfileStore().fetchProfile(true);
        const chatStore = useChatStore();
        chatStore.connectRealtime();
        void useNotificationStore().fetchUnreadCounts();
        void chatStore.fetchAllLensChats(true);
        isInitialized.value = true;
        return true;
      } catch {
        clearLocalSession();
        return false;
      } finally {
        isInitializing.value = false;
        initPromise = null;
      }
    })();

    initPromise = run;
    return run;
  };

  const login = async (payload: LoginPayload): Promise<LoginResponse> => {
    const loginResp = await authService.login(payload);
    token.value = loginResp.token;
    writeStoredSession(loginResp.token, loginResp.isStudent);

    try {
      const me = await authService.getMe();
      user.value = me;
      syncUserToAppStores(me);
      void useProfileStore().fetchProfile(true);
      const chatStore = useChatStore();
      chatStore.connectRealtime();
      void useNotificationStore().fetchUnreadCounts();
      void chatStore.fetchAllLensChats(true);
      isInitialized.value = true;
    } catch (err) {
      clearLocalSession();
      throw err;
    }

    return loginResp;
  };

  const register = async (payload: RegisterPayload): Promise<AuthMeResponse> => {
    return authService.register(payload);
  };

  const logout = async (notifyBackend = true): Promise<void> => {
    const hadToken = Boolean(token.value);
    if (notifyBackend && hadToken) {
      try {
        await authService.logout();
      } catch {
        // Proceed with local cleanup even if server logout fails
      }
    }
    clearLocalSession();
  };

  return {
    token,
    user,
    isInitialized,
    isInitializing,
    isAuthenticated,
    isVerifiedStudent,
    initializeSession,
    login,
    register,
    logout,
    clearLocalSession,
    syncUserToAppStores,
  };
});