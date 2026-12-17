import { defineStore } from 'pinia';
import { ref, computed, watch } from 'vue';
import { getApiErrorMessage } from '../services/api';
import { socialService, type BackendSocialProfileDto } from '../services/socialService';
import { foldText } from '../utils/text';

export interface SocialProfile {
  id: number;
  name: string;
  age: number;
  distanceKm: number;
  avatar: string;
  faculties: string[];
  isVerified: boolean;
  isOnline: boolean;
  vibe: string;
  interests: string[];
  roleLabel: string;
}

export interface SocialFilters {
  search: string;
  ageRange: [number, number];
  maxDistanceKm: number;
  verifiedOnly: boolean;
  onlineOnly: boolean;
  selectedFaculty: string;
  selectedInterest: string;
  sortBy: 'recommended' | 'nearest' | 'online';
}

const MIN_ALLOWED_AGE = 18;
const MAX_ALLOWED_AGE = 99;

const DEFAULT_FILTERS: Readonly<SocialFilters> = {
  search: '',
  ageRange: [18, 30],
  maxDistanceKm: 50,
  verifiedOnly: false,
  onlineOnly: false,
  selectedFaculty: 'ALL',
  selectedInterest: 'ALL',
  sortBy: 'recommended',
};

const clampAge = (value: number, fallback: number): number => {
  if (!Number.isFinite(value)) return fallback;
  return Math.min(MAX_ALLOWED_AGE, Math.max(MIN_ALLOWED_AGE, Math.round(value)));
};

const createDefaultFilters = (): SocialFilters => ({
  ...DEFAULT_FILTERS,
  ageRange: [DEFAULT_FILTERS.ageRange[0], DEFAULT_FILTERS.ageRange[1]],
});

const mapBackendSocialProfile = (dto: BackendSocialProfileDto): SocialProfile => {
  const fullName = [dto.firstName, dto.lastName]
    .filter((p): p is string => Boolean(p && p.trim()))
    .join(' ')
    .trim();

  return {
    id: dto.id,
    name: fullName || dto.username,
    age: dto.age ?? 20,
    distanceKm: dto.distanceKm ?? 0,
    avatar: dto.avatarUrl ?? '',
    faculties: dto.faculties?.length ? dto.faculties : dto.university ? [dto.university] : [],
    isVerified: Boolean(dto.isVerified),
    isOnline: Boolean(dto.isOnline),
    vibe: dto.vibe ?? dto.bio ?? '',
    interests: dto.interests ?? [],
    roleLabel: dto.roleLabel ?? dto.university ?? 'Student',
  };
};

export const useSocialExploreStore = defineStore('socialExplore', () => {
  const isLoading = ref<boolean>(false);
  const hasLoaded = ref<boolean>(false);
  const error = ref<string | null>(null);

  const profiles = ref<SocialProfile[]>([]);
  const filters = ref<SocialFilters>(createDefaultFilters());
  const wavedIds = ref<number[]>([]);
  const savedIds = ref<number[]>([]);

  let fetchSeq = 0;

  const setAgeRange = (rawMin: number, rawMax: number) => {
    const safeMin = clampAge(rawMin, DEFAULT_FILTERS.ageRange[0]);
    const safeMax = clampAge(rawMax, DEFAULT_FILTERS.ageRange[1]);
    filters.value.ageRange =
      safeMin <= safeMax ? [safeMin, safeMax] : [safeMax, safeMin];
  };

  watch(
    () => [filters.value.ageRange[0], filters.value.ageRange[1]] as [number, number],
    ([rawMin, rawMax], [oldMin, oldMax]) => {
      const safeMin = clampAge(rawMin, oldMin ?? DEFAULT_FILTERS.ageRange[0]);
      const safeMax = clampAge(rawMax, oldMax ?? DEFAULT_FILTERS.ageRange[1]);

      if (safeMin > safeMax) {
        if (rawMin !== oldMin) {
          filters.value.ageRange = [safeMax, safeMax];
        } else if (rawMax !== oldMax) {
          const anchor = clampAge(
            oldMin ?? DEFAULT_FILTERS.ageRange[0],
            DEFAULT_FILTERS.ageRange[0]
          );
          filters.value.ageRange = [anchor, anchor];
        } else {
          filters.value.ageRange = [safeMax, safeMin];
        }
        return;
      }

      if (safeMin !== rawMin || safeMax !== rawMax) {
        filters.value.ageRange = [safeMin, safeMax];
      }
    }
  );

  const wavedIdSet = computed(() => new Set(wavedIds.value));
  const savedIdSet = computed(() => new Set(savedIds.value));

  const isWaved = (id: number): boolean => wavedIdSet.value.has(id);
  const isSaved = (id: number): boolean => savedIdSet.value.has(id);

  const availableFaculties = computed(() => {
    const set = new Set<string>();
    for (const p of profiles.value) {
      for (const f of p.faculties) {
        if (f.trim()) set.add(f.trim());
      }
    }
    return ['ALL', ...Array.from(set)];
  });

  const availableInterests = computed(() => {
    const seen = new Set<string>();
    const result: string[] = [];
    for (const p of profiles.value) {
      for (const interest of p.interests) {
        const clean = interest.trim();
        const key = foldText(clean);
        if (!clean || seen.has(key)) continue;
        seen.add(key);
        result.push(clean);
      }
    }
    return ['ALL', ...result];
  });

  const activeFilterCount = computed(() => {
    let count = 0;
    if (filters.value.search.trim()) count++;
    if (
      filters.value.ageRange[0] !== DEFAULT_FILTERS.ageRange[0] ||
      filters.value.ageRange[1] !== DEFAULT_FILTERS.ageRange[1]
    ) {
      count++;
    }
    if (filters.value.maxDistanceKm !== DEFAULT_FILTERS.maxDistanceKm) count++;
    if (filters.value.verifiedOnly !== DEFAULT_FILTERS.verifiedOnly) count++;
    if (filters.value.onlineOnly) count++;
    if (filters.value.selectedFaculty !== 'ALL') count++;
    if (filters.value.selectedInterest !== 'ALL') count++;
    return count;
  });

  const filteredProfiles = computed(() => {
    const q = foldText(filters.value.search.trim());
    const [minAge, maxAge] = filters.value.ageRange;
    const selectedInterestFolded =
      filters.value.selectedInterest === 'ALL'
        ? null
        : foldText(filters.value.selectedInterest);

    const list = profiles.value.filter((person) => {
      if (person.age < minAge || person.age > maxAge) return false;
      if (person.distanceKm > filters.value.maxDistanceKm) return false;
      if (filters.value.verifiedOnly && !person.isVerified) return false;
      if (filters.value.onlineOnly && !person.isOnline) return false;

      if (
        filters.value.selectedFaculty !== 'ALL' &&
        !person.faculties.includes(filters.value.selectedFaculty)
      ) {
        return false;
      }

      if (
        selectedInterestFolded !== null &&
        !person.interests.some((tag) => foldText(tag) === selectedInterestFolded)
      ) {
        return false;
      }

      if (q) {
        const matchesName = foldText(person.name).includes(q);
        const matchesVibe = foldText(person.vibe).includes(q);
        const matchesRole = foldText(person.roleLabel).includes(q);
        const matchesFaculty = person.faculties.some((f) => foldText(f).includes(q));
        const matchesInterest = person.interests.some((i) => foldText(i).includes(q));
        if (!matchesName && !matchesVibe && !matchesRole && !matchesFaculty && !matchesInterest) {
          return false;
        }
      }

      return true;
    });

    if (filters.value.sortBy === 'nearest') {
      return [...list].sort((a, b) => a.distanceKm - b.distanceKm);
    }
    if (filters.value.sortBy === 'online') {
      return [...list].sort(
        (a, b) => Number(b.isOnline) - Number(a.isOnline) || a.distanceKm - b.distanceKm
      );
    }
    return list;
  });

  const fetchProfiles = async (force = false): Promise<void> => {
    if (!force && (isLoading.value || hasLoaded.value)) return;

    const seq = ++fetchSeq;
    isLoading.value = true;
    error.value = null;

    try {
      const dtos = await socialService.explore();
      if (seq !== fetchSeq) return;

      profiles.value = dtos.map(mapBackendSocialProfile);
      wavedIds.value = dtos.filter((d) => d.isWaved).map((d) => d.id);
      savedIds.value = dtos.filter((d) => d.isSaved).map((d) => d.id);
      hasLoaded.value = true;
    } catch (err) {
      if (seq !== fetchSeq) return;
      error.value = getApiErrorMessage(err, 'Could not load social feed.');
    } finally {
      if (seq === fetchSeq) {
        isLoading.value = false;
      }
    }
  };

  const resetFilters = () => {
    filters.value = createDefaultFilters();
  };

  const toggleWave = async (id: number) => {
    const currentlyWaved = wavedIdSet.value.has(id);
    if (currentlyWaved) {
      wavedIds.value = wavedIds.value.filter((item) => item !== id);
    } else {
      wavedIds.value = [...wavedIds.value, id];
    }

    try {
      if (currentlyWaved) {
        await socialService.unwave(id);
      } else {
        await socialService.wave(id);
      }
    } catch {
      if (currentlyWaved) {
        wavedIds.value = [...wavedIds.value, id];
      } else {
        wavedIds.value = wavedIds.value.filter((item) => item !== id);
      }
    }
  };

  const toggleSaved = async (id: number) => {
    const currentlySaved = savedIdSet.value.has(id);
    if (currentlySaved) {
      savedIds.value = savedIds.value.filter((item) => item !== id);
    } else {
      savedIds.value = [...savedIds.value, id];
    }

    try {
      if (currentlySaved) {
        await socialService.unbookmark(id);
      } else {
        await socialService.bookmark(id);
      }
    } catch {
      if (currentlySaved) {
        savedIds.value = [...savedIds.value, id];
      } else {
        savedIds.value = savedIds.value.filter((item) => item !== id);
      }
    }
  };

  const resetState = () => {
    fetchSeq += 1;
    isLoading.value = false;
    hasLoaded.value = false;
    error.value = null;
    profiles.value = [];
    wavedIds.value = [];
    savedIds.value = [];
    filters.value = createDefaultFilters();
  };

  return {
    isLoading,
    hasLoaded,
    error,
    profiles,
    filters,
    wavedIds,
    savedIds,
    wavedIdSet,
    savedIdSet,
    availableFaculties,
    availableInterests,
    activeFilterCount,
    filteredProfiles,
    isWaved,
    isSaved,
    fetchProfiles,
    setAgeRange,
    resetFilters,
    toggleWave,
    toggleSaved,
    resetState,
  };
});