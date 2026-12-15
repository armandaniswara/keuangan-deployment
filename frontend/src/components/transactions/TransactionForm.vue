<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import FormInput from '@/components/ui/Input.vue';
import { CheckIcon } from '@heroicons/vue/24/outline';
import { categoryIcon } from './categoryIcons';
import { useTransactionStore } from '@/stores/transactions';
import type { TransactionFormData } from '@/types';

interface Props {
  modelValue: boolean;
  submitting: boolean;
  saveError: string;
  isEditing?: boolean;
  initialData?: TransactionFormData | null;
}

interface Emits {
  (e: 'update:modelValue', value: boolean): void;
  (e: 'submit', data: TransactionFormData): void;
}

const props = defineProps<Props>();
const emit = defineEmits<Emits>();

const store = useTransactionStore();
function emptyForm(): TransactionFormData {
  const now = new Date();
  return {
    title: '', amount: 0, type: 'PENGELUARAN', category: '', categoryId: null, description: '',
    date: [now.getFullYear(), String(now.getMonth()+1).padStart(2,'0'), String(now.getDate()).padStart(2,'0')].join('-'),
  };
}
const form = ref(emptyForm());
const errors = ref<Partial<Record<keyof TransactionFormData, string>>>({});
const types = { PEMASUKAN: 'Pemasukan', PENGELUARAN: 'Pengeluaran' } as const;
const options = computed(() => store.historyCategories.filter(k =>
  k.jenis === form.value.type && (k.aktif || k.id === props.initialData?.categoryId)
));

function selectType(type: TransactionFormData['type']) {
  if (form.value.type === type) return;
  form.value.type = type;
  form.value.categoryId = null;
  errors.value.category = '';
}

function validateForm(): boolean {
  const newErrors: Partial<Record<keyof TransactionFormData, string>> = {};

  if (!form.value.title.trim()) {
    newErrors.title = 'Judul transaksi wajib diisi';
  }

  if (!form.value.amount || form.value.amount < 1) {
    newErrors.amount = 'Jumlah minimal 1';
  }

  if (!options.value.some(k => k.id === form.value.categoryId)) {
    newErrors.category = 'Kategori wajib diisi';
  }

  if (!form.value.date) {
    newErrors.date = 'Tanggal wajib diisi';
  }

  errors.value = newErrors;
  return Object.keys(newErrors).length === 0;
}

function handleSubmit() {
  if (!validateForm()) return;

  emit('submit', { ...form.value });
}

function handleClose() {
  if (!props.submitting) emit('update:modelValue', false);
}

watch(() => props.modelValue, open => {
  if (open) {
    errors.value = {};
    form.value = props.initialData ? { ...props.initialData } : emptyForm();
  }
});
</script>

<template>
  <Modal
    :model-value="props.modelValue"
    :title="props.isEditing ? 'Edit Transaksi' : 'Tambah Transaksi'"
    size="lg"
    @close="handleClose"
  >
    <form @submit.prevent="handleSubmit" class="space-y-4" novalidate>
      <fieldset>
        <legend class="text-sm font-medium mb-2">Jenis transaksi</legend>
        <div class="grid grid-cols-2 bg-gray-100 dark:bg-gray-900 p-1 rounded-xl">
          <button v-for="(label, type) in types" :key="type" type="button"
            :aria-pressed="form.type === type" @click="selectType(type)"
            class="py-2.5 rounded-lg text-sm font-medium"
            :class="form.type === type ? 'bg-white shadow-sm text-primary-700 dark:bg-gray-700 dark:text-white' : 'text-gray-600 dark:text-gray-300'">
            {{ label }}
          </button>
        </div>
      </fieldset>
      <fieldset>
        <legend class="text-sm font-medium mb-2">Kategori *</legend>
        <div class="grid grid-cols-1 min-[420px]:grid-cols-2 gap-2">
          <button v-for="k in options" :key="k.id" type="button"
            :aria-pressed="form.categoryId === k.id"
            @click="form.categoryId = k.id; errors.category = ''"
            class="flex items-center gap-2 p-3 text-left border rounded-xl text-sm font-medium"
            :class="form.categoryId === k.id ? 'bg-primary-600 border-primary-600 text-white' : 'border-gray-300 dark:border-gray-600 hover:border-primary-500'">
            <component :is="categoryIcon(k.icon)" class="w-5 h-5 shrink-0" />
            <span class="break-words min-w-0">{{ k.nama }}{{ k.aktif ? '' : ' (lama)' }}</span>
            <CheckIcon v-if="form.categoryId === k.id" class="w-4 h-4 ml-auto shrink-0"/>
          </button>
        </div>
        <p v-if="errors.category" role="alert" class="text-sm text-red-600 dark:text-red-400 mt-1">{{ errors.category }}</p>
      </fieldset>
      <FormInput v-model="form.title" label="Judul transaksi" placeholder="Contoh: Gaji bulanan"
        :error="errors.title" required />
      <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <FormInput v-model="form.amount" rupiah placeholder="0" label="Jumlah (Rp)" :error="errors.amount" required />
        <FormInput
          v-model="form.date"
          type="date"
          label="Tanggal"
          :error="errors.date"
          required
        />
      </div>

      <div>
        <label for="transaction-description" class="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1">
          Deskripsi (Opsional)
        </label>
        <textarea id="transaction-description"
          v-model="form.description"
          rows="3"
          class="field"
          placeholder="Catatan tambahan..."
        />
      </div>

      <p v-if="saveError" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ saveError }}</p>
      <div class="flex justify-end gap-2 mt-6 pt-4 border-t border-gray-200 dark:border-gray-700">
        <Button variant="secondary" @click="handleClose">Batal</Button>
        <Button variant="primary" type="submit" :loading="submitting">
          {{ props.isEditing ? 'Update' : 'Simpan' }}
        </Button>
      </div>
    </form>
  </Modal>
</template>
