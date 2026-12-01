<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import {
  ShieldCheck,
  MapPin,
  GraduationCap,
  Building2,
  ExternalLink,
  Briefcase,
  Users,
  Sparkles,
  Quote,
  ChevronLeft,
  ChevronRight,
  PauseCircle,
  CheckCircle2,
  Heart,
  Smile,
  Eye,
} from 'lucide-vue-next';
import { normalizeExternalUrl } from '../../stores/useProfileStore';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { getLensTheme } from '../../utils/lensTheme';
import { sanitizeSafeUrl } from '../../utils/url';
import type { ChatLens } from '../../types/chat';
import {
  DATE_LOOKING_FOR_OPTIONS,
  PRO_AVAILABILITY_OPTIONS,
  type ProfileCompletionInfo,
  type ProfileLink,
  type UserProfileState,
} from '../../types/profile';
import { LENS_FORM_ACCENTS, getPresenceStatusMeta } from './profileFormHelpers';

export interface ProfileLivePreviewCardProps {
  profile: UserProfileState;
  activeLens: ChatLens;
  completion: ProfileCompletionInfo;
}

interface FormattedLink {
  id: string;
  label: string;
  href: string;
}

const props = defineProps<ProfileLivePreviewCardProps>();

const lensTheme = computed(() => getLensTheme(props.activeLens));
const accent = computed(() => LENS_FORM_ACCENTS[props.activeLens]);

const displayName = computed(
  () => props.profile.core.fullName.trim() || 'Your Name'
);

const displayHandle = computed(() => {
  const clean = props.profile.core.username.trim().replace(/^@+/, '');
  return clean ? `@${clean}` : '@username';
});

const isActiveOnLens = computed(() => props.profile.lenses[props.activeLens].isActive);

const avatarTone = computed(() => getAvatarTone(displayName.value));
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');

const completionPercentage = computed(() => {
  const raw = props.completion.percentage;
  if (!Number.isFinite(raw)) return 0;
  return Math.min(100, Math.max(0, Math.round(raw)));
});

const presenceMeta = computed(() =>
  getPresenceStatusMeta(props.profile.core.presenceStatus)
);

const failedImageUrls = ref<Record<string, boolean>>({});

const markImageFailed = (url: string) => {
  if (failedImageUrls.value[url]) return;
  failedImageUrls.value = { ...failedImageUrls.value, [url]: true };
};

const isUrlRenderable = (raw?: string | null): string | null => {
  const safe = sanitizeSafeUrl(raw, { allowBlob: true, allowRelative: true });
  if (!safe || failedImageUrls.value[safe]) return null;
  return safe;
};

const activeCandidateUrls = computed(() => {
  const urls = new Set<string>();
  const add = (raw?: string | null) => {
    const safe = sanitizeSafeUrl(raw, { allowBlob: true, allowRelative: true });
    if (safe) urls.add(safe);
  };
  add(props.profile.core.defaultAvatarUrl);
  add(props.profile.lenses.PRO.avatarOverrideUrl);
  add(props.profile.lenses.SOCIAL.avatarOverrideUrl);
  for (const photo of props.profile.lenses.DATE.photos) {
    add(photo.url);
  }
  return urls;
});

watch(activeCandidateUrls, (validUrls) => {
  const current = failedImageUrls.value;
  const pruned: Record<string, boolean> = {};
  let changed = false;

  for (const url of Object.keys(current)) {
    if (validUrls.has(url)) {
      pruned[url] = true;
    } else {
      changed = true;
    }
  }

  if (changed) {
    failedImageUrls.value = pruned;
  }
});

const effectiveAvatarUrl = computed<string | null>(() => {
  if (props.activeLens === 'PRO') {
    return (
      isUrlRenderable(props.profile.lenses.PRO.avatarOverrideUrl) ??
      isUrlRenderable(props.profile.core.defaultAvatarUrl)
    );
  }
  if (props.activeLens === 'SOCIAL') {
    return (
      isUrlRenderable(props.profile.lenses.SOCIAL.avatarOverrideUrl) ??
      isUrlRenderable(props.profile.core.defaultAvatarUrl)
    );
  }
  return isUrlRenderable(props.profile.core.defaultAvatarUrl);
});

const activePhotoIndex = ref(0);

const datePhotos = computed(() => {
  const items: Array<
    (typeof props.profile.lenses.DATE.photos)[number] & { safeUrl: string }
  > = [];

  for (const photo of props.profile.lenses.DATE.photos) {
    const safeUrl = isUrlRenderable(photo.url);
    if (safeUrl) {
      items.push({ ...photo, safeUrl });
    }
  }

  return items;
});

watch(
  () => props.activeLens,
  () => {
    activePhotoIndex.value = 0;
  }
);

watch(
  () => datePhotos.value.length,
  (len) => {
    if (len === 0) {
      activePhotoIndex.value = 0;
    } else if (activePhotoIndex.value >= len) {
      activePhotoIndex.value = len - 1;
    }
  }
);

const currentDatePhoto = computed(() => datePhotos.value[activePhotoIndex.value] ?? null);

const selectDatePhoto = (index: number) => {
  if (index < 0 || index >= datePhotos.value.length) return;
  activePhotoIndex.value = index;
};

const prevDatePhoto = () => {
  if (datePhotos.value.length <= 1) return;
  activePhotoIndex.value =
    (activePhotoIndex.value - 1 + datePhotos.value.length) % datePhotos.value.length;
};

const nextDatePhoto = () => {
  if (datePhotos.value.length <= 1) return;
  activePhotoIndex.value = (activePhotoIndex.value + 1) % datePhotos.value.length;
};

const availabilityLabel = computed(() => {
  const value = props.profile.lenses.PRO.availability;
  return PRO_AVAILABILITY_OPTIONS.find((o) => o.value === value)?.label ?? '';
});

const lookingForLabel = computed(() => {
  const value = props.profile.lenses.DATE.lookingFor;
  return DATE_LOOKING_FOR_OPTIONS.find((o) => o.value === value)?.label ?? '';
});

const formatValidLinks = (links: readonly ProfileLink[]): FormattedLink[] => {
  const result: FormattedLink[] = [];
  for (const link of links) {
    const href = normalizeExternalUrl(link.url);
    if (!href) continue;
    result.push({
      id: link.id,
      label: link.label.trim() || href.replace(/^https?:\/\//i, ''),
      href,
    });
  }
  return result;
};

const activeBio = computed(() =>
  props.activeLens === 'PRO'
    ? props.profile.lenses.PRO.bio
    : props.profile.lenses.SOCIAL.bio
);

const activeTags = computed(() =>
  props.activeLens === 'PRO'
    ? props.profile.lenses.PRO.skills
    : props.profile.lenses.SOCIAL.interests
);

const activeLinks = computed(() =>
  props.activeLens === 'PRO'
    ? formatValidLinks(props.profile.lenses.PRO.links)
    : formatValidLinks(props.profile.lenses.SOCIAL.links)
);

const filledDatePrompts = computed(() =>
  props.profile.lenses.DATE.prompts.filter(
    (p) => p.question.trim().length > 0 && p.answer.trim().length > 0
  )
);
</script>

<template>
  <div class="space-y-4">
    <div class="flex items-center justify-between gap-2 px-1">
      <div class="flex items-center gap-2 text-xs font-semibold text-slate-300">
        <Eye :size="15" :class="lensTheme.text" aria-hidden="true" />
        <span>Live {{ activeLens }} preview</span>
      </div>
      <span
        class="px-2 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider border"
        :class="
          isActiveOnLens
            ? lensTheme.soft
            : 'bg-slate-800/80 border-white/10 text-slate-400'
        "
      >
        {{ isActiveOnLens ? 'Visible' : 'Paused' }}
      </span>
    </div>

    <article
      class="rounded-2xl bg-slate-900/85 backdrop-blur-xl border border-white/10 shadow-2xl overflow-hidden transition-opacity duration-200 motion-reduce:transition-none"
      :class="isActiveOnLens ? 'opacity-100' : 'opacity-75'"
    >
      <div
        v-if="!isActiveOnLens"
        role="status"
        class="px-4 py-2 bg-slate-950/90 border-b border-white/10 flex items-center gap-2 text-[11px] font-medium text-slate-300"
      >
        <PauseCircle :size="14" class="text-slate-400 shrink-0" aria-hidden="true" />
        <span>Hidden from {{ activeLens }} discovery while paused</span>
      </div>

      <template v-if="activeLens === 'DATE'">
        <div class="relative aspect-[4/5] bg-slate-950 overflow-hidden">
          <img
            v-if="currentDatePhoto"
            :key="currentDatePhoto.safeUrl"
            :src="currentDatePhoto.safeUrl"
            referrerpolicy="no-referrer"
            decoding="async"
            draggable="false"
            :alt="currentDatePhoto.caption?.trim() || `${displayName} photo ${activePhotoIndex + 1}`"
            @error="markImageFailed(currentDatePhoto.safeUrl)"
            class="w-full h-full object-cover"
          />
          <img
            v-else-if="effectiveAvatarUrl"
            :key="effectiveAvatarUrl"
            :src="effectiveAvatarUrl"
            referrerpolicy="no-referrer"
            decoding="async"
            draggable="false"
            :alt="`${displayName} photo`"
            @error="markImageFailed(effectiveAvatarUrl)"
            class="w-full h-full object-cover"
          />
          <div
            v-else
            class="w-full h-full flex flex-col items-center justify-center gap-2"
            :class="avatarTone.surface"
          >
            <span class="text-4xl font-extrabold" aria-hidden="true">{{ avatarInitials }}</span>
            <span class="text-xs opacity-75">No photos yet</span>
          </div>

          <div
            v-if="datePhotos.length > 1"
            class="absolute top-3 inset-x-3 flex items-center gap-1.5 z-10"
            role="group"
            :aria-label="`Photo ${activePhotoIndex + 1} of ${datePhotos.length}`"
          >
            <button
              v-for="(photo, idx) in datePhotos"
              :key="photo.id"
              type="button"
              @click="selectDatePhoto(idx)"
              :aria-label="`View photo ${idx + 1} of ${datePhotos.length}`"
              :aria-current="idx === activePhotoIndex ? 'true' : undefined"
              class="flex-1 py-1.5 cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400 rounded-sm"
            >
              <span
                class="block h-1 w-full rounded-full transition-colors duration-200 motion-reduce:transition-none"
                :class="idx === activePhotoIndex ? 'bg-white shadow-sm' : 'bg-white/30'"
              />
            </button>
          </div>

          <template v-if="datePhotos.length > 1">
            <button
              type="button"
              @click="prevDatePhoto"
              aria-label="Previous photo"
              class="absolute left-2.5 top-1/2 -translate-y-1/2 w-8 h-8 rounded-full bg-slate-950/65 hover:bg-slate-950/90 border border-white/15 text-white flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
            >
              <ChevronLeft :size="16" aria-hidden="true" />
            </button>
            <button
              type="button"
              @click="nextDatePhoto"
              aria-label="Next photo"
              class="absolute right-2.5 top-1/2 -translate-y-1/2 w-8 h-8 rounded-full bg-slate-950/65 hover:bg-slate-950/90 border border-white/15 text-white flex items-center justify-center transition-colors cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-rose-400"
            >
              <ChevronRight :size="16" aria-hidden="true" />
            </button>
          </template>

          <div
            class="absolute inset-x-0 bottom-0 bg-gradient-to-t from-slate-950 via-slate-950/75 to-transparent p-4 pt-12 space-y-1.5"
          >
            <p
              v-if="currentDatePhoto?.caption?.trim()"
              class="text-[11px] font-medium text-rose-200/90 line-clamp-1 break-words"
            >
              {{ currentDatePhoto.caption }}
            </p>

            <div class="flex items-center gap-2 min-w-0">
              <h4 class="text-lg font-extrabold text-white truncate">{{ displayName }}</h4>
              <span
                class="w-2.5 h-2.5 rounded-full shrink-0"
                :class="presenceMeta.dotClass"
                :title="presenceMeta.label"
                aria-hidden="true"
              />
              <span class="sr-only">Status: {{ presenceMeta.label }}</span>
            </div>

            <div class="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-300">
              <span
                v-if="profile.core.location.trim()"
                class="inline-flex items-center gap-1 min-w-0 max-w-full"
              >
                <MapPin :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
                <span class="truncate">{{ profile.core.location }}</span>
              </span>
              <span
                v-if="profile.lenses.DATE.showUniversity && profile.core.university.trim()"
                class="inline-flex items-center gap-1 min-w-0 max-w-full"
              >
                <GraduationCap :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
                <span class="truncate max-w-[200px]">{{ profile.core.university }}</span>
              </span>
            </div>
          </div>
        </div>

        <div class="p-4 space-y-4">
          <div
            v-if="lookingForLabel"
            class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full border text-xs font-medium bg-rose-500/15 border-rose-500/30 text-rose-200 max-w-full"
          >
            <Heart :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
            <span class="truncate">{{ lookingForLabel }}</span>
          </div>

          <p
            v-if="profile.lenses.DATE.bio.trim()"
            class="text-xs text-slate-300 leading-relaxed whitespace-pre-line break-words"
          >
            {{ profile.lenses.DATE.bio }}
          </p>
          <p v-else class="text-xs text-slate-500 italic">
            Your DATE bio will appear here...
          </p>

          <div v-if="filledDatePrompts.length > 0" class="space-y-2.5">
            <div
              v-for="prompt in filledDatePrompts"
              :key="prompt.id"
              class="p-3 rounded-xl bg-rose-500/[0.07] border border-rose-500/20 space-y-1"
            >
              <p
                class="flex items-start gap-1.5 text-[10px] font-bold uppercase tracking-wider text-rose-300 break-words"
              >
                <Quote :size="11" class="shrink-0 mt-0.5" aria-hidden="true" />
                <span class="min-w-0 break-words">{{ prompt.question }}</span>
              </p>
              <p class="text-xs text-slate-100 leading-relaxed whitespace-pre-line break-words">
                {{ prompt.answer }}
              </p>
            </div>
          </div>
        </div>
      </template>

      <template v-else>
        <div
          class="h-24 bg-gradient-to-br relative border-b border-white/5"
          :class="lensTheme.banner"
        >
          <span
            class="absolute top-3 right-3 inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-slate-950/65 backdrop-blur-md border border-white/10 text-[10px] font-bold uppercase tracking-wider"
            :class="lensTheme.text"
          >
            <Briefcase v-if="activeLens === 'PRO'" :size="11" aria-hidden="true" />
            <Users v-else :size="11" aria-hidden="true" />
            <span>{{ activeLens }}</span>
          </span>
        </div>

        <div class="px-4 pb-5 -mt-10 relative space-y-4">
          <div class="flex items-end justify-between gap-3">
            <div class="relative w-20 h-20 shrink-0">
              <div
                class="w-20 h-20 rounded-2xl overflow-hidden border-4 border-slate-900 shadow-xl flex items-center justify-center text-xl font-bold"
                :class="
                  effectiveAvatarUrl
                    ? 'bg-slate-800'
                    : `${avatarTone.surface} ${avatarTone.border}`
                "
              >
                <img
                  v-if="effectiveAvatarUrl"
                  :key="effectiveAvatarUrl"
                  :src="effectiveAvatarUrl"
                  width="80"
                  height="80"
                  referrerpolicy="no-referrer"
                  decoding="async"
                  draggable="false"
                  :alt="`${displayName} avatar`"
                  @error="markImageFailed(effectiveAvatarUrl)"
                  class="w-full h-full object-cover"
                />
                <span v-else aria-hidden="true">{{ avatarInitials }}</span>
              </div>

              <span
                class="absolute bottom-0.5 right-0.5 w-4 h-4 rounded-full border-2 border-slate-900"
                :class="presenceMeta.dotClass"
                :title="presenceMeta.label"
                aria-hidden="true"
              />
              <span class="sr-only">Status: {{ presenceMeta.label }}</span>
            </div>

            <span
              v-if="activeLens === 'PRO' && availabilityLabel"
              class="inline-flex items-center gap-1 px-2.5 py-1 rounded-full border text-[10px] font-semibold max-w-[180px]"
              :class="lensTheme.soft"
            >
              <Sparkles :size="11" class="shrink-0" aria-hidden="true" />
              <span class="truncate">{{ availabilityLabel }}</span>
            </span>
          </div>

          <div class="space-y-1">
            <div class="flex items-center gap-1.5 min-w-0">
              <h4 class="text-base font-extrabold text-white truncate">{{ displayName }}</h4>
              <span
                v-if="activeLens === 'PRO' && profile.core.emailVerified && profile.core.email.trim()"
                class="inline-flex shrink-0"
                title="Verified student email"
              >
                <ShieldCheck :size="15" class="text-indigo-400" aria-hidden="true" />
                <span class="sr-only">Verified student email</span>
              </span>
            </div>
            <p class="text-xs text-slate-400 truncate">{{ displayHandle }}</p>

            <p
              v-if="activeLens === 'PRO' && profile.lenses.PRO.headline.trim()"
              class="text-xs font-medium text-indigo-200 pt-1 break-words"
            >
              {{ profile.lenses.PRO.headline }}
            </p>
            <p
              v-else-if="activeLens === 'SOCIAL' && profile.lenses.SOCIAL.vibeStatus.trim()"
              class="inline-flex items-start gap-1.5 text-xs font-medium text-emerald-300 pt-1 max-w-full"
            >
              <Smile :size="13" class="shrink-0 mt-0.5" aria-hidden="true" />
              <span class="min-w-0 break-words">{{ profile.lenses.SOCIAL.vibeStatus }}</span>
            </p>
          </div>

          <div class="space-y-1.5 text-xs text-slate-400">
            <p
              v-if="activeLens === 'PRO' && profile.lenses.PRO.organization.trim()"
              class="flex items-center gap-2 min-w-0"
            >
              <Building2 :size="13" class="text-slate-500 shrink-0" aria-hidden="true" />
              <span class="truncate">{{ profile.lenses.PRO.organization }}</span>
            </p>
            <p
              v-if="profile.core.university.trim()"
              class="flex items-center gap-2 min-w-0"
            >
              <GraduationCap :size="13" class="text-slate-500 shrink-0" aria-hidden="true" />
              <span class="truncate">{{ profile.core.university }}</span>
            </p>
            <p
              v-if="profile.core.location.trim()"
              class="flex items-center gap-2 min-w-0"
            >
              <MapPin :size="13" class="text-slate-500 shrink-0" aria-hidden="true" />
              <span class="truncate">{{ profile.core.location }}</span>
            </p>
          </div>

          <div class="pt-1 border-t border-white/10">
            <p
              v-if="activeBio.trim()"
              class="text-xs text-slate-300 leading-relaxed whitespace-pre-line break-words"
            >
              {{ activeBio }}
            </p>
            <p v-else class="text-xs text-slate-500 italic">
              Add a bio to tell people more about you on {{ activeLens }}.
            </p>
          </div>

          <div v-if="activeTags.length > 0" class="flex flex-wrap gap-1.5">
            <span
              v-for="(tag, idx) in activeTags"
              :key="`${tag}-${idx}`"
              class="px-2.5 py-0.5 rounded-full border text-[11px] font-medium max-w-full truncate"
              :class="lensTheme.chip"
            >
              {{ tag }}
            </span>
          </div>

          <div
            v-if="activeLinks.length > 0"
            class="space-y-1.5 pt-1 border-t border-white/10"
          >
            <a
              v-for="link in activeLinks"
              :key="link.id"
              :href="link.href"
              target="_blank"
              rel="noopener noreferrer"
              class="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-slate-950/60 hover:bg-slate-800/80 border border-white/10 text-xs text-slate-200 hover:text-white transition-colors outline-none focus-visible:ring-2"
              :class="accent.focusRing"
            >
              <span class="truncate font-medium">{{ link.label }}</span>
              <ExternalLink :size="13" class="text-slate-400 shrink-0" aria-hidden="true" />
            </a>
          </div>
        </div>
      </template>
    </article>

    <div class="rounded-2xl bg-slate-900/70 backdrop-blur-xl border border-white/10 p-4 space-y-3">
      <div class="flex items-center justify-between gap-2">
        <span class="text-xs font-semibold text-slate-200">
          {{ activeLens }} profile strength
        </span>
        <span
          class="text-xs font-bold font-mono tabular-nums"
          :class="completionPercentage === 100 ? 'text-emerald-400' : lensTheme.text"
        >
          {{ completionPercentage }}%
        </span>
      </div>

      <div
        class="h-2 w-full rounded-full bg-slate-950 overflow-hidden border border-white/5"
        role="progressbar"
        :aria-valuenow="completionPercentage"
        aria-valuemin="0"
        aria-valuemax="100"
        :aria-label="`${activeLens} profile completion`"
      >
        <div
          class="h-full rounded-full transition-[width] duration-300 ease-out motion-reduce:transition-none"
          :class="completionPercentage === 100 ? 'bg-emerald-500' : lensTheme.bg"
          :style="{ width: `${completionPercentage}%` }"
        />
      </div>

      <div
        v-if="completionPercentage === 100"
        class="flex items-center gap-1.5 text-xs text-emerald-300"
      >
        <CheckCircle2 :size="14" class="shrink-0" aria-hidden="true" />
        <span>All set! Your {{ activeLens }} profile looks great.</span>
      </div>
      <ul v-else-if="completion.missingHints.length > 0" class="space-y-1 text-[11px] text-slate-400">
        <li
          v-for="hint in completion.missingHints.slice(0, 2)"
          :key="hint"
          class="flex items-center gap-1.5"
        >
          <span class="w-1 h-1 rounded-full bg-slate-500 shrink-0" aria-hidden="true" />
          <span>{{ hint }}</span>
        </li>
      </ul>
    </div>
  </div>
</template>