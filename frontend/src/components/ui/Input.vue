<script setup lang="ts">
import { ref, type Component } from 'vue';
import { EyeIcon, EyeSlashIcon } from '@heroicons/vue/24/outline';

const revealed = ref(false);

interface Props {
  icon?: Component;
  rupiah?: boolean;
  modelValue: string | number;
  type?: string;
  label?: string;
  placeholder?: string;
  error?: string;
  disabled?: boolean;
  required?: boolean;
  id?: string;
  name?: string;
  autocomplete?: string;
  customClass?: string;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: '',
  type: 'text',
  label: '',
  placeholder: '',
  error: '',
  disabled: false,
  required: false,
  id: '',
  name: '',
  autocomplete: 'off',
  customClass: '',
});

const emit = defineEmits<{
  'update:modelValue': [value: string | number];
  blur: [];
  focus: [];
}>();

const inputId = props.id || `input-${Math.random().toString(36).substr(2, 9)}`;

const thousands = new Intl.NumberFormat('id-ID');

function onInput(e: Event) {
  const target = e.target as HTMLInputElement;
  if (!props.rupiah) {
    emit('update:modelValue', target.value);
    return;
  }

  const raw = target.value;
  const caret = target.selectionStart ?? raw.length;
  const rightDigits = raw.slice(caret).replace(/\D/g, '').length;
  const digits = raw.split(',')[0].replace(/\D/g, '');
  const amount = Number(digits);
  if (!Number.isSafeInteger(amount) || /^\s*-/.test(raw)) {
    target.value = props.modelValue ? thousands.format(Number(props.modelValue)) : '';
    return;
  }
  target.value = amount ? thousands.format(amount) : '';
  let pos = target.value.length;
  for (let n = rightDigits; n > 0 && pos > 0; ) {
    if (target.value[--pos] !== '.') n--;
  }
  if ((e as InputEvent).inputType === 'deleteContentBackward' && target.value[pos - 1] === '.') pos--;
  target.setSelectionRange(pos, pos);
  emit('update:modelValue', amount);
}
</script>

<template>
  <div :class="['w-full min-w-0', customClass]">
    <label v-if="label" :for="inputId" class="block text-sm font-medium mb-2">
      {{ label }}<span v-if="required && !icon" class="text-primary-500 dark:text-primary-300 ml-1">*</span>
    </label>
    <div class="relative">
      <component v-if="icon" :is="icon" class="absolute left-4 top-1/2 -translate-y-1/2 w-5 h-5 text-gray-500 dark:text-gray-400 pointer-events-none" />
      <span v-if="rupiah" aria-hidden="true" class="absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none text-sm">Rp</span>
      <input
        :id="inputId"
        :name="name"
        :type="type === 'password' && revealed ? 'text' : type"
        :inputmode="rupiah ? 'numeric' : undefined"
        :value="rupiah ? (modelValue ? thousands.format(Number(modelValue)) : '') : modelValue"
        :placeholder="placeholder"
        :disabled="disabled"
        :required="required"
        :autocomplete="autocomplete"
        :aria-invalid="!!error"
        :aria-describedby="error ? inputId + '-error' : undefined"
        @input="onInput"
        @blur="$emit('blur')"
        @focus="$emit('focus')"
        class="field"
        :class="{ 'pl-12': rupiah, 'pl-12 h-[50px]': icon, 'pr-12': type === 'password' }"
      />
      <button v-if="type === 'password'" type="button"
        class="icon-button absolute right-1.5 top-1/2 -translate-y-1/2"
        :aria-label="revealed ? 'Sembunyikan kata sandi' : 'Tampilkan kata sandi'"
        @click="revealed = !revealed">
        <component :is="revealed ? EyeSlashIcon : EyeIcon" class="w-5 h-5" />
      </button>
    </div>
    <p v-if="error" :id="inputId + '-error'" class="mt-1 text-sm text-red-600 dark:text-red-400" role="alert">
      {{ error }}
    </p>
  </div>
</template>
