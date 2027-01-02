<script setup lang="ts">
import { ref, computed, watch, nextTick, onBeforeUnmount } from 'vue';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import FormInput from '@/components/ui/Input.vue';
import { CameraIcon, CheckIcon } from '@heroicons/vue/24/outline';
import { categoryIcon } from './categoryIcons';
import { useTransactionStore } from '@/stores/transactions';
import { api, apiErrorMessage } from '@/services/api';
import { compressReceiptImage } from '@/utils/imageCompressor';
import { formatCurrency as money } from '@/utils/format';
import type { AllocationRule, ReceiptScanResponse, TransactionFormData } from '@/types';

interface Props {
  modelValue: boolean;
  submitting: boolean;
  saveError: string;
  isEditing?: boolean;
  initialData?: TransactionFormData | null;
  splitRules?: AllocationRule[];
  autoTriggerScan?: boolean;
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
    autoSplit: false,
  };
}
const DEFAULT_SPLIT_RULES: AllocationRule[] = [
  { namaKantong: 'Kebutuhan', peran: 'KEBUTUHAN', mode: 'PERSEN', nilai: 50, aktif: true },
  { namaKantong: 'Keinginan', peran: 'KEINGINAN', mode: 'PERSEN', nilai: 30, aktif: true },
  { namaKantong: 'Tabungan', peran: 'TABUNGAN', mode: 'PERSEN', nilai: 20, aktif: true },
];
const activeRules = computed(() =>
  (props.splitRules?.length ? props.splitRules : DEFAULT_SPLIT_RULES).filter(r => r.aktif)
);
const previewSplits = computed(() => {
  const amt = Number(form.value.amount || 0);
  let remaining = amt;
  return activeRules.value.map(r => {
    const raw = r.mode === 'PERSEN' ? Math.round((amt * r.nilai) / 100) : r.nilai;
    const nominal = Math.max(0, Math.min(remaining, raw));
    remaining = Math.max(0, remaining - nominal);
    return { ...r, nominal };
  });
});
const form = ref(emptyForm());
const errors = ref<Partial<Record<keyof TransactionFormData, string>>>({});
const receiptInput = ref<HTMLInputElement | null>(null);
const scanning = ref(false);
const scanError = ref('');
const scanResult = ref<ReceiptScanResponse | null>(null);
const scanPrompt = ref('');
const lastReceiptFile = ref<File | null>(null);
const previewUrl = ref('');
const types = { PEMASUKAN: 'Pemasukan', PENGELUARAN: 'Pengeluaran' } as const;
const options = computed(() => store.historyCategories.filter(k =>
  k.jenis === form.value.type && (k.aktif || k.id === props.initialData?.categoryId)
));

function clearPreviewUrl() {
  if (previewUrl.value && typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
    URL.revokeObjectURL(previewUrl.value);
  }
  previewUrl.value = '';
}

function resetScanState() {
  clearPreviewUrl();
  scanning.value = false;
  scanError.value = '';
  scanResult.value = null;
  scanPrompt.value = '';
  lastReceiptFile.value = null;
  if (receiptInput.value) receiptInput.value.value = '';
}

function openReceiptPicker() {
  if (scanning.value || props.submitting) return;
  receiptInput.value?.click();
}

async function processReceiptFile(file: File | undefined) {
  if (!file || scanning.value) return;
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    scanError.value = 'Format file harus berupa gambar JPG, PNG, atau WebP.';
    return;
  }
  clearPreviewUrl();
  if (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function') {
    try {
      previewUrl.value = URL.createObjectURL(file);
    } catch {
      previewUrl.value = '';
    }
  }
  lastReceiptFile.value = file;
  scanError.value = '';
  scanResult.value = null;
  scanning.value = true;
  try {
    const prepared = await compressReceiptImage(file);
    const res = await api.scanReceipt(prepared, scanPrompt.value);
    scanResult.value = res;
    form.value.type = res.jenis;
    const validCats = store.historyCategories.filter(k => k.jenis === res.jenis && k.aktif);
    const matchedCat = validCats.find(k => k.id === res.kategoriId) || validCats[0];
    form.value.categoryId = matchedCat ? matchedCat.id : null;
    form.value.title = res.judulSaran || form.value.title;
    form.value.amount = res.total;
    form.value.date = res.tanggal || form.value.date;
    form.value.description = res.deskripsiSaran || '';
    errors.value = {};
  } catch (err) {
    scanError.value = apiErrorMessage(err, 'Gagal memindai struk. Silakan coba foto ulang atau isi manual.');
  } finally {
    scanning.value = false;
    if (receiptInput.value) receiptInput.value.value = '';
  }
}

function onReceiptSelected(event: Event) {
  const input = event.target as HTMLInputElement;
  void processReceiptFile(input.files?.[0]);
}

function onReceiptDrop(event: DragEvent) {
  void processReceiptFile(event.dataTransfer?.files?.[0]);
}

function rescanWithPrompt() {
  if (lastReceiptFile.value) {
    void processReceiptFile(lastReceiptFile.value);
  }
}

onBeforeUnmount(clearPreviewUrl);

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
    resetScanState();
    form.value = props.initialData ? { ...props.initialData } : emptyForm();
    if (!props.isEditing && props.autoTriggerScan) {
      void nextTick(() => openReceiptPicker());
    }
  } else {
    clearPreviewUrl();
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
      <div
        v-if="!props.isEditing"
        @dragover.prevent
        @drop.prevent="onReceiptDrop"
        class="rounded-xl border border-dashed border-gray-300 dark:border-gray-600 bg-gray-50/70 dark:bg-gray-800/60 p-3.5 space-y-2.5"
      >
        <div class="flex flex-wrap items-center gap-3">
          <img
            v-if="previewUrl"
            :src="previewUrl"
            alt="Pratinjau struk"
            width="64"
            height="64"
            class="w-16 h-16 rounded-lg object-cover border border-gray-200 dark:border-gray-700 shrink-0"
          />
          <div class="min-w-0 flex-1">
            <p class="text-sm font-medium text-gray-800 dark:text-gray-100">Scan struk otomatis</p>
            <p class="text-xs text-gray-600 dark:text-gray-300">Unggah atau tarik foto JPG, PNG, atau WebP untuk mengisi form.</p>
          </div>
          <button
            type="button"
            @click="openReceiptPicker"
            :disabled="scanning || props.submitting"
            class="inline-flex items-center gap-1.5 rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-700 px-3 py-2 text-sm font-medium text-gray-800 dark:text-gray-100 hover:bg-gray-100 dark:hover:bg-gray-600 disabled:opacity-60 disabled:cursor-not-allowed cursor-pointer transition-colors"
          >
            <CameraIcon class="w-4 h-4 shrink-0" aria-hidden="true" />
            <span>{{ scanning ? 'Memindai...' : (scanResult ? 'Ganti foto struk' : 'Pilih foto struk') }}</span>
          </button>
        </div>

        <div class="flex flex-col sm:flex-row gap-2">
          <div class="flex-1 min-w-0">
            <label for="receipt-prompt" class="sr-only">Instruksi filter struk (opsional)</label>
            <textarea
              id="receipt-prompt"
              v-model="scanPrompt"
              rows="1"
              maxlength="300"
              :disabled="scanning || props.submitting"
              class="field py-2 text-xs resize-none"
              placeholder="Instruksi opsional, misal: ambil menu kopi saja"
            />
          </div>
          <button
            v-if="lastReceiptFile"
            type="button"
            @click="rescanWithPrompt"
            :disabled="scanning || props.submitting"
            class="rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-700 px-3 py-2 text-xs font-medium text-gray-800 dark:text-gray-100 hover:bg-gray-100 dark:hover:bg-gray-600 disabled:opacity-60 disabled:cursor-not-allowed cursor-pointer whitespace-nowrap transition-colors"
          >
            Pindai ulang
          </button>
        </div>

        <p v-if="scanning" role="status" class="flex items-center gap-2 text-xs text-gray-700 dark:text-gray-200">
          <span class="spinner w-4 h-4 text-primary-600"></span>
          <span>Memindai rincian struk...</span>
        </p>

        <p v-if="scanError" role="alert" class="text-xs font-medium text-red-700 dark:text-red-400">
          {{ scanError }}
        </p>

        <div v-if="scanResult" class="space-y-2 text-xs text-gray-700 dark:text-gray-200">
          <p class="font-medium">
            Struk terbaca: {{ scanResult.merchant || scanResult.judulSaran }} ({{ scanResult.items.length }} item). Periksa kolom di bawah sebelum menyimpan.
          </p>
          <details v-if="scanResult.items.length" class="rounded-lg border border-gray-200 dark:border-gray-700 bg-white dark:bg-gray-900/40 px-3 py-2">
            <summary class="cursor-pointer font-medium">Lihat rincian item</summary>
            <ul class="mt-2 space-y-1 tabular-nums">
              <li v-for="(item, idx) in scanResult.items" :key="idx" class="flex items-center justify-between gap-2">
                <span class="min-w-0 break-words">{{ item.qty }}x {{ item.nama }}</span>
                <span class="shrink-0 font-medium">{{ money(item.subtotal) }}</span>
              </li>
            </ul>
          </details>
        </div>
      </div>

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

      <div v-if="form.type === 'PEMASUKAN' && !props.isEditing" class="rounded-xl border border-gray-200 dark:border-gray-700 p-3.5 space-y-2.5">
        <label class="flex items-center gap-2.5 text-sm font-medium cursor-pointer select-none">
          <input type="checkbox" v-model="form.autoSplit" class="w-4 h-4 rounded cursor-pointer" />
          <span>Terapkan Auto-Split ke Kantong Anggaran</span>
        </label>
        <div v-if="form.autoSplit" class="grid grid-cols-1 sm:grid-cols-3 gap-2 pt-1">
          <div v-for="(s, idx) in previewSplits" :key="idx"
            class="rounded-lg bg-gray-50 dark:bg-gray-800 px-3 py-2 text-xs tabular-nums">
            <p class="text-gray-500 dark:text-gray-300">
              {{ s.namaKantong }} ({{ s.mode === 'PERSEN' ? `${s.nilai}%` : 'Tetap' }})
            </p>
            <p class="font-semibold text-sm mt-0.5">{{ money(s.nominal) }}</p>
          </div>
        </div>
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

      <input
        ref="receiptInput"
        type="file"
        accept="image/jpeg,image/png,image/webp"
        aria-label="Unggah foto struk"
        class="sr-only"
        @change="onReceiptSelected"
      />

      <p v-if="saveError" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ saveError }}</p>
      <div class="flex justify-end gap-2 mt-6 pt-4 border-t border-gray-200 dark:border-gray-700">
        <Button variant="secondary" @click="handleClose">Batal</Button>
        <Button variant="primary" type="submit" :loading="submitting" :disabled="scanning">
          {{ props.isEditing ? 'Update' : 'Simpan' }}
        </Button>
      </div>
    </form>
  </Modal>
</template>
