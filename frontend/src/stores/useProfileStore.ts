import { defineStore } from 'pinia';
import { ref } from 'vue';
import { useChatStore } from './useChatStore';
import {
  cloneProfileState,
  computeProfileCompletion,
  computeProfileDirtySections,
  createProfileItemId,
  getEffectiveAvatarForLens as resolveEffectiveAvatarForLens,
  normalizeExternalUrl,
  sanitizeProfileForSave,
  validateProfileDraft,
} from '../utils/profile';
import type { ChatLens } from '../types/chat';
import {
  ALLOWED_PROFILE_IMAGE_MIMES,
  PROFILE_LIMITS,
  type ProfileCompletionInfo,
  type ProfileDirtySections,
  type ProfileValidationErrors,
  type UserProfileState,
} from '../types/profile';

export {
  cloneProfileState,
  createProfileItemId,
  normalizeExternalUrl,
  validateProfileDraft,
};

const collectBlobUrls = (state: UserProfileState | null | undefined, target: Set<string>) => {
  if (!state) return;
  const candidates = [
    state.core.defaultAvatarUrl,
    state.lenses.PRO.avatarOverrideUrl,
    state.lenses.SOCIAL.avatarOverrideUrl,
    ...state.lenses.DATE.photos.map((p) => p.url),
  ];
  for (const url of candidates) {
    if (url && url.startsWith('blob:')) {
      target.add(url);
    }
  }
};

export type ImageUploadResult =
  | { ok: true; url: string }
  | { ok: false; error: string };

export type SaveProfileResult =
  | { ok: true }
  | {
      ok: false;
      errors: ProfileValidationErrors;
      firstInvalidLens: ChatLens | null;
      message: string;
    };

export const useProfileStore = defineStore('profile', () => {
  const chatStore = useChatStore();

  const profile = ref<UserProfileState>({
    core: {
      fullName: chatStore.currentUserName || 'Andrei',
      username: chatStore.currentUsername || 'andrei',
      email: 'andrei@cliq.ro',
      emailVerified: true,
      location: 'Cluj-Napoca, Romania',
      university: 'UBB · Faculty of Mathematics and Computer Science',
      defaultAvatarUrl: chatStore.currentUserAvatarUrl,
      presenceStatus: 'online',
    },
    lenses: {
      PRO: {
        isActive: true,
        avatarOverrideUrl: null,
        headline: 'Full-Stack CS Student · Vue 3 & Quarkus',
        organization: 'Babeș-Bolyai University · Group 832',
        bio: 'Building Cliq — a multi-lens student collaboration platform. Interested in distributed systems, clean frontend architecture, and AI security.',
        availability: 'open-to-projects',
        skills: ['Vue 3', 'TypeScript', 'Java', 'Quarkus', 'PostgreSQL', 'Docker'],
        links: [
          { id: 'pro-link-1', label: 'GitHub', url: 'https://github.com' },
          { id: 'pro-link-2', label: 'LinkedIn', url: 'https://linkedin.com' },
        ],
      },
      SOCIAL: {
        isActive: true,
        avatarOverrideUrl: null,
        vibeStatus: 'Coffee & code around Cluj',
        bio: 'Always up for calisthenics, padel, board game nights, or trying a new specialty coffee spot.',
        interests: ['Calisthenics', 'Padel', 'Formula 1', 'Board Games', 'Specialty Coffee'],
        links: [{ id: 'social-link-1', label: 'Instagram', url: 'https://instagram.com' }],
      },
      DATE: {
        isActive: true,
        lookingFor: 'friends-first',
        bio: 'CS student who enjoys good conversations, spontaneous city walks, and cooking way too much pasta.',
        showUniversity: true,
        photos: [
          {
            id: 'date-photo-1',
            url:
              chatStore.currentUserAvatarUrl ||
              'https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=400&auto=format&fit=crop&q=80',
            caption: 'Golden hour walk',
          },
        ],
        prompts: [
          {
            id: 'date-prompt-1',
            question: 'Ideal Sunday',
            answer: 'Morning workout, specialty coffee, and a Formula 1 race in the afternoon.',
          },
          {
            id: 'date-prompt-2',
            question: 'Currently obsessed with',
            answer: 'Finding the best tiramisu spot in Cluj.',
          },
        ],
      },
    },
  });

  const isSaving = ref(false);
  const lastSavedAt = ref<number | null>(null);
  const saveError = ref<string | null>(null);

  const trackedBlobUrls = new Set<string>();

  const createImageBlobUrl = (file: File): ImageUploadResult => {
    if (!ALLOWED_PROFILE_IMAGE_MIMES.has(file.type.toLowerCase())) {
      return {
        ok: false,
        error: 'Please choose a valid image file (JPG, PNG, WebP, or GIF).',
      };
    }

    if (file.size > PROFILE_LIMITS.MAX_IMAGE_SIZE_BYTES) {
      return {
        ok: false,
        error: `Image must be smaller than ${PROFILE_LIMITS.MAX_IMAGE_SIZE_MB} MB.`,
      };
    }

    if (typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') {
      return { ok: false, error: 'Image previews are unavailable in this environment.' };
    }

    const url = URL.createObjectURL(file);
    trackedBlobUrls.add(url);
    return { ok: true, url };
  };

  const revokeUnusedBlobUrls = (activeDraft?: UserProfileState | null) => {
    if (trackedBlobUrls.size === 0 || typeof URL === 'undefined') return;
    const inUse = new Set<string>();
    collectBlobUrls(profile.value, inUse);
    collectBlobUrls(activeDraft, inUse);

    for (const url of trackedBlobUrls) {
      if (!inUse.has(url)) {
        URL.revokeObjectURL(url);
        trackedBlobUrls.delete(url);
      }
    }
  };

  const clearAllBlobUrls = () => {
    if (trackedBlobUrls.size === 0 || typeof URL === 'undefined') return;
    for (const url of trackedBlobUrls) {
      URL.revokeObjectURL(url);
    }
    trackedBlobUrls.clear();
  };

  const createDraftSnapshot = (): UserProfileState => cloneProfileState(profile.value);

  const getEffectiveAvatarForLens = (
    lens: ChatLens,
    source: UserProfileState = profile.value
  ): string | null => resolveEffectiveAvatarForLens(lens, source);

  const computeDirtySections = (draft: UserProfileState): ProfileDirtySections =>
    computeProfileDirtySections(draft, profile.value);

  const getProfileCompletion = (
    lens: ChatLens,
    source: UserProfileState = profile.value
  ): ProfileCompletionInfo => computeProfileCompletion(lens, source);

  const syncIdentityToChatStore = (saved: UserProfileState) => {
    chatStore.currentUserName = saved.core.fullName;
    chatStore.currentUsername = saved.core.username;
    chatStore.currentUserAvatarUrl = saved.core.defaultAvatarUrl;
  };

  const saveProfile = async (draft: UserProfileState): Promise<SaveProfileResult> => {
    if (isSaving.value) {
      return {
        ok: false,
        errors: { core: {}, PRO: {}, SOCIAL: {}, DATE: {} },
        firstInvalidLens: null,
        message: 'A save operation is already in progress.',
      };
    }

    saveError.value = null;

    const validation = validateProfileDraft(draft);
    if (!validation.isValid) {
      const message = 'Please fix the highlighted fields before saving.';
      saveError.value = message;
      return {
        ok: false,
        errors: validation.errors,
        firstInvalidLens: validation.firstInvalidLens,
        message,
      };
    }

    isSaving.value = true;
    try {
      const snapshot = cloneProfileState(draft);
      await new Promise((resolve) => setTimeout(resolve, 250));

      const sanitized = sanitizeProfileForSave(snapshot, profile.value.core);
      profile.value = sanitized;
      syncIdentityToChatStore(sanitized);
      revokeUnusedBlobUrls();
      lastSavedAt.value = Date.now();

      return { ok: true };
    } catch {
      const message = 'Failed to save profile changes. Please try again.';
      saveError.value = message;
      return {
        ok: false,
        errors: { core: {}, PRO: {}, SOCIAL: {}, DATE: {} },
        firstInvalidLens: null,
        message,
      };
    } finally {
      isSaving.value = false;
    }
  };

  return {
    profile,
    isSaving,
    lastSavedAt,
    saveError,

    createDraftSnapshot,
    getEffectiveAvatarForLens,
    computeDirtySections,
    getProfileCompletion,

    createImageBlobUrl,
    revokeUnusedBlobUrls,
    clearAllBlobUrls,
    saveProfile,
  };
});