import { defineStore } from 'pinia';
import { ref, computed, watch } from 'vue';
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
  ageRange: [18, 26],
  maxDistanceKm: 15,
  verifiedOnly: true,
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

export const useSocialExploreStore = defineStore('socialExplore', () => {
  const isLoading = ref<boolean>(false);
  const error = ref<string | null>(null);

  const profiles = ref<SocialProfile[]>([
    {
      id: 101,
      name: 'Andreea',
      age: 21,
      distanceKm: 2.4,
      avatar:
        'https://images.unsplash.com/photo-1524504388940-b1c1722653e1?auto=format&fit=crop&w=800&q=80',
      faculties: ['UBB', 'UTCN'],
      isVerified: true,
      isOnline: true,
      vibe: 'Looking for study buddies & coffee before exam week',
      interests: ['UI/UX', 'Coffee', 'Hackathons'],
      roleLabel: 'CS & Design',
    },
    {
      id: 102,
      name: 'Vlad',
      age: 22,
      distanceKm: 4.1,
      avatar:
        'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=800&q=80',
      faculties: ['FMI', 'UTCN'],
      isVerified: true,
      isOnline: true,
      vibe: 'Building full-stack apps & down for evening boardgames',
      interests: ['TypeScript', 'Boardgames', 'Startups'],
      roleLabel: 'Software Eng',
    },
    {
      id: 103,
      name: 'Elena',
      age: 20,
      distanceKm: 1.8,
      avatar:
        'https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=800&q=80',
      faculties: ['UBB', 'UMF'],
      isVerified: true,
      isOnline: false,
      vibe: 'Central Park walks, photography & new cafés in Cluj',
      interests: ['Photography', 'Running', 'Matcha'],
      roleLabel: 'Med & Psych',
    },
    {
      id: 104,
      name: 'Mihai',
      age: 23,
      distanceKm: 6.5,
      avatar:
        'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=800&q=80',
      faculties: ['UTCN'],
      isVerified: true,
      isOnline: true,
      vibe: '5K runs at Cetățuie and weekend coding sprints',
      interests: ['Running', 'Linux', 'Music'],
      roleLabel: 'Robotics',
    },
    {
      id: 105,
      name: 'Daria',
      age: 19,
      distanceKm: 3.2,
      avatar:
        'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=800&q=80',
      faculties: ['UBB'],
      isVerified: true,
      isOnline: true,
      vibe: 'First-year explorer looking for friends & study sessions',
      interests: ['Books', 'Cinema', 'Coffee'],
      roleLabel: 'Data Science',
    },
    {
      id: 106,
      name: 'Radu',
      age: 24,
      distanceKm: 8.7,
      avatar:
        'https://images.unsplash.com/photo-1519085360753-af0119f7cbe7?auto=format&fit=crop&w=800&q=80',
      faculties: ['FMI'],
      isVerified: false,
      isOnline: false,
      vibe: 'Algorithms, chess matches, and synthwave playlists',
      interests: ['Chess', 'Algorithms', 'Gaming'],
      roleLabel: 'Master CS',
    },
    {
      id: 107,
      name: 'Mara',
      age: 21,
      distanceKm: 5.0,
      avatar:
        'https://images.unsplash.com/photo-1517841905240-472988babdf9?auto=format&fit=crop&w=800&q=80',
      faculties: ['UTCN', 'UBB'],
      isVerified: true,
      isOnline: true,
      vibe: 'Architecture sketches, thrift shopping & indie gigs',
      interests: ['Design', 'Art', 'Indie'],
      roleLabel: 'Architecture',
    },
    {
      id: 108,
      name: 'Alexandru',
      age: 25,
      distanceKm: 12.3,
      avatar:
        'https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?auto=format&fit=crop&w=800&q=80',
      faculties: ['UMF'],
      isVerified: true,
      isOnline: false,
      vibe: 'Late library grind + post-shift espresso runs',
      interests: ['Fitness', 'Coffee', 'Podcasts'],
      roleLabel: 'Resident Med',
    },
  ]);

  const filters = ref<SocialFilters>(createDefaultFilters());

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
          const anchor = clampAge(oldMin ?? DEFAULT_FILTERS.ageRange[0], DEFAULT_FILTERS.ageRange[0]);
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

  const wavedIds = ref<number[]>([]);
  const savedIds = ref<number[]>([]);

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

  const resetFilters = () => {
    filters.value = createDefaultFilters();
  };

  const toggleWave = (id: number) => {
    if (wavedIdSet.value.has(id)) {
      wavedIds.value = wavedIds.value.filter((item) => item !== id);
    } else {
      wavedIds.value = [...wavedIds.value, id];
    }
  };

  const toggleSaved = (id: number) => {
    if (savedIdSet.value.has(id)) {
      savedIds.value = savedIds.value.filter((item) => item !== id);
    } else {
      savedIds.value = [...savedIds.value, id];
    }
  };

  return {
    isLoading,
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
    setAgeRange,
    resetFilters,
    toggleWave,
    toggleSaved,
  };
});