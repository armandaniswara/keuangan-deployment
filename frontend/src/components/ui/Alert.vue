<script setup lang="ts">
import { CheckCircleIcon, ExclamationCircleIcon, ExclamationTriangleIcon, InformationCircleIcon, XMarkIcon } from '@heroicons/vue/24/outline';

interface Props {
  type?: 'success' | 'error' | 'warning' | 'info';
  title?: string;
  dismissible?: boolean;
  customClass?: string;
}

const props = withDefaults(defineProps<Props>(), {
  type: 'info',
  title: '',
  dismissible: false,
  customClass: '',
});

const emit = defineEmits<{
  dismiss: [];
}>();

const variantClasses = {
  success: 'bg-primary-50 border-primary-200 text-primary-800 dark:bg-primary-900/20 dark:border-primary-800 dark:text-primary-200',
  error: 'bg-red-50 border-red-200 text-red-800 dark:bg-red-900/20 dark:border-red-800 dark:text-red-200',
  warning: 'bg-yellow-50 border-yellow-200 text-yellow-800 dark:bg-yellow-900/20 dark:border-yellow-800 dark:text-yellow-200',
  info: 'bg-primary-50 border-primary-200 text-primary-800 dark:bg-primary-900/20 dark:border-primary-800 dark:text-primary-200',
};

const icons = {
  success: CheckCircleIcon,
  error: ExclamationCircleIcon,
  warning: ExclamationTriangleIcon,
  info: InformationCircleIcon,
};
</script>

<template>
  <div
    :class="[
      'flex items-start p-4 rounded-lg border text-sm',
      variantClasses[props.type],
      customClass,
    ]"
    role="alert"
  >
    <div class="flex-shrink-0 mr-3">
      <component :is="icons[props.type]" class="w-5 h-5" />
    </div>
    <div class="flex-1">
      <h4 v-if="title" class="font-semibold">{{ title }}</h4>
      <slot />
    </div>
    <button
      v-if="props.dismissible"
      @click="$emit('dismiss')"
      class="ml-auto mx-1 text-gray-400 hover:text-gray-600 dark:hover:text-gray-300 transition-colors"
      aria-label="Tutup pesan"
    >
      <XMarkIcon class="w-4 h-4" />
    </button>
  </div>
</template>
