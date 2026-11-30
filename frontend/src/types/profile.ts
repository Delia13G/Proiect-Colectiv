// frontend/src/types/profile.ts
import type { ChatLens, ChatPresenceStatus } from './chat';

export type ProAvailability =
  | 'open-to-projects'
  | 'open-to-internships'
  | 'open-to-mentoring'
  | 'focused';

export type DateLookingFor =
  | 'relationship'
  | 'casual'
  | 'friends-first'
  | 'figuring-it-out';

export interface ProfileLink {
  id: string;
  label: string;
  url: string;
}

export interface DatePhoto {
  id: string;
  url: string;
  caption?: string;
}

export interface DatePrompt {
  id: string;
  question: string;
  answer: string;
}

export interface CoreProfile {
  fullName: string;
  username: string;
  email: string;
  emailVerified: boolean;
  location: string;
  university: string;
  defaultAvatarUrl: string | null;
  presenceStatus: ChatPresenceStatus;
}

export interface ProLensProfile {
  isActive: boolean;
  avatarOverrideUrl: string | null;
  headline: string;
  organization: string;
  bio: string;
  availability: ProAvailability;
  skills: string[];
  links: ProfileLink[];
}

export interface SocialLensProfile {
  isActive: boolean;
  avatarOverrideUrl: string | null;
  vibeStatus: string;
  bio: string;
  interests: string[];
  links: ProfileLink[];
}

export interface DateLensProfile {
  isActive: boolean;
  lookingFor: DateLookingFor;
  bio: string;
  photos: DatePhoto[];
  prompts: DatePrompt[];
  showUniversity: boolean;
}

export interface UserProfileState {
  core: CoreProfile;
  lenses: {
    PRO: ProLensProfile;
    SOCIAL: SocialLensProfile;
    DATE: DateLensProfile;
  };
}

export type ProfileSectionKey = 'core' | ChatLens;

export interface ProfileValidationErrors {
  core: Partial<Record<'fullName' | 'username' | 'email' | 'location' | 'university', string>>;
  PRO: Partial<Record<'headline' | 'organization' | 'bio' | 'skills' | 'links', string>>;
  SOCIAL: Partial<Record<'vibeStatus' | 'bio' | 'interests' | 'links', string>>;
  DATE: Partial<Record<'bio' | 'photos' | 'prompts', string>>;
}

export interface ProfileValidationResult {
  isValid: boolean;
  errors: ProfileValidationErrors;
  errorCounts: Record<ProfileSectionKey, number>;
  firstInvalidLens: ChatLens | null;
}

export interface ProfileDirtySections {
  core: boolean;
  PRO: boolean;
  SOCIAL: boolean;
  DATE: boolean;
  any: boolean;
}

export interface ProfileCompletionInfo {
  percentage: number;
  missingHints: string[];
}

export interface ProfileOption<T extends string> {
  readonly value: T;
  readonly label: string;
  readonly description?: string;
}

// ==========================================
// LIMITE & CONSTANTE UNICE (Single Source of Truth)
// ==========================================
export const PROFILE_LIMITS = {
  MIN_NAME_LENGTH: 2,
  MAX_NAME_LENGTH: 60,
  MIN_USERNAME_LENGTH: 3,
  MAX_USERNAME_LENGTH: 30,
  MAX_LOCATION_LENGTH: 80,
  MAX_UNIVERSITY_LENGTH: 100,
  MAX_HEADLINE_LENGTH: 90,
  MAX_ORGANIZATION_LENGTH: 90,
  MAX_BIO_LENGTH: 300,
  MAX_VIBE_LENGTH: 60,
  MAX_TAG_LENGTH: 28,
  MAX_SKILLS: 12,
  MAX_INTERESTS: 12,
  MAX_LINKS: 4,
  MAX_LINK_LABEL_LENGTH: 40,
  MAX_DATE_PHOTOS: 6,
  MAX_DATE_PROMPTS: 3,
  MAX_PROMPT_QUESTION_LENGTH: 80,
  MAX_PROMPT_ANSWER_LENGTH: 180,
  MAX_IMAGE_SIZE_MB: 5,
  MAX_IMAGE_SIZE_BYTES: 5 * 1024 * 1024,
} as const;

export const ALLOWED_PROFILE_IMAGE_MIMES: ReadonlySet<string> = new Set([
  'image/jpeg',
  'image/png',
  'image/webp',
  'image/gif',
]);

export const PROFILE_IMAGE_ACCEPT = 'image/jpeg,image/png,image/webp,image/gif';

export const PRESENCE_STATUS_OPTIONS: readonly ProfileOption<ChatPresenceStatus>[] = [
  { value: 'online', label: 'Online', description: 'Visible as active now' },
  { value: 'away', label: 'Away', description: 'Stepped away from keyboard' },
  { value: 'busy', label: 'Busy', description: 'In focus mode or meetings' },
  { value: 'dnd', label: 'Do not disturb', description: 'Mute incoming alerts' },
  { value: 'offline', label: 'Appear offline', description: 'Browse discreetly' },
] as const;

export const PRO_AVAILABILITY_OPTIONS: readonly ProfileOption<ProAvailability>[] = [
  {
    value: 'open-to-projects',
    label: 'Open to projects',
    description: 'Looking for hackathons & team collaborations',
  },
  {
    value: 'open-to-internships',
    label: 'Open to internships',
    description: 'Actively exploring roles & mentorship',
  },
  {
    value: 'open-to-mentoring',
    label: 'Open to mentoring',
    description: 'Happy to help peers & review code',
  },
  {
    value: 'focused',
    label: 'Heads down',
    description: 'Currently focused on ongoing work',
  },
] as const;

export const DATE_LOOKING_FOR_OPTIONS: readonly ProfileOption<DateLookingFor>[] = [
  { value: 'relationship', label: 'Long-term relationship' },
  { value: 'friends-first', label: 'Friends first, see where it goes' },
  { value: 'casual', label: 'Something casual' },
  { value: 'figuring-it-out', label: 'Still figuring it out' },
] as const;

export const DATE_PROMPT_SUGGESTIONS: readonly string[] = [
  'Ideal Sunday',
  'Two truths and a lie',
  'Unpopular opinion I stand by',
  'Way to win me over',
  'Currently obsessed with',
  'Green flag I look for',
  'Most spontaneous thing I have done',
] as const;