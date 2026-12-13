<script setup lang="ts">
import { ref, computed } from 'vue';
import { Heart, Lock, Sparkles } from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';

export interface LikedProfile {
  id: number;
  name: string;
  image: string;
  age: number;
}

const props = withDefaults(
  defineProps<{
    profiles: LikedProfile[];
    blurred?: boolean;
  }>(),
  {
    blurred: false,
  }
);

const emit = defineEmits<{
  'like-back': [profileId: number];
}>();

const failedImageIds = ref<Set<number>>(new Set());

const summaryText = computed(() =>
  props.profiles.length === 1
    ? '1 person liked your profile'
    : `${props.profiles.length} people liked your profile`
);

const cards = computed(() =>
  props.profiles.map((profile) => {
    const safeImage = sanitizeSafeUrl(profile.image, {
      allowBlob: true,
      allowRelative: true,
    });
    return {
      profile,
      safeImage,
      hasValidImage: Boolean(safeImage) && !failedImageIds.value.has(profile.id),
      avatarTone: getAvatarTone(profile.name),
      avatarInitials: getAvatarInitials(profile.name, 2) || '?',
    };
  })
);

const markImageFailed = (id: number) => {
  if (failedImageIds.value.has(id)) return;
  const next = new Set(failedImageIds.value);
  next.add(id);
  failedImageIds.value = next;
};
</script>

<template>
  <section aria-label="People who liked you" class="w-full max-w-4xl mx-auto text-white">
    <header class="mb-6">
      <div class="flex items-center gap-3 text-rose-500 mb-1">
        <Heart :size="24" fill="currentColor" aria-hidden="true" />
        <h1 class="text-2xl font-bold tracking-tight text-white">Likes You</h1>
      </div>
      <p class="text-xs text-slate-400">
        These people have already shown interest in you.
      </p>
    </header>

    <div
      class="mb-6 flex items-center gap-2.5 px-4 py-3.5 rounded-2xl border border-rose-500/25 bg-rose-500/10 text-rose-300 text-xs font-medium"
    >
      <Sparkles :size="18" class="shrink-0" aria-hidden="true" />
      <span class="tabular-nums">{{ summaryText }}</span>
    </div>

    <div
      v-if="cards.length > 0"
      class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4"
    >
      <article
        v-for="{ profile, safeImage, hasValidImage, avatarTone, avatarInitials } in cards"
        :key="profile.id"
        class="overflow-hidden rounded-2xl border border-white/10 bg-white/[0.04] shadow-lg flex flex-col"
      >
        <div class="relative h-52 w-full overflow-hidden bg-slate-900">
          <img
            v-if="hasValidImage && safeImage"
            :src="safeImage"
            :alt="blurred ? '' : `${profile.name}, ${profile.age}`"
            loading="lazy"
            decoding="async"
            referrerpolicy="no-referrer"
            draggable="false"
            @error="markImageFailed(profile.id)"
            class="w-full h-full object-cover"
            :class="blurred ? 'blur-lg scale-110 select-none pointer-events-none' : ''"
          />
          <div
            v-else
            aria-hidden="true"
            class="w-full h-full flex items-center justify-center text-3xl font-extrabold"
            :class="[avatarTone.surface, blurred ? 'blur-md' : '']"
          >
            {{ blurred ? '?' : avatarInitials }}
          </div>

          <div
            v-if="blurred"
            class="absolute inset-0 flex flex-col items-center justify-center gap-2 bg-slate-950/35 text-white text-xs font-bold"
          >
            <Lock :size="24" aria-hidden="true" />
            <span>Unlock profile</span>
          </div>
        </div>

        <div class="p-3.5 flex flex-col gap-3">
          <h2 class="text-sm font-semibold text-white truncate">
            {{ blurred ? 'Someone likes you' : `${profile.name}, ${profile.age}` }}
          </h2>

          <button
            type="button"
            :disabled="blurred"
            :aria-label="blurred ? 'Unlock profile to like back' : `Like ${profile.name} back`"
            @click="emit('like-back', profile.id)"
            class="flex w-full items-center justify-center gap-2 py-2.5 px-3 rounded-xl bg-rose-600 hover:bg-rose-500 text-xs font-bold text-white transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 disabled:opacity-40 disabled:cursor-not-allowed"
          >
            <Heart :size="15" aria-hidden="true" />
            <span>Like back</span>
          </button>
        </div>
      </article>
    </div>

    <div
      v-else
      class="flex flex-col items-center justify-center text-center py-16 px-6 rounded-2xl border border-white/10 bg-slate-900/40 gap-2"
    >
      <Heart :size="36" class="text-rose-500/80 mb-1" aria-hidden="true" />
      <h2 class="text-base font-bold text-white">No likes yet</h2>
      <p class="text-xs text-slate-400 max-w-xs">
        When someone likes your profile, they will appear here.
      </p>
    </div>
  </section>
</template>