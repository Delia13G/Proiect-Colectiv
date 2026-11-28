// frontend/src/stores/useSocialStore.ts
import { defineStore } from 'pinia';
import { ref, computed } from 'vue';

export interface Squad {
  id: number;
  name: string;
  image: string;
  membersCount: number;
  isJoined: boolean;
  hasActivity?: boolean;
  description?: string;
  category?: 'Academic' | 'Tech' | 'Hobbies' | 'Sports';
  tags?: string[];
}

export interface SocialChat {
  id: number;
  name: string;
  message: string;
  avatar: string;
  active: boolean;
  timestamp?: string | Date;
  unreadCount?: number;
  isTyping?: boolean;
  messageType?: 'text' | 'image' | 'audio' | 'file';
  hasMention?: boolean;
  isMuted?: boolean;
  isPinned?: boolean;
}

export const useSocialStore = defineStore('social', () => {
  const squads = ref<Squad[]>([]);
  const chats = ref<SocialChat[]>([]);
  const isLoading = ref<boolean>(false);
  const connectionStatus = ref<'connected' | 'connecting' | 'offline'>('connected');

  const sortedChats = computed(() => {
    return [...chats.value].sort((a, b) => {
      if (a.isPinned && !b.isPinned) return -1;
      if (!a.isPinned && b.isPinned) return 1;

      if (a.hasMention && !b.hasMention) return -1;
      if (!a.hasMention && b.hasMention) return 1;

      const aHasUnread = (a.unreadCount || 0) > 0 && !a.isMuted;
      const bHasUnread = (b.unreadCount || 0) > 0 && !b.isMuted;
      if (aHasUnread && !bHasUnread) return -1;
      if (!aHasUnread && bHasUnread) return 1;

      if (a.active && !b.active) return -1;
      if (!a.active && b.active) return 1;

      const timeA = a.timestamp ? new Date(a.timestamp).getTime() : 0;
      const timeB = b.timestamp ? new Date(b.timestamp).getTime() : 0;
      return timeB - timeA;
    });
  });

  const activeFriendsCount = computed(() => chats.value.filter(c => c.active).length);

  const fetchSocialData = async (force = false) => {
    if (!force && squads.value.length > 0 && chats.value.length > 0) return;

    isLoading.value = true;
    try {
      await new Promise(resolve => setTimeout(resolve, 400));

      squads.value = [
        {
          id: 1,
          name: 'Computer Science',
          image: 'https://i.pravatar.cc/150?img=1',
          membersCount: 124,
          isJoined: true,
          hasActivity: true,
          category: 'Academic',
          description: 'Study groups, exam prep, course notes, and lab help for CS students.',
          tags: ['UBB', 'UTCN', 'Algorithms', 'Study'],
        },
        {
          id: 2,
          name: 'Project Team 5',
          image: 'https://i.pravatar.cc/150?img=2',
          membersCount: 8,
          isJoined: true,
          category: 'Tech',
          description: 'Coordinating sprints, UI reviews, and backend tasks for our semester project.',
          tags: ['Vue 3', 'Quarkus', 'Sprint'],
        },
        {
          id: 3,
          name: 'Hackathon Cluj',
          image: 'https://i.pravatar.cc/150?img=3',
          membersCount: 45,
          isJoined: false,
          category: 'Tech',
          description: 'Find teammates, share ideas, and prep for upcoming student hackathons in Cluj.',
          tags: ['Hackathon', 'Pitch', 'Networking'],
        },
        {
          id: 4,
          name: 'Boardgames',
          image: 'https://i.pravatar.cc/150?img=15',
          membersCount: 12,
          isJoined: false,
          category: 'Hobbies',
          description: 'Weekly Catan, Ticket to Ride, and Codenames nights around campus.',
          tags: ['Boardgames', 'Chill', 'Weekend'],
        },
        {
          id: 5,
          name: 'Cluj Running Club',
          image: 'https://i.pravatar.cc/150?img=32',
          membersCount: 38,
          isJoined: false,
          category: 'Sports',
          description: 'Morning and evening 5K/10K runs in Central Park and Cetățuie.',
          tags: ['Running', 'Fitness', 'Outdoors'],
        },
        {
          id: 6,
          name: 'Specialty Coffee & Study',
          image: 'https://i.pravatar.cc/150?img=47',
          membersCount: 27,
          isJoined: false,
          category: 'Hobbies',
          description: 'Co-working sessions at local specialty coffee shops before midterms.',
          tags: ['Coffee', 'Coworking', 'Cluj'],
        },
      ];

      chats.value = [
        { id: 1, name: 'Ioana', message: 'Typing...', avatar: 'https://i.pravatar.cc/150?img=9', active: true, isTyping: true, isPinned: true },
        { id: 2, name: 'Weekend Squad', message: 'Who is joining us?', avatar: 'https://i.pravatar.cc/150?img=11', active: false, unreadCount: 3, hasMention: true },
        { id: 3, name: 'Mihai', message: '', avatar: 'https://i.pravatar.cc/150?img=12', active: true, messageType: 'image' },
        { id: 4, name: 'Spam Bot', message: 'Promotion!', avatar: 'https://i.pravatar.cc/150?img=15', active: false, unreadCount: 15, isMuted: true },
      ];
    } catch (error) {
      console.error('Error fetching social data:', error);
      connectionStatus.value = 'offline';
    } finally {
      isLoading.value = false;
    }
  };

  const toggleMute = (chatId: number) => {
    const chat = chats.value.find(c => c.id === chatId);
    if (chat) {
      chat.isMuted = !chat.isMuted;
    }
  };

  const joinSquad = (squadId: number) => {
    const squad = squads.value.find(s => s.id === squadId);
    if (squad && !squad.isJoined) {
      squad.isJoined = true;
      squad.membersCount++;
    }
  };

  const leaveSquad = (squadId: number) => {
    const squad = squads.value.find(s => s.id === squadId);
    if (squad && squad.isJoined) {
      squad.isJoined = false;
      squad.membersCount = Math.max(1, squad.membersCount - 1);
    }
  };

  const createSquad = (payload: {
    name: string;
    description: string;
    category: 'Academic' | 'Tech' | 'Hobbies' | 'Sports';
    tags?: string[];
  }) => {
    const nextId = squads.value.reduce((max, s) => Math.max(max, s.id), 0) + 1;
    const newSquad: Squad = {
      id: nextId,
      name: payload.name.trim(),
      description: payload.description.trim(),
      category: payload.category,
      tags: payload.tags?.length ? payload.tags : [payload.category, 'Cluj'],
      image: `https://i.pravatar.cc/150?img=${(nextId % 60) + 1}`,
      membersCount: 1,
      isJoined: true,
      hasActivity: true,
    };
    squads.value = [newSquad, ...squads.value];
    return newSquad;
  };

  return {
    squads,
    chats,
    isLoading,
    connectionStatus,
    sortedChats,
    activeFriendsCount,
    fetchSocialData,
    toggleMute,
    joinSquad,
    leaveSquad,
    createSquad,
  };
});