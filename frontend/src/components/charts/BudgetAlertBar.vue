<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { api, apiErrorMessage } from '@/services/api';
import { formatCurrency as money } from '@/utils/format';
import type { AllocationRule, BudgetSummary } from '@/types';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import { ExclamationTriangleIcon, PlusIcon, TrashIcon } from '@heroicons/vue/24/outline';

const props = defineProps<{ lingkup: 'PRIBADI' | 'KITA'; bulan?: string }>();
const emit = defineEmits<{ (e: 'updated', rules: AllocationRule[]): void }>();

const data = ref<BudgetSummary | null>(null);
const loading = ref(true);
const busy = ref(false);
const error = ref('');

const showRulesModal = ref(false);
const draftRules = ref<AllocationRule[]>([]);

const showThresholdModal = ref(false);
const draftWaspada = ref(70);
const draftKritis = ref(90);
const draftPlafonManual = ref<number | null>(null);

const DEFAULT_RULES: AllocationRule[] = [
  { namaKantong: 'Kebutuhan', peran: 'KEBUTUHAN', mode: 'PERSEN', nilai: 50, aktif: true },
  { namaKantong: 'Keinginan', peran: 'KEINGINAN', mode: 'PERSEN', nilai: 30, aktif: true },
  { namaKantong: 'Tabungan', peran: 'TABUNGAN', mode: 'PERSEN', nilai: 20, aktif: true },
];

const activeRules = computed(() => data.value?.rules?.length ? data.value.rules : DEFAULT_RULES);

const statusMeta = computed(() => {
  const s = data.value?.status ?? 'AMAN';
  if (s === 'KRITIS') {
    return {
      label: 'Kritis / Boros',
      badgeClass: 'bg-red-100 text-red-800 dark:bg-red-900/50 dark:text-red-200',
      barClass: 'bg-red-600 dark:bg-red-500',
      bannerClass: 'bg-red-50 border-red-200 text-red-900 dark:bg-red-950/50 dark:border-red-800 dark:text-red-200',
      bannerText: 'Peringatan mendekati boros: pengeluaran bulan ini telah melewati ambang kritis dari plafon anggaran.',
    };
  }
  if (s === 'WASPADA') {
    return {
      label: 'Waspada',
      badgeClass: 'bg-amber-100 text-amber-900 dark:bg-amber-900/50 dark:text-amber-200',
      barClass: 'bg-amber-500 dark:bg-amber-400',
      bannerClass: 'bg-amber-50 border-amber-200 text-amber-900 dark:bg-amber-950/50 dark:border-amber-800 dark:text-amber-200',
      bannerText: 'Pengingat anggaran: pemakaian sudah memasuki zona waspada. Prioritaskan kebutuhan utama.',
    };
  }
  return {
    label: 'Aman',
    badgeClass: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/50 dark:text-emerald-200',
    barClass: 'bg-emerald-600 dark:bg-emerald-500',
    bannerClass: '',
    bannerText: '',
  };
});

const barWidthPct = computed(() => Math.min(100, Math.max(0, Number(data.value?.pemakaianPct ?? 0))));

async function load() {
  loading.value = !data.value;
  error.value = '';
  try {
    const params: Record<string, unknown> = { lingkup: props.lingkup };
    if (props.bulan) params.bulan = props.bulan;
    data.value = await api.anggaran<BudgetSummary>('', 'GET', undefined, params);
    emit('updated', activeRules.value);
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal memuat ringkasan anggaran.');
  } finally {
    loading.value = false;
  }
}

function openRulesModal() {
  error.value = '';
  draftRules.value = activeRules.value.map(r => ({ ...r }));
  showRulesModal.value = true;
}

function addPocket() {
  draftRules.value.push({ namaKantong: '', peran: 'LAINNYA', mode: 'PERSEN', nilai: 10, aktif: true });
}

function removePocket(idx: number) {
  if (draftRules.value.length <= 1) return;
  draftRules.value.splice(idx, 1);
}

async function submitRules() {
  if (busy.value) return;
  const totalPct = draftRules.value
    .filter(r => r.aktif && r.mode === 'PERSEN')
    .reduce((s, r) => s + Number(r.nilai || 0), 0);
  if (totalPct > 100) {
    error.value = 'Total persentase kantong aktif tidak boleh melebihi 100%.';
    return;
  }
  busy.value = true;
  error.value = '';
  try {
    await api.anggaran('/aturan', 'PUT', { lingkup: props.lingkup, rules: draftRules.value });
    showRulesModal.value = false;
    await load();
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal menyimpan aturan kantong anggaran.');
  } finally {
    busy.value = false;
  }
}

function openThresholdModal() {
  error.value = '';
  draftWaspada.value = data.value?.waspadaPct ?? 70;
  draftKritis.value = data.value?.kritisPct ?? 90;
  draftPlafonManual.value = data.value?.plafonManualIdr ?? null;
  showThresholdModal.value = true;
}

async function submitThreshold() {
  if (busy.value) return;
  if (draftWaspada.value < 1 || draftKritis.value > 100 || draftWaspada.value >= draftKritis.value) {
    error.value = 'Ambang harus memenuhi 1% <= Waspada < Kritis <= 100%.';
    return;
  }
  busy.value = true;
  error.value = '';
  try {
    await api.anggaran('/ambang', 'PUT', {
      lingkup: props.lingkup,
      waspadaPct: draftWaspada.value,
      kritisPct: draftKritis.value,
      plafonManualIdr: draftPlafonManual.value && draftPlafonManual.value > 0 ? draftPlafonManual.value : null,
    });
    showThresholdModal.value = false;
    await load();
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal menyimpan ambang peringatan anggaran.');
  } finally {
    busy.value = false;
  }
}

onMounted(() => { void load(); });
watch(() => [props.lingkup, props.bulan], () => { void load(); });
defineExpose({ load, rules: activeRules });
</script>

<template>
  <section class="panel p-4 sm:p-6 space-y-3.5" aria-label="Pemantauan anggaran dan peringatan dini">
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div class="flex flex-wrap items-center gap-2.5">
        <h2 class="text-lg font-semibold tracking-tight">Kesehatan anggaran</h2>
        <span v-if="data" data-testid="budget-status-badge"
          class="text-xs font-semibold px-2.5 py-1 rounded-full" :class="statusMeta.badgeClass">
          {{ statusMeta.label }} · {{ Number(data.pemakaianPct).toFixed(0) }}%
        </span>
      </div>
      <div class="flex flex-wrap gap-2">
        <Button variant="secondary" size="sm" @click="openRulesModal">Kantong Auto-Split</Button>
        <Button variant="secondary" size="sm" @click="openThresholdModal">Atur ambang</Button>
      </div>
    </div>

    <div v-if="loading" class="text-sm text-gray-500 dark:text-gray-300">Memuat status anggaran...</div>
    <template v-else-if="data">
      <div class="flex flex-wrap justify-between gap-2 text-xs sm:text-sm text-gray-600 dark:text-gray-300 tabular-nums">
        <span>
          Terpakai <strong class="text-gray-900 dark:text-white">{{ money(data.totalPengeluaranBulanIni) }}</strong>
          <template v-if="data.totalPlafonIdr > 0">
            dari plafon <strong class="text-gray-900 dark:text-white">{{ money(data.totalPlafonIdr) }}</strong>
          </template>
          <template v-else>(plafon belum terbentuk bulan ini)</template>
        </span>
        <span>Waspada {{ data.waspadaPct }}% · Kritis {{ data.kritisPct }}%</span>
      </div>

      <div class="w-full h-3 rounded-full bg-gray-100 dark:bg-gray-700 overflow-hidden" role="progressbar"
        :aria-valuenow="Math.round(data.pemakaianPct)" aria-valuemin="0" aria-valuemax="100"
        aria-label="Persentase pemakaian plafon anggaran">
        <div class="h-full rounded-full transition-all duration-300" :class="statusMeta.barClass"
          :style="{ width: barWidthPct + '%' }"></div>
      </div>

      <div v-if="statusMeta.bannerText && data.totalPlafonIdr > 0" role="alert"
        class="flex items-start gap-2.5 rounded-xl border p-3 text-xs sm:text-sm" :class="statusMeta.bannerClass">
        <ExclamationTriangleIcon class="w-5 h-5 shrink-0 mt-0.5" aria-hidden="true" />
        <span>{{ statusMeta.bannerText }}</span>
      </div>

      <div class="flex flex-wrap gap-2 pt-1">
        <span v-for="(r, idx) in activeRules.filter(x => x.aktif)" :key="idx"
          class="text-xs px-2.5 py-1 rounded-lg bg-gray-100 dark:bg-gray-700/70 text-gray-700 dark:text-gray-200 tabular-nums">
          {{ r.namaKantong }}:
          <strong>{{ r.mode === 'PERSEN' ? `${r.nilai}%` : money(r.nilai) }}</strong>
        </span>
      </div>
    </template>

    <p v-if="error && !showRulesModal && !showThresholdModal" role="alert" class="text-sm text-red-600 dark:text-red-400">
      {{ error }}
    </p>

    <Modal v-model="showRulesModal" title="Pengaturan Kantong Auto-Split" size="lg">
      <form class="space-y-4" @submit.prevent="submitRules">
        <p class="text-xs text-gray-500 dark:text-gray-300">
          Porsi <strong>Tabungan</strong> otomatis menambah progres Target Tabungan, sedangkan kantong lain membentuk plafon anggaran bulan berjalan.
        </p>
        <div class="space-y-3">
          <div v-for="(rule, i) in draftRules" :key="i"
            class="grid grid-cols-1 sm:grid-cols-[1.3fr_1fr_0.9fr_1fr_auto] gap-2 items-end p-3 rounded-xl bg-gray-50 dark:bg-gray-700/40">
            <label class="block text-xs font-medium">Nama kantong
              <input class="field mt-1 py-2 text-sm" required maxlength="100" v-model="rule.namaKantong" placeholder="Kebutuhan" />
            </label>
            <label class="block text-xs font-medium">Peran
              <select class="field mt-1 py-2 text-sm" v-model="rule.peran">
                <option value="KEBUTUHAN">Kebutuhan</option>
                <option value="KEINGINAN">Keinginan</option>
                <option value="TABUNGAN">Tabungan</option>
                <option value="LAINNYA">Lainnya</option>
              </select>
            </label>
            <label class="block text-xs font-medium">Mode
              <select class="field mt-1 py-2 text-sm" v-model="rule.mode">
                <option value="PERSEN">Persen (%)</option>
                <option value="TETAP">Tetap (Rp)</option>
              </select>
            </label>
            <label class="block text-xs font-medium">Nilai
              <input class="field mt-1 py-2 text-sm" type="number" required min="0" step="0.01" v-model.number="rule.nilai" />
            </label>
            <button type="button" @click="removePocket(i)" :disabled="draftRules.length <= 1"
              class="icon-button w-9 h-9 hover:text-red-600 dark:hover:text-red-400" aria-label="Hapus kantong">
              <TrashIcon class="w-4 h-4" />
            </button>
          </div>
        </div>
        <Button type="button" variant="secondary" size="sm" @click="addPocket">
          <PlusIcon class="w-4 h-4" />Tambah kantong
        </Button>
        <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>
        <div class="flex justify-end gap-2 pt-2 border-t border-gray-200 dark:border-gray-700">
          <Button type="button" variant="secondary" @click="showRulesModal = false">Batal</Button>
          <Button type="submit" :loading="busy">Simpan kantong</Button>
        </div>
      </form>
    </Modal>

    <Modal v-model="showThresholdModal" title="Pengaturan Ambang Peringatan" size="sm">
      <form class="space-y-4" @submit.prevent="submitThreshold">
        <div class="grid grid-cols-2 gap-3">
          <label class="block text-sm font-medium">Batas Waspada (%)
            <input class="field mt-1.5" type="number" required min="1" max="99" v-model.number="draftWaspada" aria-label="Batas Waspada (%)" />
          </label>
          <label class="block text-sm font-medium">Batas Kritis (%)
            <input class="field mt-1.5" type="number" required min="2" max="100" v-model.number="draftKritis" aria-label="Batas Kritis (%)" />
          </label>
        </div>
        <label class="block text-sm font-medium">Plafon manual per bulan (Rp, opsional)
          <input class="field mt-1.5" type="number" min="0" v-model.number="draftPlafonManual"
            placeholder="Kosongkan untuk otomatis dari pemasukan" />
        </label>
        <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>
        <div class="flex justify-end gap-2">
          <Button type="button" variant="secondary" @click="showThresholdModal = false">Batal</Button>
          <Button type="submit" :loading="busy">Simpan ambang</Button>
        </div>
      </form>
    </Modal>
  </section>
</template>
