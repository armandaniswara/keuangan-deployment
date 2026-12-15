<script setup lang="ts">
interface Props {
  type?: 'button' | 'submit' | 'reset';
  variant?: 'primary' | 'secondary' | 'danger' | 'outline' | 'ghost';
  size?: 'sm' | 'md' | 'lg';
  disabled?: boolean;
  loading?: boolean;
  class?: string;
}

const props = withDefaults(defineProps<Props>(), {
  type: 'button',
  variant: 'primary',
  size: 'md',
  disabled: false,
  loading: false,
  class: '',
});

const variantClasses = {
  primary: 'bg-primary-600 hover:bg-primary-700 active:bg-primary-800 dark:bg-primary-600 dark:hover:bg-primary-500 text-white',
  secondary: 'bg-gray-100 hover:bg-gray-200 text-gray-900 dark:bg-gray-700 dark:hover:bg-gray-600 dark:text-white',
  danger: 'bg-red-600 hover:bg-red-700 text-white',
  outline: 'border-2 border-primary-600 text-primary-600 hover:bg-primary-50 dark:hover:bg-primary-900/20',
  ghost: 'text-primary-600 hover:bg-primary-50 dark:hover:bg-primary-900/20',
};

const sizeClasses = {
  sm: 'px-3 py-1.5 text-sm',
  md: 'px-4 py-3 text-sm',
  lg: 'px-6 py-3.5 text-base',
};

const baseClasses = 'inline-flex items-center justify-center font-semibold rounded-xl gap-2 transition-colors focus:outline-none focus:ring-2 focus:ring-primary-500 dark:focus:ring-offset-gray-800 focus:ring-offset-2 disabled:opacity-50 disabled:cursor-not-allowed';
</script>

<template>
  <button
    :type="props.type"
    :disabled="props.disabled || props.loading"
    :class="[
      baseClasses,
      variantClasses[props.variant],
      sizeClasses[props.size],
      props.class,
    ]"
  >
    <span v-if="props.loading" class="spinner"></span>
    <slot />
  </button>
</template>
