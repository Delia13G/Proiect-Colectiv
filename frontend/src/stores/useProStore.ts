// frontend/src/stores/useProStore.ts
import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import {
  proService,
  type Project,
  type Talent,
  type Opportunity,
  type ProConnectionItem,
  type ConnectionPayload
} from '../services/proService';

export type { Project, Talent, Opportunity, ProConnectionItem, ConnectionPayload };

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

export interface ProFilterState {
  searchQuery: string;
  selectedDomain: string;
  selectedSkills: string[];
  maxAge: number;
  maxDistance: number;
  availableForInternship: boolean;
  onlyVerifiedStudents: boolean;
}

export const useProStore = defineStore('pro', () => {
  // ==========================================
  // STATE
  // ==========================================
  const projects = ref<Project[]>([]);
  const chats = ref<TeamChat[]>([]);
  const talents = ref<Talent[]>([]);
  const opportunities = ref<Opportunity[]>([]);
  const incomingConnections = ref<ProConnectionItem[]>([]);

  const isLoading = ref<boolean>(false);
  const isTalentsLoading = ref<boolean>(false);
  const isOpportunitiesLoading = ref<boolean>(false);

  // Modals & toast notifications
  const isCreateProjectModalOpen = ref<boolean>(false);
  const isAllProjectsModalOpen = ref<boolean>(false);
  const selectedProjectId = ref<number | null>(null);
  const proToastMessage = ref<string>('');

  const filters = ref<ProFilterState>({
    searchQuery: '',
    selectedDomain: '',
    selectedSkills: [],
    maxAge: 30,
    maxDistance: 50,
    availableForInternship: false,
    onlyVerifiedStudents: false
  });

  // ==========================================
  // GETTERS
  // ==========================================
  const selectedProject = computed<Project | null>(() =>
    projects.value.find((p) => p.id === selectedProjectId.value) ?? null
  );

  const sortedChats = computed(() => {
    return [...chats.value].sort((a, b) => {
      if (a.isPinned && !b.isPinned) return -1;
      if (!a.isPinned && b.isPinned) return 1;
      if (a.isUrgent && !b.isUrgent) return -1;
      if (!a.isUrgent && b.isUrgent) return 1;
      if (a.hasMention && !b.hasMention) return -1;
      if (!a.hasMention && b.hasMention) return 1;

      const aHasUnread = (a.unreadCount || 0) > 0;
      const bHasUnread = (b.unreadCount || 0) > 0;
      if (aHasUnread && !bHasUnread) return -1;
      if (!aHasUnread && bHasUnread) return 1;

      const timeA = a.timestamp ? new Date(a.timestamp).getTime() : 0;
      const timeB = b.timestamp ? new Date(b.timestamp).getTime() : 0;
      return timeB - timeA;
    });
  });

  const activeChatsCount = computed(() => chats.value.length);

  // Instant client-side responsiveness layered over server-filtered talents
  const filteredTalents = computed(() => {
    return talents.value.filter((talent) => {
      const q = filters.value.searchQuery.trim().toLowerCase();
      const matchesSearch =
        q === '' ||
        talent.name.toLowerCase().includes(q) ||
        talent.role.toLowerCase().includes(q) ||
        talent.skills.some((s) => s.toLowerCase().includes(q));

      const matchesDomain =
        filters.value.selectedDomain === '' ||
        (talent.domain ?? '').toLowerCase() === filters.value.selectedDomain.toLowerCase();

      const matchesAge =
        talent.age === null || talent.age === undefined
          ? filters.value.maxAge >= 30
          : talent.age <= filters.value.maxAge;

      const matchesVerified = !filters.value.onlyVerifiedStudents || talent.verified;
      const matchesInternship =
        !filters.value.availableForInternship || Boolean(talent.availableForInternship);

      const matchesSkills =
        filters.value.selectedSkills.length === 0 ||
        filters.value.selectedSkills.some((skill) =>
          talent.skills.some((ts) => ts.toLowerCase() === skill.toLowerCase())
        );

      return (
        matchesSearch &&
        matchesDomain &&
        matchesAge &&
        matchesVerified &&
        matchesInternship &&
        matchesSkills
      );
    });
  });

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

  const fetchProData = async () => {
    if (!localStorage.getItem('token')) return;
    isLoading.value = true;
    try {
      const [loadedProjects, loadedOpps, loadedIncoming] = await Promise.all([
        proService.getProjects(),
        proService.getOpportunities({ page: 0, size: 30 }),
        proService.getConnections('incoming')
      ]);
      projects.value = loadedProjects;
      opportunities.value = loadedOpps.items;
      incomingConnections.value = loadedIncoming;
    } catch (error) {
      console.error('Failed to load PRO workspace data:', error);
    } finally {
      isLoading.value = false;
    }
  };

  const fetchTalents = async () => {
    if (!localStorage.getItem('token')) return;
    isTalentsLoading.value = true;
    try {
      const pageResp = await proService.getTalents({
        q: filters.value.searchQuery,
        domain: filters.value.selectedDomain,
        skills: filters.value.selectedSkills,
        maxAge: filters.value.maxAge,
        maxDistance: filters.value.maxDistance,
        availableForInternship: filters.value.availableForInternship,
        onlyVerifiedStudents: filters.value.onlyVerifiedStudents,
        page: 0,
        size: 50
      });
      talents.value = pageResp.items;
    } catch (error) {
      console.error('Failed to fetch talents:', error);
    } finally {
      isTalentsLoading.value = false;
    }
  };

  const fetchOpportunities = async () => {
    if (!localStorage.getItem('token')) return;
    isOpportunitiesLoading.value = true;
    try {
      const pageResp = await proService.getOpportunities({ page: 0, size: 30 });
      opportunities.value = pageResp.items;
    } catch (error) {
      console.error('Failed to fetch opportunities:', error);
    } finally {
      isOpportunitiesLoading.value = false;
    }
  };

  // Modal controls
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

  const addProject = async (payload: {
    title: string;
    category: string;
    description: string;
    dueDate?: string | null;
  }) => {
    try {
      const created = await proService.createProject({
        title: payload.title.trim(),
        category: payload.category,
        description: payload.description.trim(),
        icon: '🚀',
        dueDate: payload.dueDate || null
      });
      projects.value.unshift(created);
      triggerToast(`Proiectul „${created.title}” a fost adăugat.`);
    } catch (error) {
      console.error('Failed to create project:', error);
      triggerToast('Nu s-a putut crea proiectul.');
    }
  };

  const updateProject = async (
    projectId: number,
    updates: { progress: number; dueSoon: boolean; dueDate?: string | null }
  ) => {
    try {
      const updated = await proService.updateProject(projectId, {
        progress: updates.progress,
        dueSoon: updates.dueSoon,
        dueDate: updates.dueDate
      });
      const idx = projects.value.findIndex((p) => p.id === projectId);
      if (idx !== -1) {
        projects.value[idx] = updated;
      }
      triggerToast(`Progresul pentru „${updated.title}” a fost actualizat la ${updated.progress}%.`);
    } catch (error) {
      console.error('Failed to update project:', error);
      triggerToast('Nu s-a putut actualiza proiectul.');
    }
  };

  const deleteProject = async (projectId: number) => {
    try {
      const targetTitle = projects.value.find((p) => p.id === projectId)?.title ?? 'Proiectul';
      await proService.deleteProject(projectId);
      projects.value = projects.value.filter((p) => p.id !== projectId);
      if (selectedProjectId.value === projectId) {
        selectedProjectId.value = null;
      }
      triggerToast(`Proiectul „${targetTitle}” a fost șters.`);
    } catch (error) {
      console.error('Failed to delete project:', error);
      triggerToast('Nu s-a putut șterge proiectul.');
    }
  };

  const markChatAction = (chatId: number) => {
    const chat = chats.value.find((c) => c.id === chatId);
    if (chat) {
      chat.unreadCount = 0;
      chat.isUrgent = false;
    }
  };

  const sendConnection = async (
    payload: ConnectionPayload
  ): Promise<{ success: boolean; message: string }> => {
    try {
      await proService.sendConnection(payload);
      const talent = talents.value.find((t) => t.id === payload.targetProfileId);
      if (talent) {
        talent.connected = true;
        talent.connectionStatus = 'PENDING_OUTGOING';
      }
      return {
        success: true,
        message: `Solicitarea pentru ${payload.targetName || 'student'} a fost trimisă.`
      };
    } catch (error: any) {
      const msg =
        error?.response?.data?.message || 'Nu s-a putut trimite solicitarea de conectare.';
      return { success: false, message: msg };
    }
  };

  const acceptIncomingConnection = async (connectionId: number) => {
    try {
      const accepted = await proService.acceptConnection(connectionId);
      incomingConnections.value = incomingConnections.value.filter((c) => c.id !== connectionId);
      const talent = talents.value.find((t) => t.userId === accepted.requesterId);
      if (talent) {
        talent.connected = true;
        talent.connectionStatus = 'ACCEPTED';
      }
      triggerToast(`Te-ai conectat cu ${accepted.requesterName}!`);
    } catch (error) {
      console.error('Failed to accept connection:', error);
    }
  };

  const declineIncomingConnection = async (connectionId: number) => {
    try {
      await proService.declineConnection(connectionId);
      incomingConnections.value = incomingConnections.value.filter((c) => c.id !== connectionId);
    } catch (error) {
      console.error('Failed to decline connection:', error);
    }
  };

  const createOpportunity = async (payload: {
    title: string;
    category: string;
    description: string;
    organization?: string;
    domain?: string;
    tags?: string[];
  }) => {
    try {
      const created = await proService.createOpportunity(payload);
      opportunities.value.unshift(created);
      triggerToast(`Oportunitatea „${created.title}” a fost publicată.`);
    } catch (error) {
      console.error('Failed to create opportunity:', error);
      triggerToast('Nu s-a putut publica oportunitatea.');
    }
  };

  const applyToOpportunity = async (opportunityId: number) => {
    const targetJob = opportunities.value.find((j) => j.id === opportunityId);
    try {
      await proService.applyToOpportunity(opportunityId);
      if (targetJob) {
        targetJob.applied = true;
        triggerToast(`Aplicația pentru „${targetJob.title}” a fost înregistrată.`);
      }
    } catch (error: any) {
      if (error?.response?.status === 409 && targetJob) {
        targetJob.applied = true;
      }
      const msg = error?.response?.data?.message || 'Nu s-a putut trimite aplicația.';
      triggerToast(msg);
    }
  };

  const toggleSkill = (skill: string) => {
    const idx = filters.value.selectedSkills.indexOf(skill);
    if (idx > -1) {
      filters.value.selectedSkills.splice(idx, 1);
    } else {
      filters.value.selectedSkills.push(skill);
    }
  };

  const resetFilters = () => {
    filters.value = {
      searchQuery: '',
      selectedDomain: '',
      selectedSkills: [],
      maxAge: 30,
      maxDistance: 50,
      availableForInternship: false,
      onlyVerifiedStudents: false
    };
    fetchTalents();
  };

  return {
    projects,
    chats,
    talents,
    opportunities,
    incomingConnections,
    isLoading,
    isTalentsLoading,
    isOpportunitiesLoading,
    filters,
    isCreateProjectModalOpen,
    isAllProjectsModalOpen,
    selectedProject,
    proToastMessage,
    sortedChats,
    activeChatsCount,
    filteredTalents,
    fetchProData,
    fetchTalents,
    fetchOpportunities,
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
    sendConnection,
    acceptIncomingConnection,
    declineIncomingConnection,
    createOpportunity,
    applyToOpportunity,
    toggleSkill,
    resetFilters
  };
});
