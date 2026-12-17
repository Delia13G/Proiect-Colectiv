import api from './api';
import { extractMediaAssetId } from './mediaService';
import { normalizePresenceStatus } from '../utils/presence';
import type { ChatLens, ChatPresenceStatus } from '../types/chat';
import type {
  DateLensProfile,
  DateLookingFor,
  DatePhoto,
  DatePrompt,
  ProAvailability,
  ProLensProfile,
  ProfileLink,
  SocialLensProfile,
  UserProfileState,
} from '../types/profile';

export interface BackendUserDto {
  id: number;
  username: string;
  firstName: string | null;
  lastName: string | null;
  displayName: string;
  email: string;
  emailVerified: boolean;
  studentEmail: string | null;
  isStudent: boolean;
  phone: string | null;
  birthDate: string | null;
  age: number | null;
  avatarUrl: string | null;
  university: string | null;
  city: string | null;
  latitude: number | null;
  longitude: number | null;
  presenceStatus: string;
  activeLens: ChatLens;
  lastActiveAt: string | null;
  createdAt: string;
}

export interface BackendProfileLinkDto {
  label: string;
  url: string;
}

export interface BackendProfilePhotoDto {
  id: number;
  mediaAssetId: string | null;
  url: string;
  caption: string | null;
  sortOrder: number;
  isPrimary: boolean;
}

export interface BackendProfilePromptDto {
  id: number;
  question: string;
  answer: string;
  sortOrder: number;
}

export interface BackendProfileDto {
  id: number;
  userId: number;
  username: string;
  displayName: string;
  age: number | null;
  avatarUrl: string | null;
  avatarOverrideUrl: string | null;
  university: string | null;
  city: string | null;
  isVerifiedStudent: boolean;
  presenceStatus: string;
  profileType: ChatLens;
  bio: string | null;
  role: string | null;
  organization: string | null;
  occupation: string | null;
  vibe: string | null;
  domain: string | null;
  availability: string | null;
  availableForInternship: boolean;
  lookingFor: string | null;
  showUniversity: boolean;
  isPaused: boolean;
  sessionState: string | null;
  promptQuestion: string | null;
  promptAnswer: string | null;
  prompts: BackendProfilePromptDto[];
  skills: string[];
  interests: string[];
  faculties: string[];
  links: BackendProfileLinkDto[];
  photos: BackendProfilePhotoDto[];
  updatedAt: string;
}

export interface UpdateUserPayload {
  username?: string;
  firstName?: string;
  lastName?: string;
  avatarUrl?: string;
  university?: string;
  city?: string;
}

export interface UpdateProfilePayload {
  bio?: string;
  role?: string;
  organization?: string;
  vibe?: string;
  avatarOverrideUrl?: string;
  availability?: string;
  availableForInternship?: boolean;
  lookingFor?: string;
  showUniversity?: boolean;
  isPaused?: boolean;
  prompts?: Array<{
    question: string;
    answer: string;
    sortOrder: number;
  }>;
  skills?: string[];
  interests?: string[];
  links?: BackendProfileLinkDto[];
  photos?: Array<{
    mediaAssetId: string | null;
    url: string;
    caption: string | null;
    sortOrder: number;
    isPrimary: boolean;
  }>;
}

const VALID_PRO_AVAILABILITIES = new Set<ProAvailability>([
  'open-to-projects',
  'open-to-internships',
  'open-to-mentoring',
  'focused',
]);

const VALID_DATE_LOOKING_FOR = new Set<DateLookingFor>([
  'relationship',
  'casual',
  'friends-first',
  'figuring-it-out',
]);

const normalizeProAvailability = (
  raw: string | null | undefined,
  availableForInternship: boolean
): ProAvailability => {
  const cleaned = raw?.trim().toLowerCase() as ProAvailability | undefined;
  if (cleaned && VALID_PRO_AVAILABILITIES.has(cleaned)) {
    return cleaned;
  }
  return availableForInternship ? 'open-to-internships' : 'open-to-projects';
};

const normalizeDateLookingFor = (raw: string | null | undefined): DateLookingFor => {
  const cleaned = raw?.trim().toLowerCase() as DateLookingFor | undefined;
  if (cleaned && VALID_DATE_LOOKING_FOR.has(cleaned)) {
    return cleaned;
  }
  return 'figuring-it-out';
};

const mapLinks = (
  prefix: string,
  links: readonly BackendProfileLinkDto[] | null | undefined
): ProfileLink[] =>
  (links ?? []).map((link, idx) => ({
    id: `${prefix}-link-${idx + 1}`,
    label: link.label ?? '',
    url: link.url ?? '',
  }));

const mapDatePhotos = (
  photos: readonly BackendProfilePhotoDto[] | null | undefined
): DatePhoto[] =>
  (photos ?? []).map((photo) => ({
    id: `date-photo-${photo.id}`,
    url: photo.url,
    ...(photo.caption ? { caption: photo.caption } : {}),
  }));

const mapDatePrompts = (dto: BackendProfileDto | undefined): DatePrompt[] => {
  if (!dto) return [];
  if (Array.isArray(dto.prompts) && dto.prompts.length > 0) {
    return dto.prompts.map((p) => ({
      id: `date-prompt-${p.id}`,
      question: p.question ?? '',
      answer: p.answer ?? '',
    }));
  }
  if (dto.promptQuestion?.trim() && dto.promptAnswer?.trim()) {
    return [
      {
        id: 'date-prompt-legacy-1',
        question: dto.promptQuestion.trim(),
        answer: dto.promptAnswer.trim(),
      },
    ];
  }
  return [];
};

export const splitFullName = (
  fullName: string
): { firstName: string; lastName: string } => {
  const parts = fullName.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return { firstName: '', lastName: '' };
  if (parts.length === 1) return { firstName: parts[0] ?? '', lastName: '' };
  return {
    firstName: parts[0] ?? '',
    lastName: parts.slice(1).join(' '),
  };
};

export const mapBackendToUserProfileState = (
  user: BackendUserDto,
  profiles: readonly BackendProfileDto[]
): UserProfileState => {
  const byLens = new Map<ChatLens, BackendProfileDto>();
  for (const p of profiles) {
    byLens.set(p.profileType, p);
  }

  const proDto = byLens.get('PRO');
  const socialDto = byLens.get('SOCIAL');
  const dateDto = byLens.get('DATE');

  const fullNameFromParts = [user.firstName, user.lastName]
    .filter((part): part is string => Boolean(part && part.trim()))
    .join(' ')
    .trim();

  const pro: ProLensProfile = {
    isActive: proDto ? !proDto.isPaused : true,
    avatarOverrideUrl: proDto?.avatarOverrideUrl ?? null,
    headline: proDto?.role ?? proDto?.occupation ?? '',
    organization: proDto?.organization ?? '',
    bio: proDto?.bio ?? '',
    availability: normalizeProAvailability(
      proDto?.availability,
      Boolean(proDto?.availableForInternship)
    ),
    skills: proDto?.skills ? [...proDto.skills] : [],
    links: mapLinks('pro', proDto?.links),
  };

  const social: SocialLensProfile = {
    isActive: socialDto ? !socialDto.isPaused : true,
    avatarOverrideUrl: socialDto?.avatarOverrideUrl ?? null,
    vibeStatus: socialDto?.vibe ?? '',
    bio: socialDto?.bio ?? '',
    interests: socialDto?.interests ? [...socialDto.interests] : [],
    links: mapLinks('social', socialDto?.links),
  };

  const date: DateLensProfile = {
    isActive: dateDto ? !dateDto.isPaused : true,
    lookingFor: normalizeDateLookingFor(dateDto?.lookingFor),
    bio: dateDto?.bio ?? '',
    showUniversity: dateDto ? Boolean(dateDto.showUniversity) : true,
    photos: mapDatePhotos(dateDto?.photos),
    prompts: mapDatePrompts(dateDto),
  };

  return {
    core: {
      fullName: fullNameFromParts || user.displayName || user.username,
      username: user.username,
      email: user.email,
      emailVerified: Boolean(user.emailVerified),
      location: user.city ?? '',
      university: user.university ?? '',
      defaultAvatarUrl: user.avatarUrl ?? null,
      presenceStatus: normalizePresenceStatus(user.presenceStatus) ?? 'online',
    },
    lenses: {
      PRO: pro,
      SOCIAL: social,
      DATE: date,
    },
  };
};

export const buildProUpdatePayload = (pro: ProLensProfile): UpdateProfilePayload => ({
  isPaused: !pro.isActive,
  avatarOverrideUrl: pro.avatarOverrideUrl ?? '',
  role: pro.headline,
  organization: pro.organization,
  bio: pro.bio,
  availability: pro.availability,
  availableForInternship: pro.availability === 'open-to-internships',
  skills: [...pro.skills],
  links: pro.links.map((l) => ({ label: l.label, url: l.url })),
});

export const buildSocialUpdatePayload = (
  social: SocialLensProfile
): UpdateProfilePayload => ({
  isPaused: !social.isActive,
  avatarOverrideUrl: social.avatarOverrideUrl ?? '',
  vibe: social.vibeStatus,
  bio: social.bio,
  interests: [...social.interests],
  links: social.links.map((l) => ({ label: l.label, url: l.url })),
});

export const buildDateUpdatePayload = (
  date: DateLensProfile
): UpdateProfilePayload => ({
  isPaused: !date.isActive,
  lookingFor: date.lookingFor,
  bio: date.bio,
  showUniversity: date.showUniversity,
  photos: date.photos.map((photo, idx) => ({
    mediaAssetId: extractMediaAssetId(photo.url),
    url: photo.url,
    caption: photo.caption?.trim() || null,
    sortOrder: idx,
    isPrimary: idx === 0,
  })),
  prompts: date.prompts.map((prompt, idx) => ({
    question: prompt.question,
    answer: prompt.answer,
    sortOrder: idx,
  })),
});

export const profileService = {
  async fetchMyProfileState(): Promise<{
    user: BackendUserDto;
    profiles: BackendProfileDto[];
    state: UserProfileState;
  }> {
    const [userResp, profilesResp] = await Promise.all([
      api.get<BackendUserDto>('/api/users/me'),
      api.get<BackendProfileDto[]>('/api/profiles/me'),
    ]);

    return {
      user: userResp.data,
      profiles: profilesResp.data,
      state: mapBackendToUserProfileState(userResp.data, profilesResp.data),
    };
  },

  async updateMyUser(payload: UpdateUserPayload): Promise<BackendUserDto> {
    const { data } = await api.put<BackendUserDto>('/api/users/me', payload);
    return data;
  },

  async updateMyPresenceStatus(status: ChatPresenceStatus): Promise<BackendUserDto> {
    const { data } = await api.put<BackendUserDto>('/api/users/me/status', {
      presenceStatus: status.toUpperCase(),
    });
    return data;
  },

  async updateMyLensProfile(
    lens: ChatLens,
    payload: UpdateProfilePayload
  ): Promise<BackendProfileDto> {
    const { data } = await api.put<BackendProfileDto>(
      `/api/profiles/me/${lens}`,
      payload
    );
    return data;
  },
};