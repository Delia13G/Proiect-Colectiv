import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import {
  proService,
  type Project,
  type Talent,
  type Opportunity,
  type ProConnectionItem,
  type ConnectionPayload,
} from '../services/proService';
import {
  getApiErrorMessage,
  isApiError,
  isRequestCanceled,
} from '../services/api';
import { foldText } from '../utils/text';

export type { Project, Talent, Opportunity, ProConnectionItem, ConnectionPayload };

export type ProToastType = 'success' | 'error';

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

const DEFAULT_MAX_AGE = 30;
const DEFAULT_MAX_DISTANCE = 50;
const TOAST_DURATION_MS = 4000;

const createDefaultFilters = (): ProFilterState => ({
  searchQuery: '',
  selectedDomain: '',
  selectedSkills: [],
  maxAge: DEFAULT_MAX_AGE,
  maxDistance: DEFAULT_MAX_DISTANCE,
  availableForInternship: false,
  onlyVerifiedStudents: false,
});

const parseSafeTimestamp = (value?: string | Date): number => {
  if (!value) return 0;
  const ms = value instanceof Date ? value.getTime() : Date.parse(value);
  return Number.isFinite(ms) ? ms : 0;
};

const clampProgress = (value: number): number => {
  if (!Number.isFinite(value)) return 0;
  return Math.min(100, Math.max(0, Math.round(value)));
};

const hasStoredAuthToken = (): boolean => {
  if (typeof localStorage === 'undefined') return false;
  try {
    return Boolean(localStorage.getItem('token')?.trim());
  } catch {
    return false;
  }
};

const extractHttpStatus = (err: unknown): number | null => {
  if (isApiError(err)) return err.status;
  if (typeof err === 'object' && err !== null && 'response' in err) {
    const resp = (err as { response?: { status?: unknown } }).response;
    if (typeof resp?.status === 'number') return resp.status;
  }
  return null;
};

export const useProStore = defineStore('pro', () => {
  const projects = ref<Project[]>([]);
  const chats = ref<TeamChat[]>([]);
  const talents = ref<Talent[]>([]);
  const opportunities = ref<Opportunity[]>([]);
  const incomingConnections = ref<ProConnectionItem[]>([]);

  const isLoading = ref<boolean>(false);
  const isTalentsLoading = ref<boolean>(false);
  const isOpportunitiesLoading = ref<boolean>(false);

  const error = ref<string | null>(null);
  const talentsError = ref<string | null>(null);
  const opportunitiesError = ref<string | null>(null);

  const isMutatingProject = ref<boolean>(false);
  const isCreatingOpportunity = ref<boolean>(false);
  const pendingConnectionIds = ref<Set<number>>(new Set());
  const pendingIncomingIds = ref<Set<number>>(new Set());
  const pendingOpportunityIds = ref<Set<number>>(new Set());

  const isCreateProjectModalOpen = ref<boolean>(false);
  const isAllProjectsModalOpen = ref<boolean>(false);
  const selectedProjectId = ref<number | null>(null);

  const proToastMessage = ref<string>('');
  const proToastType = ref<ProToastType>('success');
  let toastTimer: ReturnType<typeof setTimeout> | null = null;

  const filters = ref<ProFilterState>(createDefaultFilters());

  let proDataSeq = 0;
  let proDataAbort: AbortController | null = null;
  let talentsSeq = 0;
  let talentsAbort: AbortController | null = null;
  let opportunitiesSeq = 0;
  let opportunitiesAbort: AbortController | null = null;

  const selectedProject = computed<Project | null>(
    () => projects.value.find((p) => p.id === selectedProjectId.value) ?? null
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

  const activeFiltersCount = computed(() => {
    let count = 0;
    if (filters.value.searchQuery.trim() !== '') count++;
    if (filters.value.selectedDomain.trim() !== '') count++;
    if (filters.value.selectedSkills.length > 0) count += filters.value.selectedSkills.length;
    if (filters.value.maxAge < DEFAULT_MAX_AGE) count++;
    if (filters.value.maxDistance < DEFAULT_MAX_DISTANCE) count++;
    if (filters.value.availableForInternship) count++;
    if (filters.value.onlyVerifiedStudents) count++;
    return count;
  });

  const filteredTalents = computed(() => {
    const query = foldText(filters.value.searchQuery.trim());
    const domain = filters.value.selectedDomain.trim().toLowerCase();
    const selectedSkillsFolded = filters.value.selectedSkills
      .map((skill) => foldText(skill.trim()))
      .filter(Boolean);

    return talents.value.filter((talent) => {
      if (
        domain !== '' &&
        (talent.domain ?? '').trim().toLowerCase() !== domain
      ) {
        return false;
      }

      if (talent.age === null || talent.age === undefined) {
        if (filters.value.maxAge < DEFAULT_MAX_AGE) return false;
      } else if (talent.age > filters.value.maxAge) {
        return false;
      }

      if (
        talent.distanceKm !== null &&
        talent.distanceKm !== undefined &&
        Number.isFinite(filters.value.maxDistance) &&
        talent.distanceKm > filters.value.maxDistance
      ) {
        return false;
      }

      if (filters.value.onlyVerifiedStudents && !talent.verified) {
        return false;
      }

      if (filters.value.availableForInternship && !talent.availableForInternship) {
        return false;
      }

      if (selectedSkillsFolded.length > 0) {
        const talentSkillsFolded = talent.skills.map((s) => foldText(s.trim()));
        const hasSkill = selectedSkillsFolded.some((skill) =>
          talentSkillsFolded.includes(skill)
        );
        if (!hasSkill) return false;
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

  const isRespondingToConnection = (connectionId: number): boolean =>
    pendingIncomingIds.value.has(connectionId);

  const isApplyingToOpportunity = (opportunityId: number): boolean =>
    pendingOpportunityIds.value.has(opportunityId);

  const clearToast = () => {
    if (toastTimer !== null) {
      clearTimeout(toastTimer);
      toastTimer = null;
    }
    proToastMessage.value = '';
  };

  const triggerToast = (msg: string, type: ProToastType = 'success') => {
    clearToast();
    proToastMessage.value = msg;
    proToastType.value = type;
    toastTimer = setTimeout(() => {
      proToastMessage.value = '';
      toastTimer = null;
    }, TOAST_DURATION_MS);
  };

  const fetchProData = async () => {
    if (!hasStoredAuthToken()) return;

    proDataAbort?.abort();
    const controller = new AbortController();
    proDataAbort = controller;

    const seq = ++proDataSeq;
    isLoading.value = true;
    error.value = null;

    try {
      const [loadedProjects, loadedOpps, loadedIncoming] = await Promise.all([
        proService.getProjects(controller.signal),
        proService.getOpportunities({ page: 0, size: 30 }, controller.signal),
        proService.getConnections('incoming', controller.signal),
      ]);
      if (seq !== proDataSeq) return;

      projects.value = Array.isArray(loadedProjects) ? loadedProjects : [];
      opportunities.value = Array.isArray(loadedOpps?.items) ? loadedOpps.items : [];
      incomingConnections.value = Array.isArray(loadedIncoming) ? loadedIncoming : [];
    } catch (err) {
      if (seq !== proDataSeq || isRequestCanceled(err)) return;
      error.value = getApiErrorMessage(err, 'Failed to load PRO workspace data.');
    } finally {
      if (seq === proDataSeq) {
        isLoading.value = false;
        if (proDataAbort === controller) proDataAbort = null;
      }
    }
  };

  const fetchTalents = async () => {
    if (!hasStoredAuthToken()) return;

    talentsAbort?.abort();
    const controller = new AbortController();
    talentsAbort = controller;

    const seq = ++talentsSeq;
    isTalentsLoading.value = true;
    talentsError.value = null;

    try {
      const pageResp = await proService.getTalents(
        {
          q: filters.value.searchQuery,
          domain: filters.value.selectedDomain,
          skills: filters.value.selectedSkills,
          maxAge: filters.value.maxAge,
          maxDistance: filters.value.maxDistance,
          availableForInternship: filters.value.availableForInternship,
          onlyVerifiedStudents: filters.value.onlyVerifiedStudents,
          page: 0,
          size: 50,
        },
        controller.signal
      );
      if (seq !== talentsSeq) return;

      talents.value = Array.isArray(pageResp?.items) ? pageResp.items : [];
    } catch (err) {
      if (seq !== talentsSeq || isRequestCanceled(err)) return;
      talentsError.value = getApiErrorMessage(err, 'Failed to load talent profiles.');
    } finally {
      if (seq === talentsSeq) {
        isTalentsLoading.value = false;
        if (talentsAbort === controller) talentsAbort = null;
      }
    }
  };

  const fetchOpportunities = async () => {
    if (!hasStoredAuthToken()) return;

    opportunitiesAbort?.abort();
    const controller = new AbortController();
    opportunitiesAbort = controller;

    const seq = ++opportunitiesSeq;
    isOpportunitiesLoading.value = true;
    opportunitiesError.value = null;

    try {
      const pageResp = await proService.getOpportunities(
        { page: 0, size: 30 },
        controller.signal
      );
      if (seq !== opportunitiesSeq) return;

      opportunities.value = Array.isArray(pageResp?.items) ? pageResp.items : [];
    } catch (err) {
      if (seq !== opportunitiesSeq || isRequestCanceled(err)) return;
      opportunitiesError.value = getApiErrorMessage(err, 'Failed to load opportunities.');
    } finally {
      if (seq === opportunitiesSeq) {
        isOpportunitiesLoading.value = false;
        if (opportunitiesAbort === controller) opportunitiesAbort = null;
      }
    }
  };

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
  }): Promise<boolean> => {
    if (isMutatingProject.value) return false;

    const cleanTitle = payload.title.trim();
    const cleanDesc = payload.description.trim();
    if (!cleanTitle || !cleanDesc) return false;

    isMutatingProject.value = true;
    try {
      const created = await proService.createProject({
        title: cleanTitle,
        category: payload.category.trim(),
        description: cleanDesc,
        icon: '🚀',
        dueDate: payload.dueDate || null,
      });
      projects.value = [created, ...projects.value];
      triggerToast(`Project "${created.title}" has been published.`, 'success');
      return true;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not create project.'), 'error');
      return false;
    } finally {
      isMutatingProject.value = false;
    }
  };

  const updateProject = async (
    projectId: number,
    updates: { progress: number; dueSoon: boolean; dueDate?: string | null }
  ): Promise<boolean> => {
    if (isMutatingProject.value) return false;

    isMutatingProject.value = true;
    try {
      const updated = await proService.updateProject(projectId, {
        progress: clampProgress(updates.progress),
        dueSoon: updates.dueSoon,
        dueDate: updates.dueDate || null,
      });
      const idx = projects.value.findIndex((p) => p.id === projectId);
      if (idx !== -1) {
        const next = [...projects.value];
        next[idx] = updated;
        projects.value = next;
      }
      triggerToast(
        `Progress for "${updated.title}" updated to ${updated.progress}%.`,
        'success'
      );
      return true;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not update project.'), 'error');
      return false;
    } finally {
      isMutatingProject.value = false;
    }
  };

  const deleteProject = async (projectId: number): Promise<boolean> => {
    if (isMutatingProject.value) return false;

    isMutatingProject.value = true;
    try {
      const targetTitle =
        projects.value.find((p) => p.id === projectId)?.title ?? 'Project';
      await proService.deleteProject(projectId);
      projects.value = projects.value.filter((p) => p.id !== projectId);
      if (selectedProjectId.value === projectId) {
        selectedProjectId.value = null;
      }
      triggerToast(`Project "${targetTitle}" was deleted.`, 'success');
      return true;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not delete project.'), 'error');
      return false;
    } finally {
      isMutatingProject.value = false;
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
    const targetId = payload.targetProfileId;
    if (pendingConnectionIds.value.has(targetId)) {
      return { success: false, message: 'Connection request is already in progress.' };
    }

    const cleanPitch = payload.pitchMessage.trim();
    if (!cleanPitch) {
      return { success: false, message: 'Please enter a short pitch message.' };
    }

    const nextPending = new Set(pendingConnectionIds.value);
    nextPending.add(targetId);
    pendingConnectionIds.value = nextPending;

    try {
      await proService.sendConnection({
        ...payload,
        pitchMessage: cleanPitch,
      });
      const talent = talents.value.find((t) => t.id === targetId);
      if (talent) {
        talent.connected = true;
        talent.connectionStatus = 'PENDING_OUTGOING';
      }
      const message = `Connection request sent to ${payload.targetName || 'student'}.`;
      triggerToast(message, 'success');
      return { success: true, message };
    } catch (err) {
      if (extractHttpStatus(err) === 409) {
        const talent = talents.value.find((t) => t.id === targetId);
        if (talent) {
          talent.connected = true;
          talent.connectionStatus = 'PENDING_OUTGOING';
        }
      }
      const message = getApiErrorMessage(err, 'Could not send connection request.');
      triggerToast(message, 'error');
      return { success: false, message };
    } finally {
      const cleared = new Set(pendingConnectionIds.value);
      cleared.delete(targetId);
      pendingConnectionIds.value = cleared;
    }
  };

  const acceptIncomingConnection = async (
    connectionId: number
  ): Promise<ProConnectionItem | null> => {
    if (pendingIncomingIds.value.has(connectionId)) return null;

    const nextPending = new Set(pendingIncomingIds.value);
    nextPending.add(connectionId);
    pendingIncomingIds.value = nextPending;

    try {
      const accepted = await proService.acceptConnection(connectionId);
      incomingConnections.value = incomingConnections.value.filter(
        (c) => c.id !== connectionId
      );
      const talent = talents.value.find((t) => t.userId === accepted.requesterId);
      if (talent) {
        talent.connected = true;
        talent.connectionStatus = 'ACCEPTED';
      }
      triggerToast(`You are now connected with ${accepted.requesterName}!`, 'success');
      return accepted;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not accept connection request.'), 'error');
      return null;
    } finally {
      const cleared = new Set(pendingIncomingIds.value);
      cleared.delete(connectionId);
      pendingIncomingIds.value = cleared;
    }
  };

  const declineIncomingConnection = async (connectionId: number): Promise<boolean> => {
    if (pendingIncomingIds.value.has(connectionId)) return false;

    const nextPending = new Set(pendingIncomingIds.value);
    nextPending.add(connectionId);
    pendingIncomingIds.value = nextPending;

    try {
      await proService.declineConnection(connectionId);
      incomingConnections.value = incomingConnections.value.filter(
        (c) => c.id !== connectionId
      );
      return true;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not decline connection request.'), 'error');
      return false;
    } finally {
      const cleared = new Set(pendingIncomingIds.value);
      cleared.delete(connectionId);
      pendingIncomingIds.value = cleared;
    }
  };

  const createOpportunity = async (payload: {
    title: string;
    category: string;
    description: string;
    organization?: string;
    domain?: string;
    tags?: string[];
  }): Promise<boolean> => {
    if (isCreatingOpportunity.value) return false;

    const cleanTitle = payload.title.trim();
    const cleanDesc = payload.description.trim();
    if (!cleanTitle || !cleanDesc) return false;

    isCreatingOpportunity.value = true;
    try {
      const created = await proService.createOpportunity({
        ...payload,
        title: cleanTitle,
        description: cleanDesc,
      });
      opportunities.value = [created, ...opportunities.value];
      triggerToast(`Opportunity "${created.title}" has been published.`, 'success');
      return true;
    } catch (err) {
      triggerToast(getApiErrorMessage(err, 'Could not publish opportunity.'), 'error');
      return false;
    } finally {
      isCreatingOpportunity.value = false;
    }
  };

  const applyToOpportunity = async (
    opportunityId: number,
    message?: string
  ): Promise<boolean> => {
    if (pendingOpportunityIds.value.has(opportunityId)) return false;

    const targetJob = opportunities.value.find((j) => j.id === opportunityId);
    const nextPending = new Set(pendingOpportunityIds.value);
    nextPending.add(opportunityId);
    pendingOpportunityIds.value = nextPending;

    try {
      await proService.applyToOpportunity(opportunityId, message);
      if (targetJob) {
        targetJob.applied = true;
        triggerToast(`Application submitted for "${targetJob.title}".`, 'success');
      } else {
        triggerToast('Application submitted.', 'success');
      }
      return true;
    } catch (err) {
      if (extractHttpStatus(err) === 409 && targetJob) {
        targetJob.applied = true;
      }
      triggerToast(getApiErrorMessage(err, 'Could not submit application.'), 'error');
      return false;
    } finally {
      const cleared = new Set(pendingOpportunityIds.value);
      cleared.delete(opportunityId);
      pendingOpportunityIds.value = cleared;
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
    void fetchTalents();
  };

  const cleanupRequests = () => {
    clearToast();
    proDataAbort?.abort();
    proDataAbort = null;
    talentsAbort?.abort();
    talentsAbort = null;
    opportunitiesAbort?.abort();
    opportunitiesAbort = null;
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
    error,
    talentsError,
    opportunitiesError,
    isMutatingProject,
    isCreatingOpportunity,
    pendingConnectionIds,
    pendingIncomingIds,
    pendingOpportunityIds,
    filters,
    isCreateProjectModalOpen,
    isAllProjectsModalOpen,
    selectedProject,
    proToastMessage,
    proToastType,
    sortedChats,
    activeChatsCount,
    activeFiltersCount,
    filteredTalents,
    isConnecting,
    isRespondingToConnection,
    isApplyingToOpportunity,
    triggerToast,
    clearToast,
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
    resetFilters,
    cleanupRequests,
  };
});