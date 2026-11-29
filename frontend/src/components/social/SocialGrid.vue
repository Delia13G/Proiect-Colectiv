<!-- frontend/src/components/social/SocialGrid.vue -->
<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  Hand,
  Check,
  MessageCircle,
  Bookmark,
  MapPin,
  BadgeCheck,
  X,
  RotateCcw,
} from 'lucide-vue-next';
import { useSocialExploreStore, type SocialProfile } from '../../stores/useSocialExploreStore';
import { useChatStore } from '../../stores/useChatStore';

const router = useRouter();
const exploreStore = useSocialExploreStore();
const chatStore = useChatStore();

const {
  filteredProfiles,
  filters,
  wavedIds,
  savedIds,
  activeFilterCount,
} = storeToRefs(exploreStore);

const activeProfileModal = ref<SocialProfile | null>(null);

const handleMessagePerson = (person: SocialProfile) => {
  const targetChatId = chatStore.openOrCreateFromSocialChat({
    id: person.id,
    name: person.name,
    avatar: person.avatar,
    active: person.isOnline,
    message: `Hey ${person.name}! Saw you on Cliq Social.`,
    isGroup: false,
  });
  router.push({ name: 'social-chats', params: { id: String(targetChatId) } });
};
</script>

<template>
  <section class="w-full flex-1 min-w-0 flex flex-col gap-5">
    <!-- TOP HEADER & SORT BAR -->
    <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
      <div class="flex items-center gap-2.5">
        <h2 class="text-xs font-bold uppercase tracking-widest text-slate-300">
          Studenți / Explore
        </h2>
        <span
          class="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20"
        >
          {{ filteredProfiles.length }}
        </span>
      </div>

      <div class="flex items-center gap-2 self-start sm:self-auto">
        <span class="text-xs text-slate-400">Sortează:</span>
        <select
          v-model="filters.sortBy"
          class="px-3 py-1.5 rounded-xl bg-slate-900/90 border border-slate-700/80 text-xs font-medium text-slate-200 focus:outline-none focus:border-emerald-500/60 cursor-pointer"
        >
          <option value="recommended">Recomandat</option>
          <option value="nearest">Cel mai aproape</option>
          <option value="online">Online acum</option>
        </select>
      </div>
    </div>

    <!-- FULL-WIDTH 3-COLUMN GRID -->
    <div
      v-if="filteredProfiles.length > 0"
      class="w-full grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4"
    >
      <article
        v-for="person in filteredProfiles"
        :key="person.id"
        class="group rounded-2xl bg-slate-900/65 hover:bg-slate-900/90 border border-white/[0.08] hover:border-emerald-500/35 overflow-hidden transition-all duration-200 flex flex-col justify-between shadow-lg"
      >
        <div>
          <!-- POZĂ MAI MARE ȘI CLARA -->
          <div
            @click="activeProfileModal = person"
            class="relative h-52 w-full overflow-hidden bg-slate-800 cursor-pointer"
          >
            <img
              :src="person.avatar"
              :alt="person.name"
              class="w-full h-full object-cover object-top group-hover:scale-105 transition-transform duration-300"
            />
            <div
              class="absolute inset-0 bg-gradient-to-t from-slate-950 via-slate-950/25 to-transparent"
            />

            <!-- Top-left: Online & Distance -->
            <div class="absolute top-3 left-3 flex items-center gap-1.5">
              <span
                v-if="person.isOnline"
                class="flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-bold bg-emerald-950/85 text-emerald-300 border border-emerald-500/40 backdrop-blur-sm"
              >
                <span class="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
                Online
              </span>
              <span
                class="flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-slate-950/80 text-slate-200 border border-white/10 backdrop-blur-sm"
              >
                <MapPin :size="11" class="text-emerald-400" />
                {{ person.distanceKm }} km
              </span>
            </div>

            <!-- Top-right: Bookmark button -->
            <button
              @click.stop="exploreStore.toggleSaved(person.id)"
              :title="savedIds.includes(person.id) ? 'Elimină din salvate' : 'Salvează profilul'"
              class="absolute top-3 right-3 p-2 rounded-xl bg-slate-950/75 hover:bg-slate-900 border border-white/10 transition cursor-pointer"
              :class="
                savedIds.includes(person.id)
                  ? 'text-emerald-400 border-emerald-500/40'
                  : 'text-slate-300 hover:text-white'
              "
            >
              <Bookmark
                :size="14"
                :fill="savedIds.includes(person.id) ? 'currentColor' : 'none'"
              />
            </button>

            <!-- Bottom overlay: Name, Age, Verified & Faculties -->
            <div class="absolute bottom-3 left-3.5 right-3.5">
              <div class="flex items-center justify-between gap-2">
                <div class="flex items-center gap-1.5 min-w-0">
                  <h3 class="text-base font-bold text-white truncate">
                    {{ person.name }}, {{ person.age }}
                  </h3>
                  <BadgeCheck
                    v-if="person.isVerified"
                    :size="16"
                    class="text-emerald-400 shrink-0"
                    title="Student verificat"
                  />
                </div>
                <span class="text-xs font-medium text-slate-300 truncate shrink-0">
                  {{ person.roleLabel }}
                </span>
              </div>

              <div class="flex items-center gap-1.5 mt-1.5 flex-wrap">
                <span
                  v-for="fac in person.faculties"
                  :key="fac"
                  class="px-2 py-0.5 rounded-md text-[10px] font-bold uppercase tracking-wide bg-slate-800/90 text-emerald-300 border border-emerald-500/25"
                >
                  {{ fac }}
                </span>
              </div>
            </div>
          </div>

          <!-- VIBE & INTEREST TAGS -->
          <div class="p-4 flex flex-col gap-2.5">
            <p class="text-xs text-slate-300 leading-relaxed line-clamp-2">
              {{ person.vibe }}
            </p>
            <div class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in person.interests"
                :key="tag"
                class="px-2 py-0.5 rounded-md text-[10px] font-medium bg-slate-800/70 text-slate-400 border border-slate-700/60"
              >
                #{{ tag }}
              </span>
            </div>
          </div>
        </div>

        <!-- ACTION ROW -->
        <div class="px-4 pb-4 pt-1 flex items-center gap-2">
          <button
            @click="exploreStore.toggleWave(person.id)"
            class="flex-1 py-2.5 px-3 rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer"
            :class="
              wavedIds.includes(person.id)
                ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/50'
                : 'bg-emerald-500 hover:bg-emerald-400 text-slate-950 shadow-[0_0_14px_rgba(16,185,129,0.25)]'
            "
          >
            <Check v-if="wavedIds.includes(person.id)" :size="14" stroke-width="2.5" />
            <Hand v-else :size="14" />
            <span class="truncate">
              {{ wavedIds.includes(person.id) ? 'Salut trimis' : 'Trimite Salut' }}
            </span>
          </button>

          <button
            @click="handleMessagePerson(person)"
            title="Trimite mesaj"
            class="py-2.5 px-3.5 rounded-xl bg-slate-800/90 hover:bg-slate-700 text-slate-200 hover:text-white border border-slate-700/80 text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer shrink-0"
          >
            <MessageCircle :size="14" class="text-emerald-400" />
            <span>Chat</span>
          </button>
        </div>
      </article>
    </div>

    <!-- EMPTY STATE -->
    <div
      v-else
      class="py-16 px-6 rounded-2xl bg-slate-900/50 border border-white/[0.08] flex flex-col items-center justify-center text-center gap-3"
    >
      <p class="text-sm font-semibold text-slate-200">
        Niciun student nu corespunde filtrelor actuale
      </p>
      <p class="text-xs text-slate-400 max-w-sm">
        Încearcă să extinzi intervalul de vârstă, distanța sau să resetezi filtrele active.
      </p>
      <button
        v-if="activeFilterCount > 0"
        @click="exploreStore.resetFilters()"
        class="mt-1 flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition cursor-pointer"
      >
        <RotateCcw :size="13" />
        Resetează toate filtrele
      </button>
    </div>

    <!-- QUICK PROFILE MODAL -->
    <!-- QUICK PROFILE MODAL (FULL UNCROPPED PHOTO) -->
    <div
      v-if="activeProfileModal"
      @click.self="activeProfileModal = null"
      class="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div
        class="w-full max-w-lg rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden shadow-2xl flex flex-col max-h-[90vh]"
      >
        <div class="relative w-full bg-slate-950 flex items-center justify-center p-3 border-b border-slate-800/80">
          <img
            :src="activeProfileModal.avatar"
            :alt="activeProfileModal.name"
            class="max-h-[55vh] w-auto max-w-full rounded-xl object-contain"
          />
          <button
            @click="activeProfileModal = null"
            aria-label="Închide"
            class="absolute top-3 right-3 p-2 rounded-xl bg-slate-900/90 hover:bg-slate-800 text-slate-200 hover:text-white border border-white/10 transition cursor-pointer"
          >
            <X :size="16" />
          </button>
        </div>

        <div class="p-5 flex flex-col gap-4 overflow-y-auto">
          <div class="flex items-start justify-between gap-3">
            <div>
              <h3 class="text-lg font-bold text-white flex items-center gap-1.5">
                {{ activeProfileModal.name }}, {{ activeProfileModal.age }}
                <BadgeCheck
                  v-if="activeProfileModal.isVerified"
                  :size="17"
                  class="text-emerald-400"
                />
              </h3>
              <p class="text-xs text-slate-400 mt-0.5">
                {{ activeProfileModal.roleLabel }} • {{ activeProfileModal.distanceKm }} km distanță
              </p>
            </div>
            <div class="flex gap-1.5 flex-wrap justify-end">
              <span
                v-for="fac in activeProfileModal.faculties"
                :key="fac"
                class="px-2 py-0.5 rounded-md text-[10px] font-bold bg-emerald-500/15 text-emerald-300 border border-emerald-500/30"
              >
                {{ fac }}
              </span>
            </div>
          </div>

          <p class="text-xs text-slate-300 leading-relaxed">
            {{ activeProfileModal.vibe }}
          </p>

          <div v-if="activeProfileModal.interests?.length" class="flex flex-wrap gap-1.5">
            <span
              v-for="tag in activeProfileModal.interests"
              :key="tag"
              class="px-2 py-0.5 rounded-md text-[10px] font-medium bg-slate-800/80 text-slate-300 border border-slate-700/70"
            >
              #{{ tag }}
            </span>
          </div>

          <div class="flex gap-2 pt-1">
            <button
              @click="exploreStore.toggleWave(activeProfileModal.id)"
              class="flex-1 py-2.5 px-3 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition cursor-pointer"
            >
              {{ wavedIds.includes(activeProfileModal.id) ? 'Salut trimis ✓' : 'Trimite Salut' }}
            </button>
            <button
              @click="handleMessagePerson(activeProfileModal)"
              class="py-2.5 px-4 rounded-xl bg-slate-800 hover:bg-slate-700 text-white font-semibold text-xs border border-slate-700 transition cursor-pointer"
            >
              Deschide Chat
            </button>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>