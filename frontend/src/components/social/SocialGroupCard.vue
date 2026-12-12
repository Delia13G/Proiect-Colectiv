<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import { Users, Plus } from 'lucide-vue-next';
import { getAvatarInitials, getAvatarTone } from '../../utils/avatar';
import { sanitizeSafeUrl } from '../../utils/url';

const props = withDefaults(
  defineProps<{
    id: number;
    name: string;
    image?: string | null;
    membersCount: number;
    isJoined: boolean;
    hasActivity?: boolean;
  }>(),
  {
    image: null,
    hasActivity: false,
  }
);

const emit = defineEmits<{
  click: [id: number];
  join: [id: number];
}>();

const displayName = computed(() => props.name.trim() || 'Group');

const safeImageUrl = computed(() =>
  sanitizeSafeUrl(props.image, { allowBlob: true, allowRelative: true })
);

const imageError = ref(false);

watch(safeImageUrl, () => {
  imageError.value = false;
});

const hasValidImage = computed(() => Boolean(safeImageUrl.value) && !imageError.value);
const avatarInitials = computed(() => getAvatarInitials(displayName.value, 2) || '?');
const avatarTone = computed(() => getAvatarTone(displayName.value));

const safeMembersCount = computed(() =>
  typeof props.membersCount === 'number' && Number.isFinite(props.membersCount) && props.membersCount > 0
    ? Math.floor(props.membersCount)
    : 0
);

const membersLabel = computed(() =>
  safeMembersCount.value === 1 ? '1 member' : `${safeMembersCount.value} members`
);
</script>

<template>
  <button
    v-if="isJoined"
    type="button"
    @click="emit('click', id)"
    class="relative w-full flex items-center gap-3 p-2 rounded-xl border border-transparent transition-colors motion-reduce:transition-none text-left outline-none group cursor-pointer hover:bg-white/5 hover:border-white/10 focus-visible:ring-2 focus-visible:ring-emerald-400/70"
  >
    <span
      class="relative shrink-0 w-10 h-10 rounded-xl overflow-hidden border-[1.5px] shadow-md transition-transform motion-reduce:transition-none motion-reduce:transform-none group-hover:scale-105 flex items-center justify-center"
      :class="
        hasValidImage
          ? 'bg-slate-800 border-slate-700/50'
          : `${avatarTone.surface} ${avatarTone.border}`
      "
    >
      <img
        v-if="hasValidImage && safeImageUrl"
        :src="safeImageUrl"
        @error="imageError = true"
        loading="lazy"
        decoding="async"
        referrerpolicy="no-referrer"
        draggable="false"
        class="w-full h-full object-cover"
        alt=""
      />
      <span v-else aria-hidden="true" class="font-bold text-xs">
        {{ avatarInitials }}
      </span>

      <span
        v-if="hasActivity"
        aria-hidden="true"
        class="absolute -top-1 -right-1 w-3 h-3 bg-emerald-400 border-[2px] border-slate-900 rounded-full shadow-[0_0_8px_rgba(52,211,153,0.6)]"
      />
    </span>

    <span class="flex-1 min-w-0 flex flex-col justify-center">
      <span class="text-[13px] font-semibold block truncate text-slate-200 group-hover:text-white transition-colors">
        {{ displayName }}
      </span>
      <span class="flex items-center gap-1 text-[11px] text-slate-500 mt-0.5">
        <Users :size="10" aria-hidden="true" />
        <span>{{ membersLabel }}</span>
      </span>
      <span v-if="hasActivity" class="sr-only">New activity</span>
    </span>
  </button>

  <div
    v-else
    class="relative w-full flex items-center gap-3 p-2 rounded-xl border border-transparent bg-slate-800/20 text-left"
  >
    <div
      class="relative shrink-0 w-10 h-10 rounded-xl overflow-hidden border-[1.5px] shadow-md flex items-center justify-center"
      :class="
        hasValidImage
          ? 'bg-slate-800 border-slate-700/50'
          : `${avatarTone.surface} ${avatarTone.border}`
      "
    >
      <img
        v-if="hasValidImage && safeImageUrl"
        :src="safeImageUrl"
        @error="imageError = true"
        loading="lazy"
        decoding="async"
        referrerpolicy="no-referrer"
        draggable="false"
        class="w-full h-full object-cover"
        alt=""
      />
      <span v-else aria-hidden="true" class="font-bold text-xs">
        {{ avatarInitials }}
      </span>
    </div>

    <div class="flex-1 min-w-0 flex flex-col justify-center">
      <h4 class="text-[13px] font-semibold block truncate text-slate-300">
        {{ displayName }}
      </h4>
      <div class="flex items-center gap-1 text-[11px] text-slate-500 mt-0.5">
        <Users :size="10" aria-hidden="true" />
        <span>{{ membersLabel }}</span>
      </div>
    </div>

    <div class="shrink-0 pl-1">
      <button
        type="button"
        :aria-label="`Join ${displayName}`"
        @click="emit('join', id)"
        class="flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-500/10 hover:bg-emerald-500/20 text-emerald-400 text-[11px] font-bold transition-colors border border-emerald-500/20 hover:border-emerald-500/40 outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 cursor-pointer"
      >
        <Plus :size="12" stroke-width="3" aria-hidden="true" />
        <span>Join</span>
      </button>
    </div>
  </div>
</template>