import { defineStore } from 'pinia';
import { ref } from 'vue';
import { getApiErrorMessage, isApiError } from '../services/api';
import { mediaService } from '../services/mediaService';
import {
  buildDateUpdatePayload,
  buildProUpdatePayload,
  buildSocialUpdatePayload,
  mapBackendToUserProfileState,
  profileService,
  splitFullName,
  type BackendProfileDto,
  type BackendUserDto,
} from '../services/profileService';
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

const createEmptyProfileState = (): UserProfileState => ({
  core: {
    fullName: '',
    username: '',
    email: '',
    emailVerified: false,
    location: '',
    university: '',
    defaultAvatarUrl: null,
    presenceStatus: 'online',
  },
  lenses: {
    PRO: {
      isActive: true,
      avatarOverrideUrl: null,
      headline: '',
      organization: '',
      bio: '',
      availability: 'open-to-projects',
      skills: [],
      links: [],
    },
    SOCIAL: {
      isActive: true,
      avatarOverrideUrl: null,
      vibeStatus: '',
      bio: '',
      interests: [],
      links: [],
    },
    DATE: {
      isActive: true,
      lookingFor: 'figuring-it-out',
      bio: '',
      showUniversity: true,
      photos: [],
      prompts: [],
    },
  },
});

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

  const profile = ref<UserProfileState>(createEmptyProfileState());
  const rawUser = ref<BackendUserDto | null>(null);
  const rawProfiles = ref<BackendProfileDto[]>([]);

  const isLoading = ref(false);
  const hasLoaded = ref(false);
  const loadError = ref<string | null>(null);
  const lastLoadedAt = ref<number | null>(null);

  const isSaving = ref(false);
  const lastSavedAt = ref<number | null>(null);
  const saveError = ref<string | null>(null);

  const trackedBlobUrls = new Set<string>();
  const pendingFilesByBlobUrl = new Map<string, File>();

  let fetchSeq = 0;
  let inFlightFetch: Promise<boolean> | null = null;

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
    pendingFilesByBlobUrl.set(url, file);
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
        pendingFilesByBlobUrl.delete(url);
      }
    }
  };

  const clearAllBlobUrls = () => {
    if (trackedBlobUrls.size > 0 && typeof URL !== 'undefined') {
      for (const url of trackedBlobUrls) {
        URL.revokeObjectURL(url);
      }
    }
    trackedBlobUrls.clear();
    pendingFilesByBlobUrl.clear();
  };

  const syncIdentityToChatStore = (saved: UserProfileState) => {
    chatStore.currentUserName = saved.core.fullName || saved.core.username;
    chatStore.currentUsername = saved.core.username;
    chatStore.currentUserAvatarUrl = saved.core.defaultAvatarUrl;
  };

  const fetchProfile = async (force = false): Promise<boolean> => {
    if (!force && hasLoaded.value) return true;
    if (!force && inFlightFetch) return inFlightFetch;

    const seq = ++fetchSeq;
    isLoading.value = true;
    loadError.value = null;

    const run = (async (): Promise<boolean> => {
      try {
        const result = await profileService.fetchMyProfileState();
        if (seq !== fetchSeq) return false;

        rawUser.value = result.user;
        rawProfiles.value = result.profiles;
        profile.value = result.state;
        syncIdentityToChatStore(result.state);
        hasLoaded.value = true;
        lastLoadedAt.value = Date.now();
        return true;
      } catch (err) {
        if (seq !== fetchSeq) return false;
        loadError.value = getApiErrorMessage(err, 'Could not load your profile.');
        return false;
      } finally {
        if (seq === fetchSeq) {
          isLoading.value = false;
          inFlightFetch = null;
        }
      }
    })();

    inFlightFetch = run;
    return run;
  };

  const resetProfile = () => {
    fetchSeq += 1;
    inFlightFetch = null;
    clearAllBlobUrls();
    profile.value = createEmptyProfileState();
    rawUser.value = null;
    rawProfiles.value = [];
    isLoading.value = false;
    hasLoaded.value = false;
    loadError.value = null;
    lastLoadedAt.value = null;
    isSaving.value = false;
    lastSavedAt.value = null;
    saveError.value = null;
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

  const resolvePendingUploads = async (
    sanitized: UserProfileState
  ): Promise<UserProfileState> => {
    const blobsToUpload = new Set<string>();
    collectBlobUrls(sanitized, blobsToUpload);

    if (blobsToUpload.size === 0) return sanitized;

    const uploadedUrlMap = new Map<string, string>();
    await Promise.all(
      Array.from(blobsToUpload).map(async (blobUrl) => {
        const file = pendingFilesByBlobUrl.get(blobUrl);
        if (!file) {
          throw new Error('Selected image is no longer available. Please re-upload it.');
        }
        const asset = await mediaService.upload(file);
        uploadedUrlMap.set(blobUrl, asset.url);
      })
    );

    const replace = (url: string | null): string | null =>
      url && uploadedUrlMap.has(url) ? (uploadedUrlMap.get(url) ?? url) : url;

    return {
      core: {
        ...sanitized.core,
        defaultAvatarUrl: replace(sanitized.core.defaultAvatarUrl),
      },
      lenses: {
        PRO: {
          ...sanitized.lenses.PRO,
          avatarOverrideUrl: replace(sanitized.lenses.PRO.avatarOverrideUrl),
        },
        SOCIAL: {
          ...sanitized.lenses.SOCIAL,
          avatarOverrideUrl: replace(sanitized.lenses.SOCIAL.avatarOverrideUrl),
        },
        DATE: {
          ...sanitized.lenses.DATE,
          photos: sanitized.lenses.DATE.photos.map((photo) => ({
            ...photo,
            url: uploadedUrlMap.get(photo.url) ?? photo.url,
          })),
        },
      },
    };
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

    const dirty = computeProfileDirtySections(draft, profile.value);
    if (!dirty.any) {
      return { ok: true };
    }

    isSaving.value = true;
    try {
      const snapshot = cloneProfileState(draft);
      const sanitized = sanitizeProfileForSave(snapshot, profile.value.core);
      const resolved = await resolvePendingUploads(sanitized);

      const previousCore = profile.value.core;
      const tasks: Promise<void>[] = [];

      let latestUser = rawUser.value;
      const updatedProfilesByLens = new Map<ChatLens, BackendProfileDto>(
        rawProfiles.value.map((p) => [p.profileType, p])
      );

      if (dirty.core) {
        const coreFieldsChanged =
          resolved.core.fullName !== previousCore.fullName ||
          resolved.core.username !== previousCore.username ||
          resolved.core.location !== previousCore.location ||
          resolved.core.university !== previousCore.university ||
          (resolved.core.defaultAvatarUrl ?? '') !== (previousCore.defaultAvatarUrl ?? '');

        if (coreFieldsChanged) {
          const { firstName, lastName } = splitFullName(resolved.core.fullName);
          tasks.push(
            profileService
              .updateMyUser({
                username: resolved.core.username,
                firstName,
                lastName,
                avatarUrl: resolved.core.defaultAvatarUrl ?? '',
                university: resolved.core.university,
                city: resolved.core.location,
              })
              .then((u) => {
                latestUser = u;
              })
          );
        }

        if (resolved.core.presenceStatus !== previousCore.presenceStatus) {
          tasks.push(
            profileService
              .updateMyPresenceStatus(resolved.core.presenceStatus)
              .then((u) => {
                latestUser = u;
              })
          );
        }
      }

      if (dirty.PRO) {
        tasks.push(
          profileService
            .updateMyLensProfile('PRO', buildProUpdatePayload(resolved.lenses.PRO))
            .then((dto) => {
              updatedProfilesByLens.set('PRO', dto);
            })
        );
      }

      if (dirty.SOCIAL) {
        tasks.push(
          profileService
            .updateMyLensProfile('SOCIAL', buildSocialUpdatePayload(resolved.lenses.SOCIAL))
            .then((dto) => {
              updatedProfilesByLens.set('SOCIAL', dto);
            })
        );
      }

      if (dirty.DATE) {
        tasks.push(
          profileService
            .updateMyLensProfile('DATE', buildDateUpdatePayload(resolved.lenses.DATE))
            .then((dto) => {
              updatedProfilesByLens.set('DATE', dto);
            })
        );
      }

      await Promise.all(tasks);

      if (latestUser && updatedProfilesByLens.size >= 3) {
        const nextProfiles = Array.from(updatedProfilesByLens.values());
        rawUser.value = latestUser;
        rawProfiles.value = nextProfiles;
        const authoritativeState = mapBackendToUserProfileState(latestUser, nextProfiles);
        profile.value = authoritativeState;
        syncIdentityToChatStore(authoritativeState);
      } else {
        await fetchProfile(true);
      }

      revokeUnusedBlobUrls();
      hasLoaded.value = true;
      lastSavedAt.value = Date.now();

      return { ok: true };
    } catch (err) {
      const message = getApiErrorMessage(
        err,
        'Failed to save profile changes. Please try again.'
      );
      saveError.value = message;

      const serverErrors: ProfileValidationErrors = {
        core: {},
        PRO: {},
        SOCIAL: {},
        DATE: {},
      };
      if (isApiError(err) && err.status === 409 && /username/i.test(message)) {
        serverErrors.core.username = message;
      }

      return {
        ok: false,
        errors: serverErrors,
        firstInvalidLens: null,
        message,
      };
    } finally {
      isSaving.value = false;
    }
  };

  return {
    profile,
    isLoading,
    hasLoaded,
    loadError,
    lastLoadedAt,
    isSaving,
    lastSavedAt,
    saveError,

    fetchProfile,
    resetProfile,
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