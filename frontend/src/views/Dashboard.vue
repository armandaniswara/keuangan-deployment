<script setup lang="ts">
import PeriodSummary from '@/components/charts/PeriodSummary.vue';
import { onMounted, ref, computed, watch } from 'vue';
import { useRouter } from 'vue-router';
import { useTransactionStore } from '@/stores/transactions';
import { useAuthStore } from '@/stores/auth';
import { api } from '@/services/api';
import { FinanceCharts } from '@/components/charts';
import { TransactionTable } from '@/components/transactions';
import { TransactionForm } from '@/components/transactions';

import Button from '@/components/ui/Button.vue';
import { formatCurrency } from '@/utils/format';
import type { Transaction, TransactionFormData } from '@/types';
import Brand from '@/components/ui/Brand.vue';
import ThemeToggle from '@/components/ui/ThemeToggle.vue';
import {
  ArrowRightOnRectangleIcon,
  PlusIcon, MagnifyingGlassIcon, ExclamationTriangleIcon,
} from '@heroicons/vue/24/outline';

import Kita from './Kita.vue';
import Modal from '@/components/ui/Modal.vue';
import { HeartIcon, SparklesIcon, EnvelopeIcon, WalletIcon as PersonalIcon, Squares2X2Icon, CalendarDaysIcon, PhotoIcon, GiftIcon, ChartPieIcon } from '@heroicons/vue/24/outline';

const together = ref(true);
const roomIndex = ref(0);
const menuOpen = ref(false);
const mobileTabs = [
  { label:'Kita', icon:HeartIcon, index:0 },
  { label:'Impian', icon:SparklesIcon, index:1 },
  { label:'Surat', icon:EnvelopeIcon, index:2 },
  { label:'Pribadi', icon:PersonalIcon, index:-1 },
  { label:'Lainnya', icon:Squares2X2Icon, index:3 },
];
const extraTabs = [
  {label:'Kencan',icon:CalendarDaysIcon}, {label:'Kenangan',icon:PhotoIcon},
  {label:'Hadiah rahasia',icon:GiftIcon}, {label:'Rekap bulanan',icon:ChartPieIcon},
];
const activeTab = computed(()=>together.value ? Math.min(3,roomIndex.value) : -1);
function navigate(index:number) {
  menuOpen.value = false;
  together.value = index !== -1;
  if (index >= 0) roomIndex.value = index;
  window.scrollTo(0,0);
}
const router = useRouter();
const store = useTransactionStore();
const auth = useAuthStore();

const showError = ref(false);
const errorMessage = ref('');

const filterType = ref<'ALL' | 'PEMASUKAN' | 'PENGELUARAN'>('ALL');
const filterCategory = ref<number | ''>('');
const categoryOptions = computed(() => store.historyCategories.filter(k =>
  filterType.value === 'ALL' || filterType.value === k.jenis
));
watch(filterType, () => { filterCategory.value = ''; });
const submitting = ref(false);
const saveError = ref('');
const searchQuery = ref('');
const now = new Date();
const currentMonth = now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0');
const selectedMonth = ref(currentMonth);
const monthLabel = computed(() => new Date((selectedMonth.value || currentMonth) + '-01T12:00:00')
  .toLocaleString('id-ID', { month: 'long', year: 'numeric' }));
const showForm = ref(false);
watch(showForm, () => { saveError.value = ''; });
const isEditing = ref(false);
const editingTransaction = ref<Transaction | null>(null);
const loading = ref(true);

const currentUser = computed(() => auth.currentUser);

const personalLedger = computed(()=>store.transactions.map(t=>({
  date:t.date,amount:t.amount,income:t.type==='PEMASUKAN',title:t.title||t.category,
})));
const filteredTransactions = computed(() => {
  let result = store.transactions;

  if (filterType.value !== 'ALL') {
    result = result.filter((t) => t.type === filterType.value);
  }

  if (filterCategory.value !== '') {
    result = result.filter(t => t.categoryId === filterCategory.value);
  }

  if (searchQuery.value) {
    const query = searchQuery.value.toLowerCase();
    result = result.filter(
      (t) =>
        t.title.toLowerCase().includes(query) ||
        t.category.toLowerCase().includes(query)
    );
  }

  return result;
});

async function fetchAllData() {
  loading.value = true;
  showError.value = false;
  errorMessage.value = '';
  try {
    await Promise.all([
      store.fetchCategories(),
      store.fetchTransactions(),
      store.fetchStats(selectedMonth.value || undefined),
    ]);
  } catch (err: any) {
    errorMessage.value = err.message || 'Gagal memuat data transaksi';
    showError.value = true;
  } finally {
    loading.value = false;
  }
}

function handleEdit(id: number) {
  const transaction = store.transactions.find((t) => t.id === id);
  if (transaction) {
    editingTransaction.value = transaction;
    isEditing.value = true;
    showForm.value = true;
  }
}

async function handleFormSubmit(data: TransactionFormData) {
  if (submitting.value) return;
  submitting.value = true;
  saveError.value = '';
  try {
    if (isEditing.value && editingTransaction.value) {
      await api.updateTransaction(editingTransaction.value.id, data);
    } else {
      await api.createTransaction(data);
    }
    showForm.value = false;
    await fetchAllData();
  } catch (err: any) {
    saveError.value = err.response?.data?.message || 'Transaksi gagal disimpan.';
  } finally {
    submitting.value = false;
  }
}

function openAddForm() {
  isEditing.value = false;
  editingTransaction.value = null;
  showForm.value = true;
}

async function handleLogout() {
  await auth.logout();
  router.push('/login');
}

onMounted(() => {
  auth.restoreSession();
  if (!auth.isLoggedIn) {
    router.push('/login');
    return;
  }
  fetchAllData();

});

watch(selectedMonth, () => {
  store.fetchStats(selectedMonth.value || undefined);
});
</script>

<template>
  <div class="min-h-screen phone-layout">
    <nav class="bg-white border-b border-gray-200 dark:bg-gray-800 dark:border-gray-700">
      <div class="shell flex items-center justify-between h-14 sm:h-[72px]">
        <router-link to="/" class="flex">
          <Brand class="text-primary-800 dark:text-white [&>svg]:rounded-xl [&>svg]:bg-primary-600 [&>svg]:text-white max-sm:text-base max-sm:gap-2" />
        </router-link>
        <div class="flex items-center gap-1 sm:gap-4">
          <ThemeToggle />
          <div class="hidden sm:flex items-center gap-2.5 pl-5 border-l border-gray-200 dark:border-gray-700">
            <span class="grid place-items-center w-9 h-9 bg-primary-100 rounded-full font-semibold text-primary-600 uppercase">
              {{ currentUser?.username?.charAt(0) }}
            </span>
            <span class="max-w-40 truncate text-sm font-medium">{{ currentUser?.username }}</span>
          </div>
          <button @click="handleLogout" class="icon-button sm:w-auto sm:px-3 gap-2 text-sm font-medium" aria-label="Keluar">
            <ArrowRightOnRectangleIcon class="w-5 h-5"/><span class="hidden sm:inline">Keluar</span>
          </button>
        </div>
      </div>
    </nav>

    <div class="shell pt-5 hidden md:flex gap-2">
      <button v-for="(label,i) in ['Ruang kita','Dompet pribadi']" :key="label"
        class="rounded-full px-4 py-2 text-sm font-semibold" :aria-pressed="together === (i===0)"
        :class="together === (i===0) ? (together ? 'bg-[#B72D70] text-white' : 'bg-primary-600 text-white') : 'text-gray-600 dark:text-gray-300'"
        @click="together = i===0">{{ label }}</button>
    </div>
    <nav aria-label="Menu utama" class="phone-nav md:hidden fixed inset-x-0 bottom-0 z-30 grid grid-cols-5 bg-white dark:bg-gray-800 border-t border-gray-200 dark:border-gray-700">
      <button v-for="tab in mobileTabs" :key="tab.label" :aria-current="activeTab===tab.index?'page':undefined"
        @click="tab.index===3 ? menuOpen=true : navigate(tab.index)"
        class="flex flex-col items-center justify-center gap-1 h-16 text-[11px] font-medium"
        :class="activeTab===tab.index ? (together?'text-pink-700 dark:text-pink-300':'text-primary-600 dark:text-primary-200') : 'text-gray-600 dark:text-gray-300'">
        <span class="px-3 py-1 rounded-full" :class="activeTab===tab.index ? (together?'bg-pink-50 dark:bg-pink-900/40':'bg-primary-100 dark:bg-gray-700') : ''">
          <component :is="tab.icon" class="w-5 h-5" :stroke-width="activeTab===tab.index?2.2:1.7"/>
        </span>{{ tab.label }}
      </button>
    </nav>
    <Modal v-model="menuOpen" title="Lainnya">
      <div class="grid grid-cols-2 gap-3">
        <button v-for="(item,i) in extraTabs" :key="item.label" @click="navigate(i+3)"
          class="rounded-2xl p-4 bg-gray-50 dark:bg-gray-700 text-sm font-medium">
          <component :is="item.icon" class="mx-auto mb-2 w-6 h-6 text-pink-700 dark:text-pink-300"/>{{ item.label }}
        </button>
      </div>
    </Modal>
    <Kita v-if="together" v-model:room-index="roomIndex" class="shell py-4" />
    <main v-else class="shell py-6 md:py-8">
      <div v-if="loading" class="flex justify-center items-center h-64">
        <span role="status" aria-label="Memuat data" class="spinner text-primary-600 w-10 h-10"></span>
      </div>
      <div v-else-if="showError" role="alert" class="panel p-5 flex items-center gap-3">
        <ExclamationTriangleIcon class="w-6 h-6" />{{ errorMessage }}
        <Button variant="secondary" size="sm" @click="fetchAllData" class="ml-auto">Coba lagi</Button>
      </div>
      <div v-else class="space-y-5">
        <header class="flex flex-wrap items-center gap-4 justify-between pb-1">
          <h1 class="text-[26px] sm:text-[30px] tracking-[-.04em] font-semibold">Ringkasan keuangan</h1>
          <div class="flex gap-2 sm:gap-3 w-full sm:w-auto">
            <input aria-label="Bulan distribusi kategori" title="Bulan distribusi kategori" type="month" v-model="selectedMonth"
              class="field shadow-panel px-2 sm:px-4 sm:w-auto flex-1 sm:flex-none" />
            <Button @click="openAddForm" aria-label="Tambah transaksi" class="whitespace-nowrap max-sm:px-3">
              <PlusIcon class="w-5 h-5" /> <span>Tambah<span class="hidden min-[420px]:inline"> transaksi</span></span>
            </Button>
          </div>
        </header>

        <p class="text-sm">Saldo sepanjang waktu <strong class="ml-2 text-lg">{{ formatCurrency(store.ringkasan?.totalSaldo || 0) }}</strong></p>
        <PeriodSummary :rows="personalLedger" />
        <FinanceCharts :monthly="store.bulanan" :categories="store.kategori" :period="monthLabel" />

        <section class="panel overflow-hidden">
          <div class="px-4 sm:px-6 py-5 flex flex-wrap items-center justify-between gap-4">
            <h2 class="text-lg font-semibold tracking-tight">Riwayat transaksi</h2>
            <div class="grid grid-cols-2 sm:flex gap-2 w-full lg:w-auto">
              <div class="relative col-span-2 min-w-0 flex-1 sm:w-64">
                <MagnifyingGlassIcon class="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-gray-500"/>
                <input type="search" aria-label="Cari transaksi" v-model="searchQuery" placeholder="Cari transaksi..."
                  class="field pl-10 py-2.5" />
              </div>
              <select aria-label="Filter jenis" v-model="filterType" class="field w-auto px-3 py-2.5">
                <option value="ALL">Semua jenis</option>
                <option value="PEMASUKAN">Pemasukan</option>
                <option value="PENGELUARAN">Pengeluaran</option>
              </select>
              <select aria-label="Filter kategori" v-model="filterCategory" class="field w-auto px-3 py-2.5 sm:max-w-[200px]">
                <option value="">Semua kategori</option>
                <option v-for="k in categoryOptions" :key="k.id" :value="k.id">
                  {{ k.nama }}{{ k.aktif ? '' : ' (lama)' }}
                </option>
              </select>
            </div>
          </div>
          <TransactionTable :transactions="filteredTransactions" @edit="handleEdit"
            @delete="store.fetchStats(selectedMonth)" />
        </section>
      </div>
    </main>

    <TransactionForm v-model="showForm" :submitting="submitting" :save-error="saveError" :is-editing="isEditing"
      :initial-data="editingTransaction" @submit="handleFormSubmit" />
  </div>
</template>

<style scoped>
.shell { @apply mx-auto max-w-7xl px-4 sm:px-6 lg:px-8; }
@media(max-width:767px){
  .phone-layout { padding-bottom:calc(4.5rem + env(safe-area-inset-bottom)); }
  .phone-nav { padding-bottom:env(safe-area-inset-bottom); box-shadow:0 -4px 18px #17274908; }
}
</style>
