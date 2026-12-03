import { sanitizeSafeUrl } from './url';
import type { ChatLens } from '../types/chat';
import {
  PROFILE_LIMITS,
  type CoreProfile,
  type DateLensProfile,
  type DatePhoto,
  type DatePrompt,
  type ProLensProfile,
  type ProfileCompletionInfo,
  type ProfileDirtySections,
  type ProfileLink,
  type ProfileValidationErrors,
  type ProfileValidationResult,
  type SocialLensProfile,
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

export const normalizeExternalUrl = (raw: string): string | null => {
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > PROFILE_LIMITS.MAX_LINK_URL_LENGTH) return null;

  const candidate = HAS_SCHEME_RE.test(trimmed) ? trimmed : `https://${trimmed}`;
  const safe = sanitizeSafeUrl(candidate);
  if (!safe || safe.length > PROFILE_LIMITS.MAX_LINK_URL_LENGTH) return null;

  try {
    const parsed = new URL(safe);
    const host = parsed.hostname;
    if (!host || host.startsWith('.') || host.endsWith('.')) return null;
    if (!host.includes('.') && host !== 'localhost') return null;
    return parsed.href;
  } catch {
    return null;
  }
};

export const cleanProfileTag = (
  raw: string,
  maxLength: number = PROFILE_LIMITS.MAX_TAG_LENGTH
): string =>
  Array.from(raw.normalize('NFC').trim().replace(/\s+/g, ' '))
    .slice(0, maxLength)
    .join('')
    .trimEnd();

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
    const cleaned = cleanProfileTag(raw);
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
      const rawUrl = link.url.trim().slice(0, PROFILE_LIMITS.MAX_LINK_URL_LENGTH);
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
      const caption = photo.caption?.trim().slice(0, PROFILE_LIMITS.MAX_PHOTO_CAPTION_LENGTH);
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
    if (label.length > PROFILE_LIMITS.MAX_LINK_LABEL_LENGTH) {
      return `Link labels cannot exceed ${PROFILE_LIMITS.MAX_LINK_LABEL_LENGTH} characters.`;
    }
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

  const fullName = draft.core.fullName.trim();
  if (fullName.length < PROFILE_LIMITS.MIN_NAME_LENGTH) {
    errors.core.fullName = `Name must be at least ${PROFILE_LIMITS.MIN_NAME_LENGTH} characters.`;
  } else if (fullName.length > PROFILE_LIMITS.MAX_NAME_LENGTH) {
    errors.core.fullName = `Name cannot exceed ${PROFILE_LIMITS.MAX_NAME_LENGTH} characters.`;
  }

  const cleanUsername = draft.core.username.trim().replace(/^@+/, '');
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
  if (!email || email.length > PROFILE_LIMITS.MAX_EMAIL_LENGTH || !EMAIL_RE.test(email)) {
    errors.core.email = 'Please enter a valid email address.';
  }

  if (draft.core.location.trim().length > PROFILE_LIMITS.MAX_LOCATION_LENGTH) {
    errors.core.location = `Location cannot exceed ${PROFILE_LIMITS.MAX_LOCATION_LENGTH} characters.`;
  }

  if (draft.core.university.trim().length > PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH) {
    errors.core.university = `University cannot exceed ${PROFILE_LIMITS.MAX_UNIVERSITY_LENGTH} characters.`;
  }

  const pro = draft.lenses.PRO;
  const headline = pro.headline.trim();
  if (pro.isActive && headline.length < PROFILE_LIMITS.MIN_HEADLINE_LENGTH) {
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

  const date = draft.lenses.DATE;
  if (date.bio.trim().length > PROFILE_LIMITS.MAX_BIO_LENGTH) {
    errors.DATE.bio = `Bio cannot exceed ${PROFILE_LIMITS.MAX_BIO_LENGTH} characters.`;
  }

  const safeDefaultAvatar = sanitizeSafeUrl(draft.core.defaultAvatarUrl, {
    allowBlob: true,
    allowRelative: true,
  });
  const validDatePhotosCount = date.photos.filter((p) =>
    Boolean(sanitizeSafeUrl(p.url, { allowBlob: true, allowRelative: true }))
  ).length;

  if (date.photos.length > PROFILE_LIMITS.MAX_DATE_PHOTOS) {
    errors.DATE.photos = `You can upload up to ${PROFILE_LIMITS.MAX_DATE_PHOTOS} photos.`;
  } else if (date.isActive && validDatePhotosCount === 0 && !safeDefaultAvatar) {
    errors.DATE.photos = 'Add at least one photo (or a default avatar) while Date lens is active.';
  } else if (
    date.photos.some(
      (p) => (p.caption?.trim().length ?? 0) > PROFILE_LIMITS.MAX_PHOTO_CAPTION_LENGTH
    )
  ) {
    errors.DATE.photos = `Photo captions cannot exceed ${PROFILE_LIMITS.MAX_PHOTO_CAPTION_LENGTH} characters.`;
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
      if (q.length > PROFILE_LIMITS.MAX_PROMPT_QUESTION_LENGTH) {
        errors.DATE.prompts = `Prompt questions cannot exceed ${PROFILE_LIMITS.MAX_PROMPT_QUESTION_LENGTH} characters.`;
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

export const sanitizeProfileForSave = (
  draft: UserProfileState,
  savedCore?: Pick<CoreProfile, 'email' | 'emailVerified'>
): UserProfileState => {
  const normalizedEmail = draft.core.email.trim().toLowerCase();
  const previousEmail = savedCore?.email.trim().toLowerCase();
  const emailChanged = previousEmail !== undefined && normalizedEmail !== previousEmail;
  const emailVerified = Boolean(
    normalizedEmail && !emailChanged && (savedCore ? savedCore.emailVerified : draft.core.emailVerified)
  );

  return {
    core: {
      fullName: draft.core.fullName.trim(),
      username: draft.core.username.trim().replace(/^@+/, '').toLowerCase(),
      email: normalizedEmail,
      emailVerified,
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
  };
};

export const getEffectiveAvatarForLens = (
  lens: ChatLens,
  source: UserProfileState
): string | null => {
  const safeDefault = sanitizeSafeUrl(source.core.defaultAvatarUrl, {
    allowBlob: true,
    allowRelative: true,
  });

  if (lens === 'PRO') {
    return (
      sanitizeSafeUrl(source.lenses.PRO.avatarOverrideUrl, {
        allowBlob: true,
        allowRelative: true,
      }) ?? safeDefault
    );
  }
  if (lens === 'SOCIAL') {
    return (
      sanitizeSafeUrl(source.lenses.SOCIAL.avatarOverrideUrl, {
        allowBlob: true,
        allowRelative: true,
      }) ?? safeDefault
    );
  }

  for (const photo of source.lenses.DATE.photos) {
    const safePhoto = sanitizeSafeUrl(photo.url, { allowBlob: true, allowRelative: true });
    if (safePhoto) return safePhoto;
  }
  return safeDefault;
};

const areStringArraysEqual = (a: readonly string[], b: readonly string[]): boolean =>
  a.length === b.length && a.every((val, idx) => val === b[idx]);

const areLinksEqual = (a: readonly ProfileLink[], b: readonly ProfileLink[]): boolean =>
  a.length === b.length &&
  a.every((item, idx) => {
    const other = b[idx];
    return Boolean(other && item.id === other.id && item.label === other.label && item.url === other.url);
  });

const arePhotosEqual = (a: readonly DatePhoto[], b: readonly DatePhoto[]): boolean =>
  a.length === b.length &&
  a.every((item, idx) => {
    const other = b[idx];
    return Boolean(
      other &&
        item.id === other.id &&
        item.url === other.url &&
        (item.caption ?? '') === (other.caption ?? '')
    );
  });

const arePromptsEqual = (a: readonly DatePrompt[], b: readonly DatePrompt[]): boolean =>
  a.length === b.length &&
  a.every((item, idx) => {
    const other = b[idx];
    return Boolean(
      other &&
        item.id === other.id &&
        item.question === other.question &&
        item.answer === other.answer
    );
  });

const isCoreEqual = (a: CoreProfile, b: CoreProfile): boolean =>
  a.fullName === b.fullName &&
  a.username === b.username &&
  a.email === b.email &&
  a.emailVerified === b.emailVerified &&
  a.location === b.location &&
  a.university === b.university &&
  (a.defaultAvatarUrl ?? '') === (b.defaultAvatarUrl ?? '') &&
  a.presenceStatus === b.presenceStatus;

const isProEqual = (a: ProLensProfile, b: ProLensProfile): boolean =>
  a.isActive === b.isActive &&
  (a.avatarOverrideUrl ?? '') === (b.avatarOverrideUrl ?? '') &&
  a.headline === b.headline &&
  a.organization === b.organization &&
  a.bio === b.bio &&
  a.availability === b.availability &&
  areStringArraysEqual(a.skills, b.skills) &&
  areLinksEqual(a.links, b.links);

const isSocialEqual = (a: SocialLensProfile, b: SocialLensProfile): boolean =>
  a.isActive === b.isActive &&
  (a.avatarOverrideUrl ?? '') === (b.avatarOverrideUrl ?? '') &&
  a.vibeStatus === b.vibeStatus &&
  a.bio === b.bio &&
  areStringArraysEqual(a.interests, b.interests) &&
  areLinksEqual(a.links, b.links);

const isDateEqual = (a: DateLensProfile, b: DateLensProfile): boolean =>
  a.isActive === b.isActive &&
  a.lookingFor === b.lookingFor &&
  a.bio === b.bio &&
  a.showUniversity === b.showUniversity &&
  arePhotosEqual(a.photos, b.photos) &&
  arePromptsEqual(a.prompts, b.prompts);

export const computeProfileDirtySections = (
  draft: UserProfileState,
  saved: UserProfileState
): ProfileDirtySections => {
  const core = !isCoreEqual(draft.core, saved.core);
  const PRO = !isProEqual(draft.lenses.PRO, saved.lenses.PRO);
  const SOCIAL = !isSocialEqual(draft.lenses.SOCIAL, saved.lenses.SOCIAL);
  const DATE = !isDateEqual(draft.lenses.DATE, saved.lenses.DATE);

  return {
    core,
    PRO,
    SOCIAL,
    DATE,
    any: core || PRO || SOCIAL || DATE,
  };
};

export const computeProfileCompletion = (
  lens: ChatLens,
  source: UserProfileState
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
      {
        done: p.links.some((l) => Boolean(normalizeExternalUrl(l.url))),
        hint: 'Add a GitHub or portfolio link',
      }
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
    const validPhotos = d.photos.filter((p) =>
      Boolean(sanitizeSafeUrl(p.url, { allowBlob: true, allowRelative: true }))
    ).length;
    checks.push(
      { done: validPhotos >= 2, hint: 'Add at least 2 photos' },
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