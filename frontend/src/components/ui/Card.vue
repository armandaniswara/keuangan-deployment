<script setup lang="ts">
interface Props {
  title?: string;
  subtitle?: string;
  icon?: string;
  customClass?: string;
  padded?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  title: '',
  subtitle: '',
  icon: '',
  customClass: '',
  padded: true,
});
</script>

<template>
  <div
    :class="[
      'card bg-white dark:bg-gray-800 rounded-xl shadow-sm border border-gray-200 dark:border-gray-700 transition-shadow duration-300 overflow-hidden',
      customClass,
    ]"
  >
    <div v-if="title || icon" class="flex items-center gap-3 px-6 py-3 border-b border-gray-100 dark:border-gray-700 bg-gray-50 dark:bg-gray-700/50">
      <i v-if="icon" :class="['text-primary-600 dark:text-primary-400', icon]"></i>
      <h3 v-if="title" class="font-semibold text-gray-900 dark:text-white">{{ title }}</h3>
      <span v-if="subtitle" class="ml-auto text-sm text-gray-500 dark:text-gray-400">{{ subtitle }}</span>
    </div>
    <div :class="['p-4 md:p-6', padded ? '' : 'p-0']">
      <slot />
    </div>
  </div>
</template>