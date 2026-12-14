<script setup lang="ts">
import { onMounted } from 'vue';
import SocialGrid from '../components/social/SocialGrid.vue';
import SocialFilterSidebar from '../components/social/SocialFilterSidebar.vue';
import { useSocialExploreStore } from '../stores/useSocialExploreStore';

const socialExploreStore = useSocialExploreStore();

onMounted(() => {
  void socialExploreStore.fetchProfiles();
});
</script>

<template>
  <div class="w-full flex-1 min-w-0 bg-slate-950 text-white font-sans">
    <div class="w-full flex flex-col lg:flex-row items-start gap-4 px-4 lg:px-6 py-4 pb-24 md:pb-6">
      <div class="flex-1 min-w-0 w-full">
        <SocialGrid />
      </div>

      <div class="w-full lg:w-72 xl:w-80 shrink-0 lg:sticky lg:top-4">
        <SocialFilterSidebar />
      </div>
    </div>
  </div>
</template>