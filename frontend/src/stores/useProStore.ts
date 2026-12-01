import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { foldText } from '../utils/text';

// --- INTERFACES: SIDEBAR & PROJECTS ---
export interface Project {
  id: number;
  title: string;
  category: string;
  description?: string;
  icon?: string;
  isNew?: boolean;
  progress?: number;
  dueSoon?: boolean;
}

export interface TeamChat {
  id: number;
  name: string;
  message: string;
  avatar: string;
  unreadCount?: number;
  timestamp?: string | Date;
  role?: 'Backend' | 'Frontend' | 'UI/UX' | 'Team Lead';
  activityStatus?: 'typing' | 'uploading' | 'coding';
  messageType?: 'text' | 'file' | 'code_snippet' | 'link';
  hasMention?: boolean;
  isUrgent?: boolean;
  isPinned?: boolean;
  presence?: 'online' | 'meeting' | 'focus' | 'offline';
  repliesCount?: number;
}

export interface BackendProfile {
  id: number;
  userId: number;
  profileType: string;
  bio: string;
}

export interface Talent {
  id: number;
  name: string;
  age: number;
  role: string;
  verified: boolean;
  avatar: string;
  skills: string[];
  bio?: string;
  connected?: boolean;
  domain?: string;
  distanceKm?: number;
  availableForInternship?: boolean;
}

export interface ConnectionPayload {
  targetProfileId: number;
  targetName: string;
  pitchMessage: string;
}

// --- INTERFACES: FILTERS ---
export interface ProFilterState {
  searchQuery: string;
  selectedDomain: string;
  selectedSkills: string[];
  maxAge: number;
  maxDistance: number;
  availableForInternship: boolean;
  onlyVerifiedStudents: boolean;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');
const REQUEST_TIMEOUT_MS = 10_000;

const buildApiUrl = (path: string): string => `${API_BASE_URL}${path}`;

const parseSafeTimestamp = (value?: string | Date): number => {
  if (!value) return 0;
  const ms = value instanceof Date ? value.getTime() : Date.parse(value);
  return Number.isFinite(ms) ? ms : 0;
};

const fetchWithTimeout = async (
  url: string,
  options: RequestInit = {},
  externalSignal?: AbortSignal
): Promise<Response> => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

  const onExternalAbort = () => controller.abort();
  if (externalSignal) {
    if (externalSignal.aborted) {
      clearTimeout(timer);
      controller.abort();
    } else {
      externalSignal.addEventListener('abort', onExternalAbort, { once: true });
    }
  }

  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } finally {
    clearTimeout(timer);
    externalSignal?.removeEventListener('abort', onExternalAbort);
  }
};

const createDefaultFilters = (): ProFilterState => ({
  searchQuery: '',
  selectedDomain: 'it',
  selectedSkills: [],
  maxAge: 30,
  maxDistance: 50,
  availableForInternship: false,
  onlyVerifiedStudents: false,
});

const DEV_MOCK_TALENTS: Talent[] = [
  {
    id: 1,
    name: 'Andreea',
    age: 21,
    role: 'Junior UX Designer',
    verified: true,
    avatar:
      'https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=160&auto=format&fit=crop&q=80',
    skills: ['Figma', 'UI/UX', 'Research'],
    bio: 'Passionate about wireframing and interactive prototyping.',
    domain: 'it',
    distanceKm: 3,
    availableForInternship: true,
  },
  {
    id: 2,
    name: 'Vlad',
    age: 22,
    role: 'Junior Java Dev',
    verified: true,
    avatar:
      'https://images.unsplash.com/photo-1539571696357-5a69c17a67c6?w=160&auto=format&fit=crop&q=80',
    skills: ['Spring', 'Java', 'SQL'],
    bio: 'Working with relational databases and REST architectures.',
    domain: 'it',
    distanceKm: 5,
    availableForInternship: true,
  },
  {
    id: 3,
    name: 'Elena',
    age: 20,
    role: 'Data Analyst Intern',
    verified: true,
    avatar:
      'https://images.unsplash.com/photo-1517841905240-472988babdf9?w=160&auto=format&fit=crop&q=80',
    skills: ['Python', 'SQL', 'Analytics'],
    bio: 'Passionate about data analysis and visualization.',
    domain: 'it',
    distanceKm: 8,
    availableForInternship: false,
  },
];

export const useProStore = defineStore('pro', () => {
  const projects = ref<Project[]>([]);
  const chats = ref<TeamChat[]>([]);
  const talents = ref<Talent[]>([]);
  const isLoading = ref<boolean>(false);
  const isTalentsLoading = ref<boolean>(false);
  const error = ref<string | null>(null);
  const talentsError = ref<string | null>(null);
  const pendingConnectionIds = ref<Set<number>>(new Set());
  const filters = ref<ProFilterState>(createDefaultFilters());

// Stări modale & notificări proiecte
  const isCreateProjectModalOpen = ref<boolean>(false);
  const isAllProjectsModalOpen = ref<boolean>(false);
  const selectedProjectId = ref<number | null>(null);
  const proToastMessage = ref<string>('');

  let proDataRequestSeq = 0;
  let talentsRequestSeq = 0;
  let talentsAbortController: AbortController | null = null;

  // ==========================================
  // GETTERS
  // ==========================================
  const selectedProject = computed<Project | null>(() =>
    projects.value.find((p) => p.id === selectedProjectId.value) ?? null
  );

  const sortedChats = computed(() =>
    [...chats.value].sort((a, b) => {
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
      if (a.isUrgent !== b.isUrgent) return a.isUrgent ? -1 : 1;
      if (a.hasMention !== b.hasMention) return a.hasMention ? -1 : 1;

      const aHasUnread = (a.unreadCount ?? 0) > 0;
      const bHasUnread = (b.unreadCount ?? 0) > 0;
      if (aHasUnread !== bHasUnread) return aHasUnread ? -1 : 1;

      return parseSafeTimestamp(b.timestamp) - parseSafeTimestamp(a.timestamp);
    })
  );

  const activeChatsCount = computed(() => chats.value.length);

  const filteredTalents = computed(() => {
    const query = foldText(filters.value.searchQuery.trim());
    const domain = filters.value.selectedDomain.trim().toLowerCase();
    const selectedSkillsFolded = filters.value.selectedSkills
      .map((skill) => foldText(skill.trim()))
      .filter(Boolean);

    return talents.value.filter((talent) => {
      if (Number.isFinite(filters.value.maxAge) && talent.age > filters.value.maxAge) {
        return false;
      }

      if (
        Number.isFinite(filters.value.maxDistance) &&
        talent.distanceKm !== undefined &&
        talent.distanceKm > filters.value.maxDistance
      ) {
        return false;
      }

      if (filters.value.onlyVerifiedStudents && !talent.verified) {
        return false;
      }

      if (filters.value.availableForInternship && talent.availableForInternship === false) {
        return false;
      }

      if (
        domain &&
        domain !== 'all' &&
        talent.domain &&
        talent.domain.trim().toLowerCase() !== domain
      ) {
        return false;
      }

      if (selectedSkillsFolded.length > 0) {
        const talentSkillsFolded = talent.skills.map((s) => foldText(s.trim()));
        const hasAnySkill = selectedSkillsFolded.some((skill) =>
          talentSkillsFolded.includes(skill)
        );
        if (!hasAnySkill) return false;
      }

      if (query) {
        const matchesName = foldText(talent.name).includes(query);
        const matchesRole = foldText(talent.role).includes(query);
        const matchesBio = talent.bio ? foldText(talent.bio).includes(query) : false;
        const matchesSkill = talent.skills.some((s) => foldText(s).includes(query));
        if (!matchesName && !matchesRole && !matchesBio && !matchesSkill) {
          return false;
        }
      }

      return true;
    });
  });

  const isConnecting = (profileId: number): boolean =>
    pendingConnectionIds.value.has(profileId);
  
  // ==========================================
  // ACTIONS
  // ==========================================
  const triggerToast = (msg: string) => {
    proToastMessage.value = msg;
    setTimeout(() => {
      if (proToastMessage.value === msg) {
        proToastMessage.value = '';
      }
    }, 4000);
  };
  
  const fetchProData = async (force = false) => {
    if (!force && (isLoading.value || (projects.value.length > 0 && chats.value.length > 0))) {
      return;
    }

    const seq = ++proDataRequestSeq;
    isLoading.value = true;
    error.value = null;

    try {
      await new Promise((resolve) => setTimeout(resolve, 400));
      if (seq !== proDataRequestSeq) return;

      projects.value = [
        {
          id: 1,
          title: 'Collective Project',
          category: 'Web App',
          description: 'Aplicație colaborativă pentru studenți cu arhitectură Vue 3, TypeScript și Quarkus.',
          icon: '💻',
          isNew: true,
          progress: 85
        },
        {
          id: 2,
          title: 'AI Thesis',
          category: 'Research',
          description: 'Cercetare și experimente pe modele de învățare automată și analiză geometrică.',
          icon: '📁',
          progress: 100
        },
        {
          id: 3,
          title: 'Cliq Design',
          category: 'UI/UX',
          description: 'Sistemul de design unificat pentru lentilele Date, Social și Pro.',
          icon: '🎨',
          dueSoon: true,
          progress: 40
        }
      ];
      chats.value = [
        {
          id: 1,
          name: 'Pavel',
          message: 'I uploaded the scripts.',
          avatar: 'https://i.pravatar.cc/150?img=13',
          unreadCount: 1,
          role: 'Backend',
          activityStatus: 'coding',
          isPinned: true,
        },
        {
          id: 2,
          name: 'DevOps Team',
          message: 'Server is down!',
          avatar: 'https://i.pravatar.cc/150?img=33',
          unreadCount: 5,
          isUrgent: true,
          hasMention: true,
        },
        {
          id: 3,
          name: 'Ioana',
          message: 'Design files updated.',
          avatar: 'https://i.pravatar.cc/150?img=5',
          role: 'UI/UX',
          messageType: 'file',
          presence: 'focus',
        },
        {
          id: 4,
          name: 'Andrei',
          message: 'Weekly sync notes.',
          avatar: 'https://i.pravatar.cc/150?img=11',
          presence: 'meeting',
          repliesCount: 3,
        },
      ];
    } catch {
      if (seq !== proDataRequestSeq) return;
      error.value = 'Could not load PRO workspace data.';
    } finally {
      if (seq === proDataRequestSeq) {
        isLoading.value = false;
      }
    }
  };

  // Acțiuni proiecte & modale
  const openCreateModal = () => {
    isCreateProjectModalOpen.value = true;
  };

  const closeCreateModal = () => {
    isCreateProjectModalOpen.value = false;
  };

  const openProjectModal = (projectId: number) => {
    selectedProjectId.value = projectId;
  };

  const closeProjectModal = () => {
    selectedProjectId.value = null;
  };

  const openAllProjectsModal = () => {
    isAllProjectsModalOpen.value = true;
  };

  const closeAllProjectsModal = () => {
    isAllProjectsModalOpen.value = false;
  };

  const addProject = (payload: { title: string; category: string; description: string }) => {
    const nextId = projects.value.reduce((max, p) => Math.max(max, p.id), 0) + 1;
    projects.value.unshift({
      id: nextId,
      title: payload.title.trim(),
      category: payload.category,
      description: payload.description.trim(),
      icon: '🚀',
      isNew: true,
      progress: 0
    });
    triggerToast(`Proiectul „${payload.title.trim()}” a fost adăugat.`);
  };

  const updateProject = (projectId: number, updates: { progress: number; dueSoon: boolean }) => {
    const target = projects.value.find((p) => p.id === projectId);
    if (!target) return;
    target.progress = updates.progress;
    target.dueSoon = updates.dueSoon;
    if (updates.progress === 100) {
      target.dueSoon = false;
    }
    triggerToast(`Progresul pentru „${target.title}” a fost actualizat la ${updates.progress}%.`);
  };

  const deleteProject = (projectId: number) => {
    const idx = projects.value.findIndex((p) => p.id === projectId);
    if (idx === -1) return;
    const [removed] = projects.value.splice(idx, 1);
    if (selectedProjectId.value === projectId) {
      selectedProjectId.value = null;
    }
    triggerToast(`Proiectul „${removed.title}” a fost șters.`);
  };

  const markChatAction = (chatId: number) => {
    const chat = chats.value.find((c) => c.id === chatId);
    if (chat) {
      chat.unreadCount = 0;
      chat.isUrgent = false;
    }
  };

  const fetchTalents = async () => {
    talentsAbortController?.abort();
    const controller = new AbortController();
    talentsAbortController = controller;

    const seq = ++talentsRequestSeq;
    isTalentsLoading.value = true;
    talentsError.value = null;

    try {
      const response = await fetchWithTimeout(
        buildApiUrl('/api/profiles/talents'),
        { credentials: 'include' },
        controller.signal
      );
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const data: unknown = await response.json();
      if (seq !== talentsRequestSeq) return;
      talents.value = Array.isArray(data) ? (data as Talent[]) : [];
    } catch (err) {
      if (seq !== talentsRequestSeq) return;
      if (err instanceof DOMException && err.name === 'AbortError' && controller.signal.aborted) {
        return;
      }

      if (import.meta.env.DEV) {
        talents.value = DEV_MOCK_TALENTS.map((item) => ({
          ...item,
          skills: [...item.skills],
        }));
      } else {
        talentsError.value = 'Could not load talent profiles. Please try again.';
      }
    } finally {
      if (seq === talentsRequestSeq) {
        isTalentsLoading.value = false;
        if (talentsAbortController === controller) {
          talentsAbortController = null;
        }
      }
    }
  };

  const sendConnection = async (
    payload: ConnectionPayload
  ): Promise<{ success: boolean; message: string }> => {
    const targetId = payload.targetProfileId;
    if (pendingConnectionIds.value.has(targetId)) {
      return { success: false, message: 'Connection request is already in progress.' };
    }

    const nextPending = new Set(pendingConnectionIds.value);
    nextPending.add(targetId);
    pendingConnectionIds.value = nextPending;

    const markConnected = () => {
      const talent = talents.value.find((t) => t.id === targetId);
      if (talent) talent.connected = true;
    };

    try {
      const response = await fetchWithTimeout(buildApiUrl('/api/pro/connect'), {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          ...payload,
          pitchMessage: payload.pitchMessage.trim(),
        }),
      });

      if (!response.ok) {
        let serverMessage = `Request failed (${response.status}).`;
        try {
          const body = (await response.json()) as { message?: string };
          if (body.message?.trim()) serverMessage = body.message.trim();
        } catch {
          serverMessage = `Request failed (${response.status}).`;
        }
        return { success: false, message: serverMessage };
      }

      const result = (await response.json()) as { success?: boolean; message?: string };
      const ok = result.success !== false;
      if (ok) markConnected();

      return {
        success: ok,
        message:
          result.message?.trim() ||
          (ok
            ? `Connection request for ${payload.targetName} sent successfully.`
            : 'Could not send connection request.'),
      };
    } catch {
      if (import.meta.env.DEV) {
        await new Promise((resolve) => setTimeout(resolve, 400));
        markConnected();
        return {
          success: true,
          message: `Connection request for ${payload.targetName} sent successfully.`,
        };
      }

      return {
        success: false,
        message: 'Network error while sending connection request. Please try again.',
      };
    } finally {
      const cleared = new Set(pendingConnectionIds.value);
      cleared.delete(targetId);
      pendingConnectionIds.value = cleared;
    }
  };

  const toggleSkill = (skill: string) => {
    const cleaned = skill.trim();
    if (!cleaned) return;
    const folded = foldText(cleaned);
    const idx = filters.value.selectedSkills.findIndex((s) => foldText(s) === folded);
    if (idx > -1) {
      filters.value.selectedSkills.splice(idx, 1);
    } else {
      filters.value.selectedSkills.push(cleaned);
    }
  };

  const resetFilters = () => {
    filters.value = createDefaultFilters();
  };

  return {
    projects,
    chats,
    talents,
    isLoading,
    isTalentsLoading,
    error,
    talentsError,
    pendingConnectionIds,
    filters,

    
  
   
    isConnecting,
    isCreateProjectModalOpen,
    isAllProjectsModalOpen,
    selectedProject,
    proToastMessage,
    sortedChats,
    activeChatsCount,
    filteredTalents,
    fetchProData,
    openCreateModal,
    closeCreateModal,
    openProjectModal,
    closeProjectModal,
    openAllProjectsModal,
    closeAllProjectsModal,
    addProject,
    updateProject,
    deleteProject,
    markChatAction,
    fetchTalents,
    sendConnection,
    toggleSkill,
    resetFilters,
  };
});