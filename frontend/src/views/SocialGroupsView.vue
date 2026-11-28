<!-- frontend/src/views/SocialGroupsView.vue -->
<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { storeToRefs } from 'pinia';
import {
  ArrowLeft,
  Search,
  Users,
  Plus,
  Check,
  MessageSquare,
  Sparkles,
  X,
} from 'lucide-vue-next';
import { useSocialStore, type Squad } from '../stores/useSocialStore';
import { useChatStore } from '../stores/useChatStore';

const router = useRouter();
const socialStore = useSocialStore();
const chatStore = useChatStore();
const { squads, isLoading } = storeToRefs(socialStore);

const searchQuery = ref('');
const membershipFilter = ref<'all' | 'joined' | 'discover'>('all');
const selectedCategory = ref<'All' | 'Academic' | 'Tech' | 'Hobbies' | 'Sports'>('All');

const showCreateModal = ref(false);
const newGroupName = ref('');
const newGroupDescription = ref('');
const newGroupCategory = ref<'Academic' | 'Tech' | 'Hobbies' | 'Sports'>('Tech');
const newGroupTags = ref('');

const categories: Array<'All' | 'Academic' | 'Tech' | 'Hobbies' | 'Sports'> = [
  'All',
  'Academic',
  'Tech',
  'Hobbies',
  'Sports',
];

onMounted(() => {
  socialStore.fetchSocialData();
});

const joinedCount = computed(() => squads.value.filter(s => s.isJoined).length);

const filteredSquads = computed(() => {
  const q = searchQuery.value.trim().toLowerCase();

  return squads.value.filter(squad => {
    if (membershipFilter.value === 'joined' && !squad.isJoined) return false;
    if (membershipFilter.value === 'discover' && squad.isJoined) return false;
    if (selectedCategory.value !== 'All' && squad.category !== selectedCategory.value) {
      return false;
    }

    if (!q) return true;
    const inName = squad.name.toLowerCase().includes(q);
    const inDesc = squad.description?.toLowerCase().includes(q) ?? false;
    const inTags = squad.tags?.some(t => t.toLowerCase().includes(q)) ?? false;
    return inName || inDesc || inTags;
  });
});

const handleOpenGroupChat = (squad: Squad) => {
  const targetChatId = chatStore.openOrCreateFromSocialChat({
    id: 5000 + squad.id,
    name: squad.name,
    avatar: squad.image,
    message: `Welcome to ${squad.name}!`,
    isGroup: true,
  });
  router.push({ name: 'social-chats', params: { id: String(targetChatId) } });
};

const handleCreateGroup = () => {
  if (!newGroupName.value.trim()) return;
  const parsedTags = newGroupTags.value
    .split(',')
    .map(t => t.trim())
    .filter(Boolean);

  socialStore.createSquad({
    name: newGroupName.value,
    description:
      newGroupDescription.value || `Student community for ${newGroupName.value.trim()}.`,
    category: newGroupCategory.value,
    tags: parsedTags,
  });

  newGroupName.value = '';
  newGroupDescription.value = '';
  newGroupTags.value = '';
  showCreateModal.value = false;
};
</script>

<template>
  <div class="min-h-[calc(100vh-4rem)] bg-slate-950 text-white px-6 py-6">
    <div class="max-w-5xl mx-auto flex flex-col gap-6">
      <!-- HEADER -->
      <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div class="flex items-center gap-3">
          <button
            @click="router.push({ name: 'Social' })"
            class="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 border border-slate-800 text-xs font-semibold text-slate-300 hover:text-white transition cursor-pointer"
          >
            <ArrowLeft :size="15" />
            Back
          </button>
          <div>
            <div class="flex items-center gap-2">
              <h1 class="text-xl font-bold tracking-tight text-white">Social Groups</h1>
              <span
                class="px-2 py-0.5 rounded-full text-[11px] font-bold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20"
              >
                {{ joinedCount }} joined
              </span>
            </div>
            <p class="text-xs text-slate-400 mt-0.5">
              Discover student communities, study squads, and hobby clubs around campus.
            </p>
          </div>
        </div>

        <button
          @click="showCreateModal = true"
          class="self-start sm:self-auto flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs transition shadow-[0_0_12px_rgba(16,185,129,0.25)] cursor-pointer"
        >
          <Plus :size="15" stroke-width="2.5" />
          Create Group
        </button>
      </div>

      <!-- SEARCH & FILTERS BAR -->
      <div
        class="p-4 rounded-2xl bg-slate-900/60 border border-slate-800/80 flex flex-col md:flex-row md:items-center justify-between gap-4"
      >
        <!-- Search -->
        <div class="relative flex-1 max-w-md">
          <Search
            :size="15"
            class="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-500 pointer-events-none"
          />
          <input
            v-model="searchQuery"
            type="text"
            placeholder="Search groups, topics, or tags..."
            class="w-full pl-9 pr-4 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white placeholder-slate-500 focus:outline-none focus:border-emerald-500/50 transition"
          />
        </div>

        <!-- Membership Tabs -->
        <div class="flex items-center gap-1.5 bg-slate-950 p-1 rounded-xl border border-slate-800 self-start">
          <button
            v-for="tab in ([
              { key: 'all', label: 'All Groups' },
              { key: 'joined', label: 'Joined' },
              { key: 'discover', label: 'Discover' },
            ] as const)"
            :key="tab.key"
            @click="membershipFilter = tab.key"
            class="px-3 py-1.5 rounded-lg text-xs font-semibold transition cursor-pointer"
            :class="
              membershipFilter === tab.key
                ? 'bg-emerald-500 text-slate-950 font-bold'
                : 'text-slate-400 hover:text-white'
            "
          >
            {{ tab.label }}
          </button>
        </div>
      </div>

      <!-- CATEGORY PILLS -->
      <div class="flex items-center gap-2 flex-wrap">
        <button
          v-for="cat in categories"
          :key="cat"
          @click="selectedCategory = cat"
          class="px-3 py-1.5 rounded-full text-xs font-semibold border transition cursor-pointer"
          :class="
            selectedCategory === cat
              ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-400'
              : 'bg-slate-900/50 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700'
          "
        >
          {{ cat }}
        </button>
      </div>

      <!-- LOADING SKELETON -->
      <div v-if="isLoading" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        <div
          v-for="i in 6"
          :key="i"
          class="p-4 rounded-2xl bg-slate-900/50 border border-slate-800 flex flex-col gap-3"
        >
          <div class="flex items-center gap-3">
            <div class="w-12 h-12 rounded-xl bg-slate-800 animate-pulse"></div>
            <div class="flex-1 space-y-2">
              <div class="w-28 h-3.5 bg-slate-800 rounded animate-pulse"></div>
              <div class="w-20 h-2.5 bg-slate-800/70 rounded animate-pulse"></div>
            </div>
          </div>
          <div class="w-full h-8 bg-slate-800/50 rounded animate-pulse"></div>
        </div>
      </div>

      <!-- GROUPS GRID -->
      <div
        v-else-if="filteredSquads.length > 0"
        class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <div
          v-for="squad in filteredSquads"
          :key="squad.id"
          class="p-4 rounded-2xl bg-slate-900/70 border border-slate-800 hover:border-emerald-500/40 transition flex flex-col justify-between gap-4 group"
        >
          <div class="flex flex-col gap-3">
            <div class="flex items-start justify-between gap-3">
              <div class="flex items-center gap-3 min-w-0">
                <div
                  class="relative w-12 h-12 rounded-xl overflow-hidden bg-slate-800 border border-slate-700 shrink-0"
                >
                  <img
                    :src="squad.image"
                    :alt="squad.name"
                    class="w-full h-full object-cover group-hover:scale-105 transition-transform"
                  />
                  <span
                    v-if="squad.isJoined && squad.hasActivity"
                    class="absolute top-1 right-1 w-2.5 h-2.5 rounded-full bg-emerald-400 border-2 border-slate-900"
                  ></span>
                </div>
                <div class="min-w-0">
                  <h3 class="text-sm font-bold text-white truncate">{{ squad.name }}</h3>
                  <div class="flex items-center gap-2 text-[11px] text-slate-400 mt-0.5">
                    <span class="flex items-center gap-1">
                      <Users :size="11" class="text-emerald-400" />
                      {{ squad.membersCount }} members
                    </span>
                    <span v-if="squad.category" class="text-slate-600">•</span>
                    <span v-if="squad.category" class="text-slate-400">{{ squad.category }}</span>
                  </div>
                </div>
              </div>
            </div>

            <p class="text-xs text-slate-400 leading-relaxed line-clamp-2">
              {{ squad.description || 'Active student group on Cliq Social.' }}
            </p>

            <div v-if="squad.tags?.length" class="flex flex-wrap gap-1.5">
              <span
                v-for="tag in squad.tags"
                :key="tag"
                class="px-2 py-0.5 rounded-md bg-slate-800/80 border border-slate-700/70 text-[10px] font-semibold text-emerald-400"
              >
                #{{ tag }}
              </span>
            </div>
          </div>

          <!-- CARD ACTIONS -->
          <div class="pt-3 border-t border-slate-800/70 flex items-center gap-2">
            <template v-if="squad.isJoined">
              <button
                @click="handleOpenGroupChat(squad)"
                class="flex-1 py-2 px-3 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer"
              >
                <MessageSquare :size="13" />
                Open Chat
              </button>
              <button
                @click="socialStore.leaveSquad(squad.id)"
                title="Leave group"
                class="py-2 px-3 rounded-xl bg-slate-800 hover:bg-rose-500/15 text-slate-300 hover:text-rose-400 border border-slate-700 hover:border-rose-500/30 text-xs font-semibold flex items-center gap-1 transition cursor-pointer"
              >
                <Check :size="13" />
                Joined
              </button>
            </template>

            <button
              v-else
              @click="socialStore.joinSquad(squad.id)"
              class="w-full py-2 px-3 rounded-xl bg-emerald-500/15 hover:bg-emerald-500 text-emerald-400 hover:text-slate-950 border border-emerald-500/30 font-bold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer"
            >
              <Plus :size="14" stroke-width="2.5" />
              Join Group
            </button>
          </div>
        </div>
      </div>

      <!-- EMPTY STATE -->
      <div
        v-else
        class="py-16 rounded-2xl bg-slate-900/40 border border-slate-800 flex flex-col items-center justify-center gap-2 text-center"
      >
        <Sparkles :size="24" class="text-slate-600" />
        <p class="text-sm font-semibold text-slate-300">No groups match your filters</p>
        <p class="text-xs text-slate-500">Try clearing your search or switching categories.</p>
      </div>
    </div>

    <!-- CREATE GROUP MODAL -->
    <div
      v-if="showCreateModal"
      class="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-sm flex items-center justify-center p-4"
      @click.self="showCreateModal = false"
    >
      <div
        class="w-full max-w-md rounded-2xl bg-slate-900 border border-slate-800 p-5 shadow-2xl flex flex-col gap-4"
      >
        <div class="flex items-center justify-between">
          <h2 class="text-base font-bold text-white">Create a Social Group</h2>
          <button
            @click="showCreateModal = false"
            class="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800 cursor-pointer"
          >
            <X :size="16" />
          </button>
        </div>

        <div class="flex flex-col gap-3">
          <div>
            <label class="block text-[11px] font-semibold text-slate-400 mb-1">Group Name</label>
            <input
              v-model="newGroupName"
              type="text"
              placeholder="e.g. UBB Volleyball Squad"
              class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500"
            />
          </div>

          <div>
            <label class="block text-[11px] font-semibold text-slate-400 mb-1">Category</label>
            <select
              v-model="newGroupCategory"
              class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500"
            >
              <option value="Academic">Academic</option>
              <option value="Tech">Tech</option>
              <option value="Hobbies">Hobbies</option>
              <option value="Sports">Sports</option>
            </select>
          </div>

          <div>
            <label class="block text-[11px] font-semibold text-slate-400 mb-1">Description</label>
            <textarea
              v-model="newGroupDescription"
              rows="2"
              placeholder="What is this group about?"
              class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500 resize-none"
            ></textarea>
          </div>

          <div>
            <label class="block text-[11px] font-semibold text-slate-400 mb-1">
              Tags (comma-separated)
            </label>
            <input
              v-model="newGroupTags"
              type="text"
              placeholder="e.g. Sports, Weekend, Cluj"
              class="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs text-white focus:outline-none focus:border-emerald-500"
            />
          </div>
        </div>

        <div class="flex justify-end gap-2 pt-2">
          <button
            @click="showCreateModal = false"
            class="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-300 cursor-pointer"
          >
            Cancel
          </button>
          <button
            @click="handleCreateGroup"
            :disabled="!newGroupName.trim()"
            class="px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 disabled:opacity-40 text-slate-950 font-bold text-xs transition cursor-pointer"
          >
            Create
          </button>
        </div>
      </div>
    </div>
  </div>
</template>