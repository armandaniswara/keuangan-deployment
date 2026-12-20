<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { api, apiErrorMessage } from '@/services/api';
import { formatCurrency as money } from '@/utils/format';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import { PlusIcon, TrashIcon, ArrowPathIcon } from '@heroicons/vue/24/outline';

interface RateInfo {
  nilai: number;
  sumber: string;
  updatedAt: string;
}

interface TargetItem {
  id: number;
  lingkup: 'PRIBADI' | 'KITA';
  nama: string;
  targetDasarIdr: number;
  targetDisesuaikanIdr: number;
  terkumpulIdr: number;
  terkumpulDisesuaikanIdr?: number;
  kunciSaldo: boolean;
  pakaiKursUsd: boolean;
  kursAcuanUsd: number | null;
  deltaPersen: number;
  aktif: boolean;
}

interface SummaryResponse {
  kurs: RateInfo;
  totalSaldo: number;
  savedLocked: number;
  availableSaldo: number;
  items: TargetItem[];
}

const props = defineProps<{ lingkup: 'PRIBADI' | 'KITA' }>();
const emit = defineEmits<{ (e: 'updated'): void }>();

const data = ref<SummaryResponse | null>(null);
const fallbackRate = ref<RateInfo | null>(null);
const loading = ref(true);
const busy = ref(false);
const error = ref('');

const showCreate = ref(false);
const draft = ref({ nama: '', targetDasarIdr: null as number | null, kunciSaldo: true, pakaiKursUsd: false });

const actionModal = ref<{ type: 'sisihkan' | 'tarik'; item: TargetItem } | null>(null);
const actionAmount = ref<number | null>(null);

const showRateModal = ref(false);
const manualRate = ref<number | null>(null);

async function fetchPublicUsdRate() {
  try {
    const res = await fetch('https://open.er-api.com/v6/latest/USD');
    if (!res.ok) return;
    const json = await res.json();
    const idr = Number(json?.rates?.IDR);
    if (idr > 0) {
      fallbackRate.value = { nilai: idr, sumber: 'OPEN_ER_API', updatedAt: new Date().toISOString() };
    }
  } catch {
    // Ignore network error when offline
  }
}

async function load() {
  loading.value = !data.value;
  error.value = '';
  try {
    data.value = await api.tabungan<SummaryResponse>('', 'GET', undefined, { lingkup: props.lingkup });
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal memuat data target tabungan. Pastikan backend sudah dijalankan ulang.');
    if (!fallbackRate.value) void fetchPublicUsdRate();
  } finally {
    loading.value = false;
  }
}

async function run(task: () => Promise<void>) {
  if (busy.value) return;
  busy.value = true;
  error.value = '';
  try {
    await task();
    await load();
    emit('updated');
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal memproses perubahan tabungan.');
  } finally {
    busy.value = false;
  }
}

function openCreate() {
  error.value = '';
  draft.value = { nama: '', targetDasarIdr: null, kunciSaldo: true, pakaiKursUsd: false };
  showCreate.value = true;
}

async function submitCreate() {
  await api.tabungan('', 'POST', {
    lingkup: props.lingkup,
    nama: draft.value.nama,
    targetDasarIdr: draft.value.targetDasarIdr || 0,
    kunciSaldo: draft.value.kunciSaldo,
    pakaiKursUsd: draft.value.pakaiKursUsd,
  });
  showCreate.value = false;
}

function openAction(type: 'sisihkan' | 'tarik', item: TargetItem) {
  error.value = '';
  actionAmount.value = null;
  actionModal.value = { type, item };
}

async function submitAction() {
  if (!actionModal.value) return;
  const { type, item } = actionModal.value;
  await api.tabungan(`/${item.id}/${type}`, 'POST', { jumlah: actionAmount.value || 0 });
  actionModal.value = null;
}

async function resetKurs(item: TargetItem) {
  await api.tabungan(`/${item.id}/reset-kurs`, 'POST');
}

async function removeTarget(item: TargetItem) {
  await api.tabungan(`/${item.id}`, 'DELETE');
}

function openRateModal() {
  error.value = '';
  manualRate.value = data.value?.kurs?.nilai ?? 16000;
  showRateModal.value = true;
}

async function submitManualRate() {
  await api.tabungan('/kurs-manual', 'PUT', { nilai: manualRate.value || 0 });
  showRateModal.value = false;
}

function savedDisplay(item: TargetItem): number {
  return item.terkumpulDisesuaikanIdr ?? item.terkumpulIdr;
}

function progressPct(item: TargetItem): number {
  if (!item.targetDisesuaikanIdr) return 0;
  return Math.min(100, Math.round((savedDisplay(item) / item.targetDisesuaikanIdr) * 100));
}

onMounted(load);
watch(() => props.lingkup, load);
defineExpose({ load });
</script>

<template>
  <section class="space-y-4" aria-label="Ringkasan saldo dan target tabungan">
    <div v-if="data" class="grid gap-3 sm:grid-cols-3">
      <article class="panel p-4 sm:p-5">
        <p class="text-xs text-gray-500 dark:text-gray-300">Saldo Bebas Pakai</p>
        <p class="mt-1 text-xl sm:text-2xl font-semibold tracking-tight tabular-nums">{{ money(data.availableSaldo) }}</p>
      </article>
      <article class="panel p-4 sm:p-5">
        <p class="text-xs text-gray-500 dark:text-gray-300">Dana Ditabung</p>
        <p class="mt-1 text-xl sm:text-2xl font-semibold tracking-tight tabular-nums"
          :class="lingkup === 'KITA' ? 'text-[#B72D70] dark:text-pink-300' : 'text-primary-600 dark:text-primary-200'">
          {{ money(data.savedLocked) }}
        </p>
      </article>
      <article class="panel p-4 sm:p-5">
        <p class="text-xs text-gray-500 dark:text-gray-300">Total Kekayaan</p>
        <p class="mt-1 text-xl sm:text-2xl font-semibold tracking-tight tabular-nums">{{ money(data.totalSaldo) }}</p>
      </article>
    </div>

    <div class="panel p-4 sm:p-6 space-y-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="space-y-1">
          <h2 class="text-lg font-semibold tracking-tight">Target tabungan</h2>
          <div class="inline-flex flex-wrap items-center gap-2 text-xs px-2.5 py-1 rounded-lg bg-gray-100 dark:bg-gray-700/70 text-gray-700 dark:text-gray-200 tabular-nums">
            <span>Kurs saat ini:</span>
            <strong v-if="data?.kurs || fallbackRate">1 USD = {{ money((data?.kurs || fallbackRate)!.nilai) }}</strong>
            <span v-else>Memuat kurs...</span>
            <span v-if="data?.kurs || fallbackRate" class="text-gray-500 dark:text-gray-300">
              ({{ (data?.kurs || fallbackRate)!.sumber }})
            </span>
          </div>
        </div>
        <div class="flex flex-wrap gap-2">
          <Button variant="secondary" size="sm" @click="openRateModal">Atur kurs USD</Button>
          <Button size="sm" @click="openCreate"><PlusIcon class="w-4 h-4" />Target baru</Button>
        </div>
      </div>

      <p v-if="error && !showCreate && !actionModal && !showRateModal" role="alert" class="text-sm text-red-600 dark:text-red-400">
        {{ error }}
      </p>

      <div v-if="loading" class="py-6 text-center text-sm text-gray-500 dark:text-gray-300">Memuat target tabungan...</div>
      <p v-else-if="!data?.items.length" class="py-4 text-sm text-gray-500 dark:text-gray-300">
        Belum ada target tabungan. Buat target untuk memisahkan dana simpanan dari saldo bebas pakai.
      </p>
      <ul v-else class="divide-y divide-gray-200 dark:divide-gray-700">
        <li v-for="item in data.items" :key="item.id" class="py-4 first:pt-1 last:pb-1 space-y-2.5">
          <div class="flex flex-wrap items-start justify-between gap-2">
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <h3 class="font-semibold text-base">{{ item.nama }}</h3>
                <span class="text-xs px-2 py-0.5 rounded-full bg-gray-100 dark:bg-gray-700 text-gray-700 dark:text-gray-200">
                  {{ item.kunciSaldo ? 'Kunci saldo' : 'Fleksibel' }}
                </span>
                <span v-if="item.pakaiKursUsd" class="text-xs px-2 py-0.5 rounded-full bg-amber-100 dark:bg-amber-900/40 text-amber-800 dark:text-amber-200">
                  USD {{ item.deltaPersen > 0 ? `+${item.deltaPersen}%` : 'terpantau' }}
                </span>
              </div>
              <p class="text-xs text-gray-500 dark:text-gray-300 mt-1 tabular-nums">
                Terkumpul <strong>{{ money(savedDisplay(item)) }}</strong>
                <span v-if="savedDisplay(item) > item.terkumpulIdr" class="text-emerald-600 dark:text-emerald-300">
                  (+{{ money(savedDisplay(item) - item.terkumpulIdr) }} kurs)
                </span>
                dari <strong>{{ money(item.targetDisesuaikanIdr) }}</strong>
                <span v-if="item.pakaiKursUsd && item.targetDisesuaikanIdr > item.targetDasarIdr">
                  (dasar {{ money(item.targetDasarIdr) }})
                </span>
              </p>
            </div>
            <div class="flex flex-wrap items-center gap-1.5">
              <Button size="sm" @click="openAction('sisihkan', item)">Sisihkan</Button>
              <Button size="sm" variant="secondary" :disabled="item.terkumpulIdr <= 0" @click="openAction('tarik', item)">Tarik</Button>
              <button v-if="item.pakaiKursUsd" type="button" @click="run(() => resetKurs(item))"
                class="icon-button w-9 h-9" aria-label="Reset acuan kurs ke kurs saat ini" title="Reset acuan kurs ke kurs saat ini">
                <ArrowPathIcon class="w-4 h-4" />
              </button>
              <button type="button" @click="run(() => removeTarget(item))"
                class="icon-button w-9 h-9 hover:text-red-600 dark:hover:text-red-400" aria-label="Hapus target tabungan" title="Hapus">
                <TrashIcon class="w-4 h-4" />
              </button>
            </div>
          </div>
          <div class="w-full h-2 rounded-full bg-gray-100 dark:bg-gray-700 overflow-hidden" role="progressbar"
            :aria-valuenow="progressPct(item)" aria-valuemin="0" aria-valuemax="100" :aria-label="`Progres ${item.nama}`">
            <div class="h-full rounded-full transition-all"
              :class="lingkup === 'KITA' ? 'bg-[#B72D70]' : 'bg-primary-600'"
              :style="{ width: progressPct(item) + '%' }"></div>
          </div>
        </li>
      </ul>
    </div>

    <Modal v-model="showCreate" title="Target tabungan baru" size="sm">
      <form class="space-y-4" @submit.prevent="run(submitCreate)">
        <label class="block text-sm font-medium">Nama target
          <input class="field mt-1.5" required maxlength="120" v-model="draft.nama" placeholder="Mis. Dana Darurat" />
        </label>
        <label class="block text-sm font-medium">Target dasar (Rp)
          <input class="field mt-1.5" type="number" required min="1" v-model.number="draft.targetDasarIdr" />
        </label>
        <label class="flex items-center gap-2.5 text-sm cursor-pointer select-none">
          <input type="checkbox" v-model="draft.kunciSaldo" class="w-4 h-4 rounded cursor-pointer" />
          <span>Kunci dana dari Saldo Bebas Pakai</span>
        </label>
        <label class="flex items-center gap-2.5 text-sm cursor-pointer select-none">
          <input type="checkbox" v-model="draft.pakaiKursUsd" class="w-4 h-4 rounded cursor-pointer" />
          <span>Ikuti kurs USD saat ini (jika kurs naik, nilai tabungan & target ikut naik)</span>
        </label>
        <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>
        <div class="flex justify-end gap-2">
          <Button variant="secondary" type="button" @click="showCreate = false">Batal</Button>
          <Button type="submit" :loading="busy">Simpan target</Button>
        </div>
      </form>
    </Modal>

    <Modal :model-value="actionModal !== null" :title="actionModal?.type === 'sisihkan' ? 'Sisihkan dana' : 'Tarik kembali dana'"
      size="sm" @update:model-value="actionModal = null">
      <form class="space-y-4" @submit.prevent="run(submitAction)">
        <p class="text-sm text-gray-600 dark:text-gray-300">
          Target: <strong>{{ actionModal?.item.nama }}</strong>
        </p>
        <label class="block text-sm font-medium">Nominal (Rp)
          <input class="field mt-1.5" type="number" required min="1" v-model.number="actionAmount" />
        </label>
        <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>
        <div class="flex justify-end gap-2">
          <Button variant="secondary" type="button" @click="actionModal = null">Batal</Button>
          <Button type="submit" :loading="busy">Konfirmasi</Button>
        </div>
      </form>
    </Modal>

    <Modal v-model="showRateModal" title="Atur kurs USD/IDR manual" size="sm">
      <form class="space-y-4" @submit.prevent="run(submitManualRate)">
        <label class="block text-sm font-medium">Kurs 1 USD dalam Rupiah
          <input class="field mt-1.5" type="number" required min="1" step="0.01" v-model.number="manualRate" />
        </label>
        <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>
        <div class="flex justify-end gap-2">
          <Button variant="secondary" type="button" @click="showRateModal = false">Batal</Button>
          <Button type="submit" :loading="busy">Simpan kurs</Button>
        </div>
      </form>
    </Modal>
  </section>
</template>
