// frontend/src/stores/useProfileStore.ts
import { defineStore } from 'pinia';
import { ref } from 'vue';
import { useChatStore } from './useChatStore';
import { sanitizeSafeUrl } from '../utils/url';
import type { ChatLens } from '../types/chat';
import {
  ALLOWED_PROFILE_IMAGE_MIMES,
  PROFILE_LIMITS,
  type DatePhoto,
  type DatePrompt,
  type ProfileCompletionInfo,
  type ProfileDirtySections,
  type ProfileLink,
  type ProfileValidationErrors,
  type ProfileValidationResult,
  type UserProfileState,
} from '../types/profile';

const USERNAME_RE = /^[a-zA-Z0-9](?:[a-zA-Z0-9._-]{1,28}[a-zA-Z0-9])?$/;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const HAS_SCHEME_RE = /^[a-zA-Z][a-zA-Z0-9+.-]*:/;

let localIdSeq = 0;

export const createProfileItemId = (prefix: string): string => {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `${prefix}-${crypto.randomUUID()}`;
  }
  return `${prefix}-${Date.now()}-${++localIdSeq}`;
};

/**
 * Normalizează și validează linkuri externe (acceptă și "github.com/user" -> "https://github.com/user"),
 * blocând strict schemele periculoase (javascript:, data:, vbscript:) și host-urile invalide.
 */
export const normalizeExternalUrl = (raw: string): string | null => {
  const trimmed = raw.trim();
  if (!trimmed) return null;

  const candidate = HAS_SCHEME_RE.test(trimmed) ? trimmed : `https://${trimmed}`;
  const safe = sanitizeSafeUrl(candidate);
  if (!safe) return null;

  try {
    const parsed = new URL(safe);
    if (!parsed.hostname.includes('.') && parsed.hostname !== 'localhost') {
      return null;
    }
    return parsed.href;
  } catch {
    return null;
  }
};

/**
 * Deep-clone pur și determinist, sigur inclusiv pe obiecte reactive Vue (Proxy),
 * unde structuredClone ar arunca DataCloneError.
 */
export const cloneProfileState = (source: UserProfileState): UserProfileState => ({
  core: {
    fullName: source.core.fullName,
    username: source.core.username,
    email: source.core.email,
    emailVerified: source.core.emailVerified,
    location: source.core.location,
    university: source.core.university,
    defaultAvatarUrl: source.core.defaultAvatarUrl,
    presenceStatus: source.core.presenceStatus,
  },
  lenses: {
    PRO: {
      isActive: source.lenses.PRO.isActive,
      avatarOverrideUrl: source.lenses.PRO.avatarOverrideUrl,
      headline: source.lenses.PRO.headline,
      organization: source.lenses.PRO.organization,
      bio: source.lenses.PRO.bio,
      availability: source.lenses.PRO.availability,
      skills: [...source.lenses.PRO.skills],
      links: source.lenses.PRO.links.map((l) => ({
        id: l.id,
        label: l.label,
        url: l.url,
      })),
    },
    SOCIAL: {
      isActive: source.lenses.SOCIAL.isActive,
      avatarOverrideUrl: source.lenses.SOCIAL.avatarOverrideUrl,
      vibeStatus: source.lenses.SOCIAL.vibeStatus,
      bio: source.lenses.SOCIAL.bio,
      interests: [...source.lenses.SOCIAL.interests],
      links: source.lenses.SOCIAL.links.map((l) => ({
        id: l.id,
        label: l.label,
        url: l.url,
      })),
    },
    DATE: {
      isActive: source.lenses.DATE.isActive,
      lookingFor: source.lenses.DATE.lookingFor,
      bio: source.lenses.DATE.bio,
      showUniversity: source.lenses.DATE.showUniversity,
      photos: source.lenses.DATE.photos.map((p) => ({
        id: p.id,
        url: p.url,
        ...(p.caption !== undefined ? { caption: p.caption } : {}),
      })),
      prompts: source.lenses.DATE.prompts.map((pr) => ({
        id: pr.id,
        question: pr.question,
        answer: pr.answer,
      })),
    },
  },
});

const sanitizeTags = (tags: readonly string[], maxCount: number): string[] => {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const raw of tags) {
    const cleaned = raw.trim().replace(/\s+/g, ' ').slice(0, PROFILE_LIMITS.MAX_TAG_LENGTH);
    if (!cleaned) continue;
    const key = cleaned.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    result.push(cleaned);
    if (result.length >= maxCount) break;
  }
  return result;
};

const sanitizeLinks = (links: readonly ProfileLink[]): ProfileLink[] =>
  links
    .map((link) => {
      const label = link.label.trim().slice(0, PROFILE_LIMITS.MAX_LINK_LABEL_LENGTH);
      const rawUrl = link.url.trim();
      const normalized = rawUrl ? normalizeExternalUrl(rawUrl) : null;
      return {
        id: link.id || createProfileItemId('link'),
        label,
        url: normalized ?? rawUrl,
      };
    })
    .filter((link) => link.label.length > 0 || link.url.length > 0)
    .slice(0, PROFILE_LIMITS.MAX_LINKS);

const sanitizePrompts = (prompts: readonly DatePrompt[]): DatePrompt[] =>
  prompts
    .map((p) => ({
      id: p.id || createProfileItemId('prompt'),
      question: p.question.trim().slice(0, PROFILE_LIMITS.MAX_PROMPT_QUESTION_LENGTH),
      answer: p.answer.trim().slice(0, PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH),
    }))
    .filter((p) => p.question.length > 0 || p.answer.length > 0)
    .slice(0, PROFILE_LIMITS.MAX_DATE_PROMPTS);

const sanitizePhotos = (photos: readonly DatePhoto[]): DatePhoto[] =>
  photos
    .map((photo) => {
      const safeUrl = sanitizeSafeUrl(photo.url, { allowBlob: true, allowRelative: true });
      if (!safeUrl) return null;
      const caption = photo.caption?.trim();
      return {
        id: photo.id || createProfileItemId('photo'),
        url: safeUrl,
        ...(caption ? { caption } : {}),
      } satisfies DatePhoto;
    })
    .filter((item): item is DatePhoto => item !== null)
    .slice(0, PROFILE_LIMITS.MAX_DATE_PHOTOS);

const validateLinksList = (links: readonly ProfileLink[]): string | undefined => {
  if (links.length > PROFILE_LIMITS.MAX_LINKS) {
    return `You can add at most ${PROFILE_LIMITS.MAX_LINKS} links.`;
  }
  for (const link of links) {
    const label = link.label.trim();
    const url = link.url.trim();
    if (!label && !url) continue;
    if (!label) return 'Every link needs a short label (e.g. GitHub, Portfolio).';
    if (!url || !normalizeExternalUrl(url)) {
      return `Please enter a valid URL for "${label}".`;
    }
  }
  return undefined;
};

export const validateProfileDraft = (draft: UserProfileState): ProfileValidationResult => {
  const errors: ProfileValidationErrors = {
    core: {},
    PRO: {},
    SOCIAL: {},
    DATE: {},
  };

  // --- CORE ---
  const fullName = draft.core.fullName.trim();
  if (fullName.length < PROFILE_LIMITS.MIN_NAME_LENGTH) {
    errors.core.fullName = `Name must be at least ${PROFILE_LIMITS.MIN_NAME_LENGTH} characters.`;
  } else if (fullName.length > PROFILE_LIMITS.MAX_NAME_LENGTH) {
    errors.core.fullName = `Name cannot exceed ${PROFILE_LIMITS.MAX_NAME_LENGTH} characters.`;
  }

  const cleanUsername = draft.core.username.trim().replace(/^@/, '');
  if (!cleanUsername) {
    errors.core.username = 'Username is required.';
  } else if (
    cleanUsername.length < PROFILE_LIMITS.MIN_USERNAME_LENGTH ||
    cleanUsername.length > PROFILE_LIMITS.MAX_USERNAME_LENGTH ||
    !USERNAME_RE.test(cleanUsername)
  ) {
    errors.core.username =
      'Use 3–30 letters, numbers, dots, underscores, or hyphens (no leading/trailing symbols).';
  }

  const email = draft.core.email.trim();
  if (!email || !EMAIL_RE.test(email)) {
    errors.core.email = 'Please enter a valid email address.';
  }

  if (draft.core.location.trim().length > PROFILE_LIMITS.MAX_LOCATION_LENGTH) {
    errors.core.location = `Location cannot exceed ${PROFILE_LIMITS.MAX_LOCATION_LENGTH} characters.`;
  }

  if (draft.core.university.trim().length > PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH) {
    errors.core.university = `University cannot exceed ${PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH} characters.`;
  }

  // --- PRO ---
  const pro = draft.lenses.PRO;
  const headline = pro.headline.trim();
  if (pro.isActive && headline.length < 2) {
    errors.PRO.headline = 'Add a short headline so peers know what you do.';
  } else if (headline.length > PROFILE_LIMITS.MAX_HEADLINE_LENGTH) {
    errors.PRO.headline = `Headline cannot exceed ${PROFILE_LIMITS.MAX_HEADLINE_LENGTH} characters.`;
  }

  if (pro.organization.trim().length > PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH) {
    errors.PRO.organization = `Organization cannot exceed ${PROFILE_LIMITS.MAX_ORGANIZATION_LENGTH} characters.`;
  }

  if (pro.bio.trim().length > PROFILE_LIMITS.MAX_BIO_LENGTH) {
    errors.PRO.bio = `Bio cannot exceed ${PROFILE_LIMITS.MAX_BIO_LENGTH} characters.`;
  }

  if (pro.skills.length > PROFILE_LIMITS.MAX_SKILLS) {
    errors.PRO.skills = `Select up to ${PROFILE_LIMITS.MAX_SKILLS} skills.`;
  }

  const proLinksError = validateLinksList(pro.links);
  if (proLinksError) errors.PRO.links = proLinksError;

  // --- SOCIAL ---
  const social = draft.lenses.SOCIAL;
  if (social.vibeStatus.trim().length > PROFILE_LIMITS.MAX_VIBE_LENGTH) {
    errors.SOCIAL.vibeStatus = `Status cannot exceed ${PROFILE_LIMITS.MAX_VIBE_LENGTH} characters.`;
  }

  if (social.bio.trim().length > PROFILE_LIMITS.MAX_BIO_LENGTH) {
    errors.SOCIAL.bio = `Bio cannot exceed ${PROFILE_LIMITS.MAX_BIO_LENGTH} characters.`;
  }

  if (social.interests.length > PROFILE_LIMITS.MAX_INTERESTS) {
    errors.SOCIAL.interests = `Select up to ${PROFILE_LIMITS.MAX_INTERESTS} interests.`;
  }

  const socialLinksError = validateLinksList(social.links);
  if (socialLinksError) errors.SOCIAL.links = socialLinksError;

  // --- DATE ---
  const date = draft.lenses.DATE;
  if (date.bio.trim().length > PROFILE_LIMITS.MAX_BIO_LENGTH) {
    errors.DATE.bio = `Bio cannot exceed ${PROFILE_LIMITS.MAX_BIO_LENGTH} characters.`;
  }

  if (date.photos.length > PROFILE_LIMITS.MAX_DATE_PHOTOS) {
    errors.DATE.photos = `You can upload up to ${PROFILE_LIMITS.MAX_DATE_PHOTOS} photos.`;
  } else if (date.isActive && date.photos.length === 0 && !draft.core.defaultAvatarUrl) {
    errors.DATE.photos = 'Add at least one photo (or a default avatar) while Date lens is active.';
  }

  if (date.prompts.length > PROFILE_LIMITS.MAX_DATE_PROMPTS) {
    errors.DATE.prompts = `You can add up to ${PROFILE_LIMITS.MAX_DATE_PROMPTS} prompts.`;
  } else {
    for (const prompt of date.prompts) {
      const q = prompt.question.trim();
      const a = prompt.answer.trim();
      if (!q && !a) continue;
      if (!q || !a) {
        errors.DATE.prompts = 'Each prompt needs both a question and an answer.';
        break;
      }
      if (a.length > PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH) {
        errors.DATE.prompts = `Prompt answers cannot exceed ${PROFILE_LIMITS.MAX_PROMPT_ANSWER_LENGTH} characters.`;
        break;
      }
    }
  }

  const errorCounts = {
    core: Object.keys(errors.core).length,
    PRO: Object.keys(errors.PRO).length,
    SOCIAL: Object.keys(errors.SOCIAL).length,
    DATE: Object.keys(errors.DATE).length,
  };

  const isValid =
    errorCounts.core === 0 &&
    errorCounts.PRO === 0 &&
    errorCounts.SOCIAL === 0 &&
    errorCounts.DATE === 0;

  const firstInvalidLens: ChatLens | null =
    errorCounts.PRO > 0
      ? 'PRO'
      : errorCounts.SOCIAL > 0
        ? 'SOCIAL'
        : errorCounts.DATE > 0
          ? 'DATE'
          : null;

  return { isValid, errors, errorCounts, firstInvalidLens };
};

const sanitizeProfileForSave = (draft: UserProfileState): UserProfileState => ({
  core: {
    fullName: draft.core.fullName.trim(),
    username: draft.core.username.trim().replace(/^@/, '').toLowerCase(),
    email: draft.core.email.trim().toLowerCase(),
    emailVerified: draft.core.emailVerified,
    location: draft.core.location.trim(),
    university: draft.core.university.trim(),
    defaultAvatarUrl: sanitizeSafeUrl(draft.core.defaultAvatarUrl, {
      allowBlob: true,
      allowRelative: true,
    }),
    presenceStatus: draft.core.presenceStatus,
  },
  lenses: {
    PRO: {
      isActive: draft.lenses.PRO.isActive,
      avatarOverrideUrl: sanitizeSafeUrl(draft.lenses.PRO.avatarOverrideUrl, {
        allowBlob: true,
        allowRelative: true,
      }),
      headline: draft.lenses.PRO.headline.trim(),
      organization: draft.lenses.PRO.organization.trim(),
      bio: draft.lenses.PRO.bio.trim(),
      availability: draft.lenses.PRO.availability,
      skills: sanitizeTags(draft.lenses.PRO.skills, PROFILE_LIMITS.MAX_SKILLS),
      links: sanitizeLinks(draft.lenses.PRO.links),
    },
    SOCIAL: {
      isActive: draft.lenses.SOCIAL.isActive,
      avatarOverrideUrl: sanitizeSafeUrl(draft.lenses.SOCIAL.avatarOverrideUrl, {
        allowBlob: true,
        allowRelative: true,
      }),
      vibeStatus: draft.lenses.SOCIAL.vibeStatus.trim(),
      bio: draft.lenses.SOCIAL.bio.trim(),
      interests: sanitizeTags(draft.lenses.SOCIAL.interests, PROFILE_LIMITS.MAX_INTERESTS),
      links: sanitizeLinks(draft.lenses.SOCIAL.links),
    },
    DATE: {
      isActive: draft.lenses.DATE.isActive,
      lookingFor: draft.lenses.DATE.lookingFor,
      bio: draft.lenses.DATE.bio.trim(),
      showUniversity: draft.lenses.DATE.showUniversity,
      photos: sanitizePhotos(draft.lenses.DATE.photos),
      prompts: sanitizePrompts(draft.lenses.DATE.prompts),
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
  | { ok: false; errors: ProfileValidationErrors; firstInvalidLens: ChatLens | null; message: string };

export const useProfileStore = defineStore('profile', () => {
  const chatStore = useChatStore();

  // ==========================================
  // 1. STATE INITIAL (Aliniat cu useChatStore)
  // ==========================================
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
        links: [
          { id: 'social-link-1', label: 'Instagram', url: 'https://instagram.com' },
        ],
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

  // ==========================================
  // 2. MANAGEMENT BLOB URL-URI (Zero memory leaks între draft și save)
  // ==========================================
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

  /**
   * Revocă toate Blob URL-urile create de store care nu mai sunt referențiate
   * nici în profilul salvat, nici în draft-ul activ (dacă există).
   */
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

  // ==========================================
  // 3. SELECTORI & HELPERE DE DRAFT
  // ==========================================
  const createDraftSnapshot = (): UserProfileState => cloneProfileState(profile.value);

  const getEffectiveAvatarForLens = (
    lens: ChatLens,
    source: UserProfileState = profile.value
  ): string | null => {
    if (lens === 'PRO') {
      return source.lenses.PRO.avatarOverrideUrl ?? source.core.defaultAvatarUrl;
    }
    if (lens === 'SOCIAL') {
      return source.lenses.SOCIAL.avatarOverrideUrl ?? source.core.defaultAvatarUrl;
    }
    return source.lenses.DATE.photos[0]?.url ?? source.core.defaultAvatarUrl;
  };

  const computeDirtySections = (draft: UserProfileState): ProfileDirtySections => {
    const saved = profile.value;
    const core = JSON.stringify(draft.core) !== JSON.stringify(saved.core);
    const PRO = JSON.stringify(draft.lenses.PRO) !== JSON.stringify(saved.lenses.PRO);
    const SOCIAL = JSON.stringify(draft.lenses.SOCIAL) !== JSON.stringify(saved.lenses.SOCIAL);
    const DATE = JSON.stringify(draft.lenses.DATE) !== JSON.stringify(saved.lenses.DATE);

    return {
      core,
      PRO,
      SOCIAL,
      DATE,
      any: core || PRO || SOCIAL || DATE,
    };
  };

  const getProfileCompletion = (
    lens: ChatLens,
    source: UserProfileState = profile.value
  ): ProfileCompletionInfo => {
    const checks: Array<{ done: boolean; hint: string }> = [
      { done: Boolean(source.core.fullName.trim()), hint: 'Add your name' },
      { done: Boolean(getEffectiveAvatarForLens(lens, source)), hint: 'Upload a profile photo' },
    ];

    if (lens === 'PRO') {
      const p = source.lenses.PRO;
      checks.push(
        { done: p.headline.trim().length >= 5, hint: 'Write a Pro headline' },
        { done: p.bio.trim().length >= 20, hint: 'Add a short professional bio' },
        { done: p.skills.length >= 3, hint: 'Add at least 3 skills' },
        { done: p.links.some((l) => Boolean(l.url.trim())), hint: 'Add a GitHub or portfolio link' }
      );
    } else if (lens === 'SOCIAL') {
      const s = source.lenses.SOCIAL;
      checks.push(
        { done: s.vibeStatus.trim().length > 0, hint: 'Set a vibe status' },
        { done: s.bio.trim().length >= 15, hint: 'Write a short Social bio' },
        { done: s.interests.length >= 3, hint: 'Pick at least 3 interests' },
        { done: Boolean(source.core.location.trim()), hint: 'Add your city' }
      );
    } else {
      const d = source.lenses.DATE;
      checks.push(
        { done: d.photos.length >= 2, hint: 'Add at least 2 photos' },
        { done: d.bio.trim().length >= 20, hint: 'Write a Date bio' },
        {
          done: d.prompts.some((pr) => pr.question.trim().length > 0 && pr.answer.trim().length > 0),
          hint: 'Answer at least 1 profile prompt',
        },
        { done: Boolean(source.core.location.trim()), hint: 'Add your city' }
      );
    }

    const completed = checks.filter((c) => c.done).length;
    return {
      percentage: Math.round((completed / checks.length) * 100),
      missingHints: checks.filter((c) => !c.done).map((c) => c.hint),
    };
  };

  // ==========================================
  // 4. SALVARE + SINCRONIZARE CU useChatStore
  // ==========================================
  const syncIdentityToChatStore = (saved: UserProfileState) => {
    chatStore.currentUserName = saved.core.fullName;
    chatStore.currentUsername = saved.core.username;
    chatStore.currentUserAvatarUrl = saved.core.defaultAvatarUrl;
  };

  const saveProfile = async (draft: UserProfileState): Promise<SaveProfileResult> => {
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
      // TODO: Înlocuiește cu apelul real API (ex. await api.put('/users/me/profile', payload))
      await new Promise((resolve) => setTimeout(resolve, 250));

      const sanitized = sanitizeProfileForSave(draft);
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
    // State
    profile,
    isSaving,
    lastSavedAt,
    saveError,

    // Selectors & Helpers
    createDraftSnapshot,
    getEffectiveAvatarForLens,
    computeDirtySections,
    getProfileCompletion,

    // Blob management & Actions
    createImageBlobUrl,
    revokeUnusedBlobUrls,
    saveProfile,
  };
});