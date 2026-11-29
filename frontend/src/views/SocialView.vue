<script setup lang="ts">
import SocialGrid from '../components/social/SocialGrid.vue';
import SocialFilterSidebar from '../components/social/SocialFilterSidebar.vue';
</script>

<template>
  <div class="w-full flex-1 min-w-0 bg-slate-950 text-white font-sans">
    <div class="w-full flex flex-col lg:flex-row items-start gap-4 px-4 lg:px-6 py-4">
      <!-- Gridul de 3 coloane se extinde pe tot spațiul rămas între sidebar-ul stâng și filtre -->
      <div class="flex-1 min-w-0 w-full">
        <SocialGrid />
      </div>

      <!-- Coloana din dreapta pentru filtre -->
      <div class="w-full lg:w-72 xl:w-80 shrink-0">
        <SocialFilterSidebar />
      </div>
    </div>
  </div>
</template>