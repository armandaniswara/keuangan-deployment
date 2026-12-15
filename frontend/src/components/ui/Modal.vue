<script setup lang="ts">
interface Props {
  modelValue: boolean;
  title?: string;
  size?: 'sm' | 'md' | 'lg' | 'xl' | 'full';
  closeOnOverlayClick?: boolean;
  showCloseButton?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
  title: '',
  size: 'md',
  closeOnOverlayClick: true,
  showCloseButton: true,
});

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
  close: [];
}>();

const sizeClasses = {
  sm: 'max-w-sm',
  md: 'max-w-md',
  lg: 'max-w-lg',
  xl: 'max-w-xl',
  full: 'max-w-4xl',
};

function handleOverlayClick() {
  if (props.closeOnOverlayClick) {
    emit('update:modelValue', false);
    emit('close');
  }
}

function handleCloseClick() {
  emit('update:modelValue', false);
  emit('close');
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') {
    emit('update:modelValue', false);
    emit('close');
  }
}
</script>

<template>
  <Transition name="modal">
    <div v-if="modelValue" class="fixed inset-0 z-50 overflow-y-auto" @keydown="handleKeydown">
      <div class="flex min-h-full items-end sm:items-center justify-center sm:p-4">
        <!-- Overlay -->
        <div
          class="fixed inset-0 transition-opacity modal-overlay"
          @click="handleOverlayClick"
          aria-hidden="true"
        />

        <!-- Modal Content -->
        <div
          :class="[
            'relative w-full max-sm:max-w-none max-sm:max-h-[92dvh] max-sm:overflow-y-auto max-sm:overscroll-contain max-sm:rounded-b-none bg-white dark:bg-gray-800 rounded-2xl shadow-xl modal-content',
            sizeClasses[size],
          ]"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="title ? 'modal-title' : undefined"
        >
          <!-- Header -->
          <div v-if="title || showCloseButton" class="max-sm:sticky top-0 z-10 bg-white dark:bg-gray-800 flex items-center justify-between px-4 sm:px-6 py-3 sm:py-4 border-b border-gray-200 dark:border-gray-700">
            <h3 v-if="title" id="modal-title" class="text-lg font-semibold text-gray-900 dark:text-white">
              {{ title }}
            </h3>
            <button
              v-if="showCloseButton"
              @click="handleCloseClick"
              class="p-3 sm:p-1 text-gray-500 hover:text-gray-600 dark:hover:text-gray-300 rounded-lg hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
              aria-label="Tutup modal"
            >
              <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12" />
              </svg>
            </button>
          </div>

          <!-- Body -->
          <div class="p-4 sm:p-6 max-sm:pb-[calc(1.25rem+env(safe-area-inset-bottom))]">
            <slot />
          </div>
        </div>
      </div>
    </div>
  </Transition>


</template>

<style module>
  .modal-enter-active,
  .modal-leave-active {
    transition: all 0.2s ease;
  }
  .modal-enter-from {
    opacity: 0;
  }
  .modal-leave-to {
    opacity: 0;
  }
  </style>
