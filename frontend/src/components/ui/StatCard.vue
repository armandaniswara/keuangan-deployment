<script setup lang="ts">
import type { Component } from 'vue';

defineProps<{
  title: string;
  value: string;
  icon: Component;
  subtitle: string;
  featured?: boolean;
  expense?: boolean;
}>();
</script>

<template>
  <article class="relative overflow-hidden min-w-0 p-4 sm:p-5 lg:p-6 rounded-2xl shadow-panel"
    :class="featured ? 'bg-primary-600 text-white' : 'panel'">
    <svg v-if="featured" class="absolute right-0 bottom-0 w-3/4 h-full text-primary-200/25"
      viewBox="0 0 300 155" preserveAspectRatio="none" fill="none" stroke="currentColor" aria-hidden="true">
      <path v-for="n in 30" :key="n"
        :d="'M' + (n * 6) + ' 170 C 214 134, 205 ' + (n * 5) + ',320 ' + (n * 6 - 56)" />
    </svg>
    <div class="relative flex flex-wrap gap-2 sm:gap-3 items-center">
      <span class="grid place-items-center rounded-xl w-8 h-8 sm:w-10 sm:h-10"
        :class="featured ? 'bg-white/15' : expense ? 'bg-gray-200 text-gray-600' : 'bg-primary-100 text-primary-600'">
        <component :is="icon" class="w-5 h-5" stroke-width="1.8" />
      </span>
      <h2 class="text-[13px] sm:text-sm font-medium" :class="featured ? 'text-white' : 'text-gray-600 dark:text-gray-200'">
        {{ title }}
      </h2>
    </div>
    <p class="relative mt-3 font-semibold tracking-[-.04em] leading-tight [overflow-wrap:anywhere] max-[374px]:text-2xl"
       :class="featured ? 'text-[28px] lg:text-[30px]' : 'text-[clamp(1.05rem,4vw,1.6rem)] sm:text-[clamp(1.1rem,2.35vw,30px)]'">
      {{ value.replace('\u00a0', ' ') }}
    </p>
    <p class="relative mt-1.5 text-xs" :class="featured ? 'text-primary-100' : 'text-gray-500 dark:text-gray-300'">
      {{ subtitle }}
    </p>
  </article>
</template>
