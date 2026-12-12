<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import {
  MapPin,
  ShieldCheck,
  ChevronLeft,
  ChevronRight,
  GraduationCap,
} from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';

export interface DatingProfile {
  id: number;
  name: string;
  age: number;
  university: string;
  occupation: string;
  distance: number;
  bio: string;
  interests: string[];
  photos: string[];
  verifiedStudent: boolean;
  recentlyActive: boolean;
}

const BIO_PREVIEW_LIMIT = 100;

const props = defineProps<{
  profile: DatingProfile;
}>();

const currentPhoto = ref(0);
const showFullBio = ref(false);
const failedPhotoUrls = ref<Set<string>>(new Set());

const safePhotos = computed(() =>
  props.profile.photos
    .map((url) => sanitizeSafeUrl(url, { allowBlob: true, allowRelative: true }))
    .filter((url): url is string => Boolean(url))
);

watch(
  () => props.profile.id,
  () => {
    currentPhoto.value = 0;
    showFullBio.value = false;
    failedPhotoUrls.value = new Set();
  }
);

watch(
  () => safePhotos.value.length,
  (len) => {
    if (len === 0) {
      currentPhoto.value = 0;
    } else if (currentPhoto.value >= len) {
      currentPhoto.value = len - 1;
    }
  }
);

const activePhotoUrl = computed(() => {
  const url = safePhotos.value[currentPhoto.value] ?? null;
  if (!url || failedPhotoUrls.value.has(url)) return null;
  return url;
});

const displayName = computed(() => props.profile.name.trim() || 'Student');
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');
const avatarTone = computed(() => getAvatarTone(displayName.value));

const universitySubtitle = computed(() =>
  [props.profile.university.trim(), props.profile.occupation.trim()]
    .filter(Boolean)
    .join(' · ')
);

const hasLongBio = computed(() => props.profile.bio.trim().length > BIO_PREVIEW_LIMIT);

const bioText = computed(() => {
  const cleanBio = props.profile.bio.trim();
  if (showFullBio.value || cleanBio.length <= BIO_PREVIEW_LIMIT) {
    return cleanBio;
  }
  return `${cleanBio.slice(0, BIO_PREVIEW_LIMIT).trimEnd()}...`;
});

const markPhotoFailed = (url: string) => {
  if (failedPhotoUrls.value.has(url)) return;
  const next = new Set(failedPhotoUrls.value);
  next.add(url);
  failedPhotoUrls.value = next;
};

const nextPhoto = () => {
  if (safePhotos.value.length <= 1) return;
  currentPhoto.value = (currentPhoto.value + 1) % safePhotos.value.length;
};

const previousPhoto = () => {
  if (safePhotos.value.length <= 1) return;
  currentPhoto.value =
    (currentPhoto.value - 1 + safePhotos.value.length) % safePhotos.value.length;
};
</script>

<template>
  <article
    :aria-label="`${displayName}, ${profile.age}`"
    class="relative w-full h-[500px] sm:h-[570px] rounded-[25px] overflow-hidden bg-slate-900 border border-white/10 shadow-[0_15px_45px_rgba(0,0,0,0.45)]"
  >
    <img
      v-if="activePhotoUrl"
      :src="activePhotoUrl"
      :alt="`Photo ${currentPhoto + 1} of ${displayName}`"
      decoding="async"
      referrerpolicy="no-referrer"
      draggable="false"
      @error="markPhotoFailed(activePhotoUrl)"
      class="w-full h-full object-cover object-[center_35%]"
    />
    <div
      v-else
      aria-hidden="true"
      class="w-full h-full flex items-center justify-center text-6xl font-extrabold"
      :class="avatarTone.surface"
    >
      {{ avatarInitials }}
    </div>

    <div
      aria-hidden="true"
      class="pointer-events-none absolute inset-0 bg-gradient-to-b from-black/35 via-transparent via-30% to-black/90"
    />

    <div
      v-if="safePhotos.length > 1"
      role="group"
      aria-label="Profile photos"
      class="absolute z-10 top-3.5 inset-x-3.5 flex gap-1.5"
    >
      <button
        v-for="(_, index) in safePhotos"
        :key="index"
        type="button"
        :aria-label="`Photo ${index + 1} of ${safePhotos.length}`"
        :aria-current="currentPhoto === index ? 'true' : undefined"
        @click="currentPhoto = index"
        class="h-1 flex-1 rounded-full transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-white"
        :class="currentPhoto === index ? 'bg-white' : 'bg-white/40 hover:bg-white/65'"
      />
    </div>

    <button
      v-if="safePhotos.length > 1"
      type="button"
      aria-label="Previous photo"
      @click="previousPhoto"
      class="absolute z-10 top-[44%] left-3 flex h-9 w-9 items-center justify-center rounded-full bg-black/40 hover:bg-black/60 text-white backdrop-blur-xs transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
    >
      <ChevronLeft :size="22" aria-hidden="true" />
    </button>

    <button
      v-if="safePhotos.length > 1"
      type="button"
      aria-label="Next photo"
      @click="nextPhoto"
      class="absolute z-10 top-[44%] right-3 flex h-9 w-9 items-center justify-center rounded-full bg-black/40 hover:bg-black/60 text-white backdrop-blur-xs transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
    >
      <ChevronRight :size="22" aria-hidden="true" />
    </button>

    <div v-if="profile.recentlyActive" class="absolute z-10 top-8 left-4">
      <span class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-black/45 backdrop-blur-xs text-[11px] font-medium text-white">
        <span aria-hidden="true" class="h-2 w-2 rounded-full bg-emerald-500 motion-safe:animate-pulse" />
        <span>Active recently</span>
      </span>
    </div>

    <div class="absolute z-10 bottom-5 inset-x-5 text-white space-y-1.5">
      <div class="flex items-center gap-2">
        <h2 class="text-3xl font-bold tracking-tight truncate">
          {{ displayName }}, {{ profile.age }}
        </h2>
        <ShieldCheck
          v-if="profile.verifiedStudent"
          :size="21"
          class="text-emerald-400 shrink-0"
          aria-hidden="true"
        />
      </div>

      <div
        v-if="profile.verifiedStudent"
        class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-emerald-500/20 border border-emerald-500/30 text-[11px] font-medium text-emerald-300"
      >
        <GraduationCap :size="14" aria-hidden="true" />
        <span>Verified Student</span>
      </div>

      <p class="flex items-center gap-1.5 text-[13px] text-slate-200 tabular-nums">
        <MapPin :size="15" class="text-rose-400 shrink-0" aria-hidden="true" />
        <span>{{ profile.distance }} km away</span>
      </p>

      <p v-if="universitySubtitle" class="text-xs text-slate-200/90 truncate">
        {{ universitySubtitle }}
      </p>

      <div v-if="profile.interests.length > 0" class="flex flex-wrap gap-1.5 pt-1.5">
        <span
          v-for="interest in profile.interests"
          :key="interest"
          class="px-2.5 py-1 rounded-full bg-white/15 backdrop-blur-md text-[11px] font-medium text-white"
        >
          {{ interest }}
        </span>
      </div>

      <p v-if="bioText" class="pt-1 text-[13px] leading-relaxed text-slate-100">
        <span>{{ bioText }}</span>
        <button
          v-if="hasLongBio"
          type="button"
          :aria-expanded="showFullBio"
          @click="showFullBio = !showFullBio"
          class="ml-1.5 text-rose-300 hover:text-rose-200 font-semibold cursor-pointer rounded outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
        >
          {{ showFullBio ? 'Show less' : 'Read more' }}
        </button>
      </p>
    </div>
  </article>
</template>