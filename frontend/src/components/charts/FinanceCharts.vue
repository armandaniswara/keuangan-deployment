<script setup lang="ts">
import { computed, ref } from 'vue';
import {
  Chart as ChartJS, CategoryScale, LinearScale, BarElement, Tooltip, ArcElement, LineElement,
  PointElement, Filler, type TooltipItem,
} from 'chart.js';
import { Bar, Doughnut, Line } from 'vue-chartjs';
import { ChartBarIcon, PresentationChartLineIcon } from '@heroicons/vue/24/outline';
import { useDarkMode } from '@/composables/useDarkMode';
import { formatCurrency } from '@/utils/format';
import { useTransactionStore } from '@/stores/transactions';
import type { Bulanan, KategoriTotal, Jenis } from '@/types';

ChartJS.register(CategoryScale, LinearScale, BarElement, Tooltip, ArcElement, LineElement, PointElement, Filler);

const props = defineProps<{ monthly: Bulanan | null; categories: KategoriTotal[]; period: string }>();
const { isDark } = useDarkMode();
const showLine = ref(false);
const palette = computed(() => isDark.value
  ? ['#D7E4FA', '#8199BF', '#B3BCCD', '#60779C', '#9FABC0']
  : ['#405881', '#B3BCCD', '#7188AA', '#9FABC0', '#2A3C5B']);
const textColor = computed(() => isDark.value ? '#B3BCCD' : '#68758B');
const compact = new Intl.NumberFormat('id-ID', { notation: 'compact', maximumFractionDigits: 1 });
const series = computed(() => [
  { label: 'Pemasukan', data: props.monthly?.pemasukan ?? [], color: palette.value[0] },
  { label: 'Pengeluaran', data: props.monthly?.pengeluaran ?? [], color: palette.value[1] },
]);

const trendOptions = computed(() => ({
  responsive: true,
  maintainAspectRatio: false,
  interaction: { mode: 'index' as const, intersect: false },
  plugins: {
    legend: { display: false },
    tooltip: {
      backgroundColor: '#20304B', padding: 12,
      callbacks: {
        label: (ctx: TooltipItem<'bar' | 'line'>) => ' ' + ctx.dataset.label + ': ' + formatCurrency(Number(ctx.raw)),
      },
    },
  },
  scales: {
    x: {
      grid: { display: false }, border: { display: false },
      ticks: { color: textColor.value, font: { size: 11 }, maxRotation: 0 },
    },
    y: {
      beginAtZero: true, border: { display: false, dash: [4, 4] },
      grid: { color: isDark.value ? '#35445D' : '#EBEDF1' },
      ticks: {
        maxTicksLimit: 6, color: textColor.value, padding: 8, font: { size: 11 },
        callback: (value: number | string) => compact.format(Number(value)),
      },
    },
  },
}));

const bars = computed(() => ({
  labels: props.monthly?.labels ?? [],
  datasets: series.value.map(({ label, data, color }) => ({
    label, data, backgroundColor: color, maxBarThickness: 24, borderRadius: 6, categoryPercentage: .62,
  })),
}));
const lines = computed(() => ({
  labels: props.monthly?.labels ?? [],
  datasets: series.value.map(({ label, data, color }) => ({
    label, data, borderColor: color, backgroundColor: color + '14', fill: true,
    tension: .32, pointRadius: 3, pointHoverRadius: 5, pointBackgroundColor: color,
  })),
}));

const store = useTransactionStore();
const selectedType = ref<Jenis>('PENGELUARAN');
const categories = computed(() => {
  const totals = new Map<string, number>();
  for (const item of props.categories) {
    if (item.jenis !== selectedType.value) continue;
    totals.set(item.kategori, (totals.get(item.kategori) ?? 0) + Number(item.total));
  }
  return [...totals].sort((a, b) => b[1] - a[1]);
});
const total = computed(() => categories.value.reduce((sum, [, amount]) => sum + amount, 0));
const categoryColors = computed(() => categories.value.map(([name], index) => {
  const k = store.categories.find(k => k.nama === name && k.jenis === selectedType.value);
  return isDark.value ? palette.value[index % palette.value.length] : k?.warna ?? '#68758B';
}));
const distribution = computed(() => ({
  labels: categories.value.map(([name]) => name),
  datasets: [{
    data: categories.value.map(([, amount]) => amount),
    backgroundColor: categoryColors.value, borderWidth: 0, spacing: categories.value.length > 1 ? 4 : 0,
    borderRadius: categories.value.length > 1 ? 7 : 0, hoverOffset: 3,
  }],
}));
const distributionOptions = {
  responsive: true, maintainAspectRatio: false, cutout: '78%',
  plugins: {
    legend: { display: false },
    tooltip: {
      backgroundColor: '#20304B', padding: 10,
      callbacks: { label: (ctx: TooltipItem<'doughnut'>) => ' ' + formatCurrency(Number(ctx.raw)) },
    },
  },
};
</script>

<template>
  <div class="grid gap-5 lg:grid-cols-[1.5fr_1fr]">
    <section class="panel min-w-0 p-4 sm:p-6">
      <div class="flex justify-between items-center">
        <div>
          <h2 class="text-lg font-semibold tracking-tight">Arus kas</h2>
          <p class="text-gray-500 dark:text-gray-300 text-xs mt-1">6 bulan terakhir</p>
        </div>
        <div class="flex p-1 rounded-xl bg-gray-100 dark:bg-gray-900">
          <button class="chart-switch" aria-label="Grafik batang" :aria-pressed="!showLine" @click="showLine = false">
            <ChartBarIcon class="w-5 h-5" />
          </button>
          <button class="chart-switch" aria-label="Grafik garis" :aria-pressed="showLine" @click="showLine = true">
            <PresentationChartLineIcon class="w-5 h-5" />
          </button>
        </div>
      </div>
      <div class="flex flex-wrap gap-x-5 gap-y-1 mt-5 mb-3">
        <span v-for="item in series" :key="item.label" class="flex items-center gap-2 text-xs text-gray-600 dark:text-gray-200">
          <span class="w-2.5 h-2.5 rounded-full" :style="{ background: item.color }"></span>{{ item.label }}
        </span>
      </div>
      <div class="relative h-[210px]">
        <Line v-if="showLine" :data="lines" :options="trendOptions" aria-label="Arus kas enam bulan terakhir" />
        <Bar v-else :data="bars" :options="trendOptions" aria-label="Arus kas enam bulan terakhir" />
      </div>
    </section>

    <section class="panel min-w-0 p-4 sm:p-6 flex flex-col">
      <h2 class="text-lg font-semibold tracking-tight">Distribusi kategori</h2>
      <p class="text-gray-500 dark:text-gray-300 text-xs mt-1">{{ period }}</p>
      <div class="mt-4 flex p-1 rounded-xl bg-gray-100 dark:bg-gray-900">
        <button class="chart-switch flex-1 text-sm" :aria-pressed="selectedType === 'PEMASUKAN'"
          @click="selectedType = 'PEMASUKAN'">Pemasukan</button>
        <button class="chart-switch flex-1 text-sm" :aria-pressed="selectedType === 'PENGELUARAN'"
          @click="selectedType = 'PENGELUARAN'">Pengeluaran</button>
      </div>
      <div class="flex-1 flex flex-col sm:flex-row gap-5 items-center mt-5">
        <div class="relative w-[180px] sm:w-[44%] max-w-[210px] aspect-square flex-shrink-0">
          <Doughnut v-if="total" :data="distribution" :options="distributionOptions" aria-label="Komposisi transaksi per kategori"/>
          <div v-else class="absolute inset-0 border-[18px] rounded-full border-gray-200 dark:border-gray-700"></div>
          <div class="absolute inset-0 flex flex-col items-center justify-center pointer-events-none">
            <span class="font-semibold text-center text-sm max-w-[70%] [overflow-wrap:anywhere] leading-tight">{{ formatCurrency(total) }}</span>
            <span class="text-xs text-gray-500 dark:text-gray-300">{{ categories.length }} kategori</span>
          </div>
        </div>
        <ul v-if="total" class="space-y-4 min-w-0 w-full max-h-[225px] overflow-y-auto pr-1">
          <li v-for="([name, amount], i) in categories" :key="name" class="text-sm">
            <div class="flex items-center gap-2">
              <span class="w-2.5 h-2.5 rounded-full flex-none" :style="{ background: categoryColors[i] }"></span>
              <span class="truncate" :title="name">{{ name }}</span>
              <strong class="ml-auto font-semibold">{{ Math.round(100 * amount / total) }}%</strong>
            </div>
            <p class="ml-[18px] text-xs text-gray-500 dark:text-gray-300 mt-1">{{ formatCurrency(amount) }}</p>
          </li>
        </ul>
        <p v-else class="text-sm text-gray-500 dark:text-gray-300">Belum ada {{ selectedType.toLowerCase() }} bulan ini.</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.chart-switch { @apply px-2.5 py-1.5 text-gray-500 dark:text-gray-300 rounded-lg; }
.chart-switch[aria-pressed="true"] { @apply text-primary-600 bg-white shadow-sm dark:bg-gray-700 dark:text-white; }
</style>
