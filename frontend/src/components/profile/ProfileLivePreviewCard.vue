<!-- frontend/src/components/profile/ProfileLivePreviewCard.vue -->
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
  //Flame,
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
import type { ChatLens, ChatPresenceStatus } from '../../types/chat';
import {
  DATE_LOOKING_FOR_OPTIONS,
  PRO_AVAILABILITY_OPTIONS,
  type ProfileCompletionInfo,
  type ProfileLink,
  type UserProfileState,
} from '../../types/profile';

export interface ProfileLivePreviewCardProps {
  profile: UserProfileState;
  activeLens: ChatLens;
  completion: ProfileCompletionInfo;
}

const props = defineProps<ProfileLivePreviewCardProps>();

const lensTheme = computed(() => getLensTheme(props.activeLens));

const displayName = computed(
  () => props.profile.core.fullName.trim() || 'Your Name'
);

const displayHandle = computed(() => {
  const clean = props.profile.core.username.trim().replace(/^@/, '');
  return clean ? `@${clean}` : '@username';
});

const isActiveOnLens = computed(() => props.profile.lenses[props.activeLens].isActive);

const avatarTone = computed(() => getAvatarTone(displayName.value));
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');

// Urmărire erori imagini per URL (se resetează natural la schimbarea pozei)
const failedImageUrls = ref<Record<string, boolean>>({});

const markImageFailed = (url: string) => {
  failedImageUrls.value = { ...failedImageUrls.value, [url]: true };
};

const isUrlRenderable = (raw?: string | null): string | null => {
  const safe = sanitizeSafeUrl(raw, { allowBlob: true, allowRelative: true });
  if (!safe || failedImageUrls.value[safe]) return null;
  return safe;
};

// Avatar efectiv pentru PRO / SOCIAL
const effectiveAvatarUrl = computed<string | null>(() => {
  if (props.activeLens === 'PRO') {
    return isUrlRenderable(
      props.profile.lenses.PRO.avatarOverrideUrl ?? props.profile.core.defaultAvatarUrl
    );
  }
  if (props.activeLens === 'SOCIAL') {
    return isUrlRenderable(
      props.profile.lenses.SOCIAL.avatarOverrideUrl ?? props.profile.core.defaultAvatarUrl
    );
  }
  return isUrlRenderable(
    props.profile.lenses.DATE.photos[0]?.url ?? props.profile.core.defaultAvatarUrl
  );
});

// Galerie foto pentru DATE
const activePhotoIndex = ref(0);

const datePhotos = computed(() =>
  props.profile.lenses.DATE.photos
    .map((photo) => ({
      ...photo,
      safeUrl: isUrlRenderable(photo.url),
    }))
    .filter((photo) => Boolean(photo.safeUrl))
);

watch(
  [() => datePhotos.value.length, () => props.activeLens],
  ([len]) => {
    if (len === 0) {
      activePhotoIndex.value = 0;
    } else if (activePhotoIndex.value >= len) {
      activePhotoIndex.value = len - 1;
    }
  }
);

const currentDatePhoto = computed(() => datePhotos.value[activePhotoIndex.value] ?? null);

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

const statusDotClass = (status: ChatPresenceStatus): string => {
  switch (status) {
    case 'online':
      return 'bg-emerald-500';
    case 'away':
      return 'bg-amber-400';
    case 'busy':
    case 'dnd':
      return 'bg-rose-500';
    default:
      return 'bg-slate-500';
  }
};

const formatValidLinks = (links: readonly ProfileLink[]) =>
  links
    .map((link) => {
      const href = normalizeExternalUrl(link.url);
      if (!href) return null;
      return {
        id: link.id,
        label: link.label.trim() || href.replace(/^https?:\/\//i, ''),
        href,
      };
    })
    .filter((item): item is { id: string; label: string; href: string } => item !== null);

const activeProLinks = computed(() => formatValidLinks(props.profile.lenses.PRO.links));
const activeSocialLinks = computed(() => formatValidLinks(props.profile.lenses.SOCIAL.links));

const filledDatePrompts = computed(() =>
  props.profile.lenses.DATE.prompts.filter(
    (p) => p.question.trim().length > 0 && p.answer.trim().length > 0
  )
);
</script>

<template>
  <div class="space-y-4">
    <!-- Header Preview -->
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

    <!-- CARD PREVIEW -->
    <article
      class="rounded-2xl bg-slate-900/85 backdrop-blur-xl border border-white/10 shadow-2xl overflow-hidden transition-opacity duration-200"
      :class="isActiveOnLens ? 'opacity-100' : 'opacity-75'"
    >
      <!-- Banner Paused -->
      <div
        v-if="!isActiveOnLens"
        class="px-4 py-2 bg-slate-950/90 border-b border-white/10 flex items-center gap-2 text-[11px] font-medium text-slate-300"
      >
        <PauseCircle :size="14" class="text-slate-400 shrink-0" aria-hidden="true" />
        <span>Hidden from {{ activeLens }} discovery while paused</span>
      </div>

      <!-- ==========================================
           A. PREVIEW LENTILA DATE (Card foto + prompts)
           ========================================== -->
      <template v-if="activeLens === 'DATE'">
        <!-- Cover / Carousel Foto -->
        <div class="relative aspect-[4/5] bg-slate-950 overflow-hidden">
          <img
            v-if="currentDatePhoto?.safeUrl"
            :key="currentDatePhoto.safeUrl"
            :src="currentDatePhoto.safeUrl"
            referrerpolicy="no-referrer"
            decoding="async"
            draggable="false"
            :alt="currentDatePhoto.caption || `${displayName} photo`"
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
            <span class="text-4xl font-extrabold">{{ avatarInitials }}</span>
            <span class="text-xs opacity-75">No photos yet</span>
          </div>

          <!-- Progress Bars pentru galerie -->
          <div
            v-if="datePhotos.length > 1"
            class="absolute top-3 inset-x-3 flex items-center gap-1.5 z-10"
            aria-hidden="true"
          >
            <span
              v-for="(photo, idx) in datePhotos"
              :key="photo.id"
              class="h-1 flex-1 rounded-full transition-colors duration-200"
              :class="idx === activePhotoIndex ? 'bg-white shadow-sm' : 'bg-white/30'"
            />
          </div>

          <!-- Controale Prev / Next pe galerie -->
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

          <!-- Gradient bottom overlay cu nume & locație -->
          <div
            class="absolute inset-x-0 bottom-0 bg-gradient-to-t from-slate-950 via-slate-950/75 to-transparent p-4 pt-12 space-y-1.5"
          >
            <p
              v-if="currentDatePhoto?.caption?.trim()"
              class="text-[11px] font-medium text-rose-200/90 line-clamp-1"
            >
              {{ currentDatePhoto.caption }}
            </p>

            <div class="flex items-center gap-2">
              <h4 class="text-lg font-extrabold text-white truncate">{{ displayName }}</h4>
              <span
                class="w-2.5 h-2.5 rounded-full shrink-0"
                :class="statusDotClass(profile.core.presenceStatus)"
                aria-hidden="true"
              />
            </div>

            <div class="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-300">
              <span v-if="profile.core.location.trim()" class="inline-flex items-center gap-1">
                <MapPin :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
                <span class="truncate">{{ profile.core.location }}</span>
              </span>
              <span
                v-if="profile.lenses.DATE.showUniversity && profile.core.university.trim()"
                class="inline-flex items-center gap-1"
              >
                <GraduationCap :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
                <span class="truncate max-w-[200px]">{{ profile.core.university }}</span>
              </span>
            </div>
          </div>
        </div>

        <!-- Conținut DATE (Looking For, Bio, Prompts) -->
        <div class="p-4 space-y-4">
          <div class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full border text-xs font-medium bg-rose-500/12 border-rose-500/30 text-rose-200">
            <Heart :size="12" class="text-rose-400 shrink-0" aria-hidden="true" />
            <span>{{ lookingForLabel }}</span>
          </div>

          <p
            v-if="profile.lenses.DATE.bio.trim()"
            class="text-xs text-slate-300 leading-relaxed whitespace-pre-line"
          >
            {{ profile.lenses.DATE.bio }}
          </p>
          <p v-else class="text-xs text-slate-500 italic">
            Your DATE bio will appear here...
          </p>

          <!-- Prompts -->
          <div v-if="filledDatePrompts.length > 0" class="space-y-2.5">
            <div
              v-for="prompt in filledDatePrompts"
              :key="prompt.id"
              class="p-3 rounded-xl bg-rose-500/[0.07] border border-rose-500/20 space-y-1"
            >
              <p class="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wider text-rose-300">
                <Quote :size="11" class="shrink-0" aria-hidden="true" />
                <span>{{ prompt.question }}</span>
              </p>
              <p class="text-xs text-slate-100 leading-relaxed">
                {{ prompt.answer }}
              </p>
            </div>
          </div>
        </div>
      </template>

      <!-- ==========================================
           B. PREVIEW LENTILA PRO & SOCIAL
           ========================================== -->
      <template v-else>
        <!-- Banner adaptiv pe lens -->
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
          <!-- Avatar + Status -->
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
                :class="statusDotClass(profile.core.presenceStatus)"
                aria-hidden="true"
              />
            </div>

            <!-- Badge Disponibilitate (PRO) -->
            <span
              v-if="activeLens === 'PRO' && availabilityLabel"
              class="inline-flex items-center gap-1 px-2.5 py-1 rounded-full border text-[10px] font-semibold"
              :class="lensTheme.soft"
            >
              <Sparkles :size="11" aria-hidden="true" />
              <span>{{ availabilityLabel }}</span>
            </span>
          </div>

          <!-- Identitate -->
          <div class="space-y-1">
            <div class="flex items-center gap-1.5">
              <h4 class="text-base font-extrabold text-white truncate">{{ displayName }}</h4>
              <ShieldCheck
                v-if="activeLens === 'PRO' && profile.core.emailVerified"
                :size="15"
                class="text-indigo-400 shrink-0"
                aria-hidden="true"
              />
            </div>
            <p class="text-xs text-slate-400 truncate">{{ displayHandle }}</p>

            <!-- Headline PRO sau Vibe SOCIAL -->
            <p
              v-if="activeLens === 'PRO' && profile.lenses.PRO.headline.trim()"
              class="text-xs font-medium text-indigo-200 pt-1"
            >
              {{ profile.lenses.PRO.headline }}
            </p>
            <p
              v-else-if="activeLens === 'SOCIAL' && profile.lenses.SOCIAL.vibeStatus.trim()"
              class="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-300 pt-1"
            >
              <Smile :size="13" class="shrink-0" aria-hidden="true" />
              <span>{{ profile.lenses.SOCIAL.vibeStatus }}</span>
            </p>
          </div>

          <!-- Metadata (Org / University / Location) -->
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

          <!-- Bio -->
          <div class="pt-1 border-t border-white/10">
            <p
              v-if="activeLens === 'PRO' && profile.lenses.PRO.bio.trim()"
              class="text-xs text-slate-300 leading-relaxed whitespace-pre-line"
            >
              {{ profile.lenses.PRO.bio }}
            </p>
            <p
              v-else-if="activeLens === 'SOCIAL' && profile.lenses.SOCIAL.bio.trim()"
              class="text-xs text-slate-300 leading-relaxed whitespace-pre-line"
            >
              {{ profile.lenses.SOCIAL.bio }}
            </p>
            <p v-else class="text-xs text-slate-500 italic">
              Add a bio to tell people more about you on {{ activeLens }}.
            </p>
          </div>

          <!-- Skills (PRO) sau Interests (SOCIAL) -->
          <div
            v-if="
              activeLens === 'PRO'
                ? profile.lenses.PRO.skills.length > 0
                : profile.lenses.SOCIAL.interests.length > 0
            "
            class="flex flex-wrap gap-1.5"
          >
            <span
              v-for="tag in activeLens === 'PRO'
                ? profile.lenses.PRO.skills
                : profile.lenses.SOCIAL.interests"
              :key="tag"
              class="px-2.5 py-0.5 rounded-full border text-[11px] font-medium"
              :class="lensTheme.chip"
            >
              {{ tag }}
            </span>
          </div>

          <!-- Links -->
          <div
            v-if="(activeLens === 'PRO' ? activeProLinks : activeSocialLinks).length > 0"
            class="space-y-1.5 pt-1 border-t border-white/10"
          >
            <a
              v-for="link in activeLens === 'PRO' ? activeProLinks : activeSocialLinks"
              :key="link.id"
              :href="link.href"
              target="_blank"
              rel="noopener noreferrer"
              class="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-slate-950/60 hover:bg-slate-800/80 border border-white/10 text-xs text-slate-200 hover:text-white transition-colors"
            >
              <span class="truncate font-medium">{{ link.label }}</span>
              <ExternalLink :size="13" class="text-slate-400 shrink-0" aria-hidden="true" />
            </a>
          </div>
        </div>
      </template>
    </article>

    <!-- CARD COMPLETARE PROFIL PE LENTILA ACTIVĂ -->
    <div class="rounded-2xl bg-slate-900/70 backdrop-blur-xl border border-white/10 p-4 space-y-3">
      <div class="flex items-center justify-between gap-2">
        <span class="text-xs font-semibold text-slate-200">
          {{ activeLens }} profile strength
        </span>
        <span
          class="text-xs font-bold font-mono tabular-nums"
          :class="completion.percentage === 100 ? 'text-emerald-400' : lensTheme.text"
        >
          {{ completion.percentage }}%
        </span>
      </div>

      <div
        class="h-2 w-full rounded-full bg-slate-950 overflow-hidden border border-white/5"
        role="progressbar"
        :aria-valuenow="completion.percentage"
        aria-valuemin="0"
        aria-valuemax="100"
        :aria-label="`${activeLens} profile completion`"
      >
        <div
          class="h-full rounded-full transition-[width] duration-300 ease-out motion-reduce:transition-none"
          :class="completion.percentage === 100 ? 'bg-emerald-500' : lensTheme.bg"
          :style="{ width: `${completion.percentage}%` }"
        />
      </div>

      <div
        v-if="completion.percentage === 100"
        class="flex items-center gap-1.5 text-xs text-emerald-300"
      >
        <CheckCircle2 :size="14" class="shrink-0" aria-hidden="true" />
        <span>All set! Your {{ activeLens }} profile looks great.</span>
      </div>
      <ul v-else class="space-y-1 text-[11px] text-slate-400">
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