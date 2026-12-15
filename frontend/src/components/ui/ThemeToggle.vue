<script setup lang="ts">
import { MoonIcon, SunIcon } from '@heroicons/vue/24/outline';
import { useDarkMode } from '@/composables/useDarkMode';

const { isDark, toggle } = useDarkMode();
</script>

<template>
  <button type="button" class="icon-button" @click="toggle"
    :aria-label="isDark ? 'Gunakan mode terang' : 'Gunakan mode gelap'">
    <component :is="isDark ? SunIcon : MoonIcon" class="w-5 h-5" />
  </button>
</template>
