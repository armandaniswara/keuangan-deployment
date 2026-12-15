<script setup lang="ts">
interface Option {
  value: string;
  label: string;
}

interface Props {
  modelValue: string;
  options: Option[];
  label?: string;
  placeholder?: string;
  error?: string;
  disabled?: boolean;
  required?: boolean;
  id?: string;
  name?: string;
  customClass?: string;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: '',
  options: () => [],
  label: '',
  placeholder: 'Pilih...',
  error: '',
  disabled: false,
  required: false,
  id: '',
  name: '',
  customClass: '',
});

const emit = defineEmits<{
  'update:modelValue': [value: string];
  blur: [];
  focus: [];
}>();

const selectId = props.id || `select-${Math.random().toString(36).substr(2, 9)}`;

function onChange(e: Event) {
  const target = e.target as HTMLSelectElement;
  if (target) {
    emit('update:modelValue', target.value);
  }
}
</script>

<template>
  <div :class="['w-full', customClass]">
    <label v-if="label" :for="selectId" class="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-2">
      {{ label }}
      <span v-if="required" class="text-primary-500 dark:text-primary-300 ml-1">*</span>
    </label>
    <select
      :id="selectId"
      :name="name"
      :value="modelValue"
      :disabled="disabled"
      :required="required"
      :aria-invalid="!!error"
      :aria-describedby="error ? `${selectId}-error` : undefined"
      @change="onChange"
      @blur="$emit('blur')"
      @focus="$emit('focus')"
      class="field"
    >
      <option :value="''" disabled>{{ placeholder }}</option>
      <option v-for="option in options" :key="option.value" :value="option.value">
        {{ option.label }}
      </option>
    </select>
    <p v-if="error" :id="`${selectId}-error`" class="mt-1 text-sm text-red-600 dark:text-red-400" role="alert">
      {{ error }}
    </p>
  </div>
</template>
