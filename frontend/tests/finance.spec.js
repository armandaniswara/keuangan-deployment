import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';
vi.mock('vue-chartjs', async () => {
  const { defineComponent: dc, h: el } = await import('vue');
  const stub = (name) =>
    dc({
      name,
      props: ['data', 'options'],
      setup(props) {
        return () => {
          const tooltipLabel = props.options?.plugins?.tooltip?.callbacks?.label;
          const tooltipTitle = props.options?.plugins?.tooltip?.callbacks?.title;
          const tickCb = props.options?.scales?.y?.ticks?.callback;
          if (tooltipLabel) tooltipLabel({ dataset: { label: 'Pemasukan' }, raw: 150000 });
          if (tooltipTitle) tooltipTitle([{ dataIndex: 0 }]);
          if (tickCb) tickCb(100000);
          return el('div', { 'data-chart': name });
        };
      },
    });
  return {
    Bar: stub('Bar'),
    Line: stub('Line'),
    Doughnut: stub('Doughnut'),
  };
});

import { formatCurrency, formatDate } from '@/utils/format';
import { compressReceiptImage } from '@/utils/imageCompressor';
import { useDarkMode } from '@/composables/useDarkMode';
import { accessKey, clearSession, readSession, saveSession } from '@/services/session';
import { api, apiErrorMessage } from '@/services/api';
import { useAuthStore } from '@/stores/auth';
import { useTransactionStore } from '@/stores/transactions';
import { Alert, Badge, Button, Card, Input, Modal, Select, StatCard } from '@/components/ui';
import Brand from '@/components/ui/Brand.vue';
import CardArtwork from '@/components/ui/CardArtwork.vue';
import ThemeToggle from '@/components/ui/ThemeToggle.vue';
import SavingsPanel from '@/components/ui/SavingsPanel.vue';
import FeatureNotesModal from '@/components/ui/FeatureNotesModal.vue';
import { categoryIcon } from '@/components/transactions/categoryIcons';
import PeriodSummary from '@/components/charts/PeriodSummary.vue';
import FinanceCharts from '@/components/charts/FinanceCharts.vue';
import BudgetAlertBar from '@/components/charts/BudgetAlertBar.vue';
import TransactionTable from '@/components/transactions/TransactionTable.vue';
import TransactionForm from '@/components/transactions/TransactionForm.vue';
import Login from '@/views/Login.vue';
import Kita from '@/views/Kita.vue';
import Dashboard from '@/views/Dashboard.vue';
import App from '@/App.vue';
import appRouter from '@/router';

const sampleCategories = [
  { id: 1, nama: 'Gaji', jenis: 'PEMASUKAN', aktif: true, icon: 'banknotes', warna: '#405881' },
  { id: 2, nama: 'Makan', jenis: 'PENGELUARAN', aktif: true, icon: 'shopping-bag', warna: '#B72D70' },
];

const todayIso = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Jakarta' }).format(new Date());

beforeEach(() => {
  localStorage.clear();
  setActivePinia(createPinia());
  window.scrollTo = vi.fn();
  window.alert = vi.fn();
  window.confirm = vi.fn(() => true);
  Object.defineProperty(window, 'location', {
    configurable: true,
    value: { ...window.location, replace: vi.fn() },
  });
});

describe('utilities, dark mode, and session helpers', () => {
  it('formats currency, dates, dark mode, and category icons', async () => {
    expect(formatCurrency(250000)).toContain('250.000');
    expect(formatDate('2026-12-15')).toMatch(/2026/);
    expect(formatDate('2026-12-15', { year: 'numeric' })).toBe('2026');

    const dm = useDarkMode();
    dm.setDark(true);
    await flushPromises();
    expect(dm.isDark.value).toBe(true);
    expect(localStorage.getItem('theme')).toBe('dark');
    dm.toggle();
    await flushPromises();
    expect(dm.isDark.value).toBe(false);

    expect(categoryIcon('banknotes')).toBeTruthy();
    expect(categoryIcon('unknown-icon')).toBeTruthy();

    saveSession({ id: 7, username: 'admin', token: 'tok-123' });
    expect(localStorage.getItem(accessKey)).toBe('tok-123');
    expect(readSession()).toEqual({ id: 7, username: 'admin' });
    clearSession();
    expect(readSession()).toBeNull();
  });
});

describe('ApiService and Pinia stores', () => {
  it('transforms requests, paginates transactions, and handles 401/errors', async () => {
    saveSession({ id: 1, username: 'admin', token: 'secret-jwt' });
    const client = api.client;
    const origAdapter = client.defaults.adapter;

    client.defaults.adapter = async (config) => {
      const ok = (data) => ({ data, status: 200, statusText: 'OK', headers: {}, config });
      if (config.url === '/auth/google/config') return ok({ clientId: 'gid-1' });
      if (config.url === '/auth/google') {
        expect(config.headers.Authorization).toBeUndefined();
        return ok({ id: 2, username: 'partner', token: 'jwt-2' });
      }
      expect(config.headers.Authorization).toBe('Bearer secret-jwt');
      if (config.url === '/auth/logout') return ok({});
      if (config.url === '/kita/check') return ok({ ok: true });
      if (config.url === '/kategori') return ok(sampleCategories);
      if (config.url === '/transaksi' && config.params?.page === 0) {
        return ok({
          totalPages: 2,
          content: [{ id: 10, tanggal: todayIso, jenis: 'PEMASUKAN', kategoriId: 1, kategori: 'Gaji', deskripsi: 'Gaji Des', jumlah: 5000000 }],
        });
      }
      if (config.url === '/transaksi' && config.params?.page === 1) {
        return ok({
          totalPages: 2,
          content: [{ id: 11, tanggal: todayIso, jenis: 'PENGELUARAN', kategoriId: 99, kategori: 'Arsip', deskripsi: null, jumlah: 100000 }],
        });
      }
      if (config.url === '/transaksi/10' && config.method === 'get') {
        return ok({ id: 10, tanggal: todayIso, jenis: 'PEMASUKAN', kategoriId: 1, kategori: 'Gaji', deskripsi: 'Gaji Des', jumlah: 5000000 });
      }
      if (config.url === '/transaksi' && config.method === 'post') {
        return ok({ id: 12, tanggal: todayIso, jenis: 'PENGELUARAN', kategoriId: 2, kategori: 'Makan', deskripsi: 'Siang', jumlah: 50000 });
      }
      if (config.url === '/transaksi/12' && config.method === 'put') {
        return ok({ id: 12, tanggal: todayIso, jenis: 'PENGELUARAN', kategoriId: 2, kategori: 'Makan', deskripsi: 'Malam', jumlah: 75000 });
      }
      if (config.url === '/transaksi/12' && config.method === 'delete') return ok({});
      if (config.url === '/transaksi/statistik/total') {
        return ok({ totalPemasukan: 5000000, totalPengeluaran: 100000, saldo: 4900000 });
      }
      if (config.url === '/transaksi/statistik/total/semua') {
        return ok({ totalPemasukan: 9000000, totalPengeluaran: 1000000, saldo: 8000000 });
      }
      if (config.url === '/transaksi/statistik/kategori/pemasukan') return ok([{ kategori: 'Gaji', total: 5000000 }]);
      if (config.url === '/transaksi/statistik/kategori/pengeluaran') return ok([{ kategori: 'Makan', total: 100000 }]);
      if (config.url === '/transaksi/statistik/bulanan') {
        return ok({ labels: ['Nov', 'Des'], pemasukan: [4000000, 5000000], pengeluaran: [1000000, 100000] });
      }
      if (config.url === '/unauthorized') {
        const err = new Error('Unauthorized');
        err.isAxiosError = true;
        err.config = config;
        err.response = { status: 401, data: { message: 'Sesi habis' }, headers: {}, config };
        throw err;
      }
      return ok({});
    };

    try {
      expect(await api.googleClient()).toBe('gid-1');
      expect(await api.kita('/check')).toEqual({ ok: true });

      const store = useTransactionStore();
      await store.fetchCategories();
      await store.fetchTransactions();
      expect(store.totalTransactions).toBe(2);
      expect(store.totalIncome).toBe(5000000);
      expect(store.totalExpense).toBe(100000);
      expect(store.balance).toBe(4900000);
      expect(store.transactionsByType('PEMASUKAN')).toHaveLength(1);
      expect(store.historyCategories.some((c) => c.id === 99 && !c.aktif)).toBe(true);

      expect((await store.fetchTransaction(10)).title).toBe('Gaji Des');
      const created = await store.createTransaction({
        title: 'Siang', amount: 50000, type: 'PENGELUARAN', category: 'Makan', categoryId: 2, description: '', date: todayIso,
      });
      expect(created.id).toBe(12);
      const updated = await store.updateTransaction(12, {
        title: 'Malam', amount: 75000, type: 'PENGELUARAN', category: 'Makan', categoryId: 2, description: '', date: todayIso,
      });
      expect(updated.title).toBe('Malam');
      await store.deleteTransaction(12);

      await store.fetchStats('2026-12');
      expect(store.ringkasan?.totalSaldo).toBe(8000000);
      expect(store.kategori).toHaveLength(2);
      expect(store.bulanan?.labels).toEqual(['Nov', 'Des']);
      store.clearError();

      await expect(client.get('/unauthorized')).rejects.toThrow();
      expect(window.location.replace).toHaveBeenCalledWith('/login');

      const auth = useAuthStore();
      await auth.login('cred-xyz');
      expect(auth.isLoggedIn).toBe(true);
      await auth.logout();
      expect(auth.isLoggedIn).toBe(false);

      expect(apiErrorMessage({ isAxiosError: true, response: { data: { message: 'Validasi gagal' } } }, 'Fallback')).toBe('Validasi gagal');
      expect(apiErrorMessage(new Error('boom'), 'Fallback')).toBe('Fallback');
    } finally {
      client.defaults.adapter = origAdapter;
    }
  });
});

describe('UI primitives and charts', () => {
  it('renders and interacts with reusable UI components', async () => {
    const input = mount(Input, {
      props: { modelValue: 1000, rupiah: true, label: 'Nominal', required: true, error: 'Wajib' },
    });
    const el = input.find('input');
    el.element.value = '25000';
    await el.trigger('input');
    expect(input.emitted('update:modelValue')?.[0]).toEqual([25000]);
    el.element.value = '-5';
    await el.trigger('input');

    const pw = mount(Input, { props: { modelValue: 'abc', type: 'password', label: 'Sandi' } });
    await pw.find('button').trigger('click');
    await pw.find('input').trigger('input');

    const sel = mount(Select, {
      props: { modelValue: '', label: 'Pilihan', required: true, error: 'Pilih satu', options: [{ value: 'a', label: 'A' }] },
    });
    sel.find('select').element.value = 'a';
    await sel.find('select').trigger('change');
    expect(sel.emitted('update:modelValue')?.[0]).toEqual(['a']);

    const modal = mount(Modal, { props: { modelValue: true, title: 'Judul', size: 'lg' }, slots: { default: 'Isi' } });
    await modal.find('.modal-overlay').trigger('click');
    expect(modal.emitted('close')).toBeTruthy();
    await modal.find('[aria-label="Tutup modal"]').trigger('click');
    await modal.find('.fixed.inset-0.z-50').trigger('keydown', { key: 'Escape' });

    const alert = mount(Alert, { props: { type: 'warning', title: 'Perhatian', dismissible: true }, slots: { default: 'Pesan' } });
    await alert.find('button').trigger('click');
    expect(alert.emitted('dismiss')).toBeTruthy();

    mount(Badge, { props: { variant: 'success', size: 'sm', dot: true }, slots: { default: 'Aktif' } });
    mount(Button, { props: { variant: 'danger', size: 'lg', loading: true }, slots: { default: 'Simpan' } });
    mount(Card, { props: { title: 'Kartu', subtitle: 'Sub', icon: 'pi', padded: false }, slots: { default: 'Konten' } });
    mount(StatCard, { props: { title: 'Saldo', value: 'Rp\u00a010.000', icon: Brand, subtitle: 'Bulan ini', featured: true } });
    mount(CardArtwork);
    const toggle = mount(ThemeToggle);
    await toggle.find('button').trigger('click');
  });

  it('switches PeriodSummary and FinanceCharts views', async () => {
    const store = useTransactionStore();
    store.categories = sampleCategories;

    const summary = mount(PeriodSummary, {
      props: {
        shared: true,
        rows: [
          { date: todayIso, amount: 200000, income: true, title: 'Masuk' },
          { date: todayIso, amount: 50000, income: false, title: 'Keluar' },
        ],
      },
    });
    const periodSelect = summary.find('[aria-label="Periode diagram"]');
    for (const mode of ['day', 'week', 'year', 'month']) {
      await periodSelect.setValue(mode);
      await summary.find('[aria-label="Periode sebelumnya"]').trigger('click');
      await summary.find('[aria-label="Periode berikutnya"]').trigger('click');
    }
    await summary.find('[aria-label="Jenis arus kas"]').setValue(false);

    const charts = mount(FinanceCharts, {
      props: {
        period: 'Desember 2026',
        monthly: { labels: ['Nov', 'Des'], pemasukan: [100000, 200000], pengeluaran: [50000, 75000] },
        categories: [
          { kategori: 'Gaji', total: 200000, jenis: 'PEMASUKAN' },
          { kategori: 'Makan', total: 75000, jenis: 'PENGELUARAN' },
        ],
      },
    });
    await charts.find('[aria-label="Grafik garis"]').trigger('click');
    await charts.find('[aria-label="Grafik batang"]').trigger('click');
    const switches = charts.findAll('.chart-switch');
    await switches[2].trigger('click');
  });
});

describe('TransactionTable, TransactionForm, Views, and Router', () => {
  it('validates, submits, edits, and deletes transactions', async () => {
    const store = useTransactionStore();
    store.categories = sampleCategories;
    store.transactions = [
      { id: 1, title: 'Sarapan', amount: 25000, type: 'PENGELUARAN', categoryId: 2, category: 'Makan', description: '', date: todayIso },
    ];
    vi.spyOn(api, 'deleteTransaction').mockResolvedValue();

    const table = mount(TransactionTable, { props: { transactions: store.transactions } });
    await table.find('[aria-label="Edit transaksi"]').trigger('click');
    expect(table.emitted('edit')?.[0]).toEqual([1]);
    await table.find('[aria-label="Hapus transaksi"]').trigger('click');
    const buttons = table.findAll('button');
    await buttons[buttons.length - 1].trigger('click');
    await flushPromises();
    expect(table.emitted('delete')?.[0]).toEqual([1]);

    const form = mount(TransactionForm, {
      props: { modelValue: false, submitting: false, saveError: '' },
    });
    await form.setProps({ modelValue: true });
    await form.find('form').trigger('submit.prevent');
    expect(form.text()).toContain('Judul transaksi wajib diisi');

    const typeButtons = form.findAll('fieldset button');
    await typeButtons[0].trigger('click'); // PEMASUKAN
    await flushPromises();
    const catButtons = form.findAll('fieldset')[1].findAll('button');
    await catButtons[0].trigger('click');

    const inputs = form.findAll('input');
    inputs[0].element.value = 'Bonus Akhir Tahun';
    await inputs[0].trigger('input');
    inputs[1].element.value = '1500000';
    await inputs[1].trigger('input');
    const splitCheckbox = form.find('input[type="checkbox"]');
    await splitCheckbox.setValue(true);
    expect(form.text()).toContain('750.000');
    expect(form.text()).toContain('450.000');
    expect(form.text()).toContain('300.000');
    await form.find('form').trigger('submit.prevent');
    expect(form.emitted('submit')?.[0]?.[0]).toMatchObject({
      title: 'Bonus Akhir Tahun',
      amount: 1500000,
      type: 'PEMASUKAN',
      categoryId: 1,
      autoSplit: true,
    });
  });

  it('mounts Login, Kita, Dashboard, and App with router navigation', { timeout: 30000 }, async () => {
    vi.spyOn(api, 'googleClient').mockResolvedValue('');
    vi.spyOn(api, 'getCategories').mockResolvedValue(sampleCategories);
    vi.spyOn(api, 'getTransactions').mockResolvedValue([
      { id: 1, title: 'Gaji', amount: 5000000, type: 'PEMASUKAN', categoryId: 1, category: 'Gaji', description: '', date: todayIso },
    ]);
    vi.spyOn(api, 'getRingkasan').mockResolvedValue({
      pemasukan: 5000000, pengeluaran: 0, saldoBulananIni: 5000000, totalSaldo: 5000000,
    });
    vi.spyOn(api, 'getKategori').mockResolvedValue([{ kategori: 'Gaji', total: 5000000, jenis: 'PEMASUKAN' }]);
    vi.spyOn(api, 'getBulanan').mockResolvedValue({ labels: ['Des'], pemasukan: [5000000], pengeluaran: [0] });
    vi.spyOn(api, 'createTransaction').mockResolvedValue({
      id: 2, title: 'Kopi', amount: 25000, type: 'PENGELUARAN', categoryId: 2, category: 'Makan', description: '', date: todayIso,
    });
    vi.spyOn(api, 'tabungan').mockResolvedValue({
      kurs: { nilai: 16500, sumber: 'FRANKFURTER', updatedAt: todayIso + 'T10:00:00' },
      totalSaldo: 5000000,
      savedLocked: 1000000,
      availableSaldo: 4000000,
      items: [
        {
          id: 1, lingkup: 'PRIBADI', nama: 'Dana Darurat', targetDasarIdr: 10000000,
          targetDisesuaikanIdr: 11000000, terkumpulIdr: 1000000, kunciSaldo: true,
          pakaiKursUsd: true, kursAcuanUsd: 15000, deltaPersen: 10, aktif: true,
        },
      ],
    });
    vi.spyOn(api, 'anggaran').mockResolvedValue({
      lingkup: 'PRIBADI',
      bulan: todayIso.slice(0, 7),
      waspadaPct: 70,
      kritisPct: 90,
      plafonManualIdr: null,
      totalPemasukanBulanIni: 5000000,
      totalPengeluaranBulanIni: 2760000,
      totalPlafonIdr: 4000000,
      pemakaianPct: 69,
      status: 'AMAN',
      warna: 'GREEN',
      rules: [
        { id: 1, lingkup: 'PRIBADI', namaKantong: 'Kebutuhan', peran: 'KEBUTUHAN', mode: 'PERSEN', nilai: 50, aktif: true },
        { id: 2, lingkup: 'PRIBADI', namaKantong: 'Keinginan', peran: 'KEINGINAN', mode: 'PERSEN', nilai: 30, aktif: true },
        { id: 3, lingkup: 'PRIBADI', namaKantong: 'Tabungan', peran: 'TABUNGAN', mode: 'PERSEN', nilai: 20, aktif: true },
      ],
    });
    vi.spyOn(api, 'notes').mockResolvedValue([
      {
        id: 1, userId: 1, penulis: 'admin', judul: 'Export PDF', isi: 'Cetak laporan bulanan',
        kategori: 'IDE_FITUR', prioritas: 'SEDANG', status: 'BARU',
        createdAt: todayIso + 'T09:00:00', updatedAt: todayIso + 'T09:00:00',
      },
    ]);
    vi.spyOn(api, 'kita').mockResolvedValue({
      canInvite: true,
      me: 1,
      start: '2024-12-15',
      people: [
        { id: 1, nama: 'Arman', foto: '' },
        { id: 2, nama: 'Pasangan', foto: 'data:image/jpeg;base64,AA==' },
      ],
      items: [
        { id: 1, anggota: 1, jenis: 'MASUK', judul: 'Tabungan', jumlah: 500000, induk: null, tanggal: todayIso, foto: '', disukai: false, kategoriId: 1, kategori: 'Gaji', sumberTransaksiId: 10 },
        { id: 2, anggota: 1, jenis: 'IMPIAN', judul: 'Liburan', jumlah: 1000000, induk: null, tanggal: todayIso, foto: '', disukai: false },
        { id: 3, anggota: 2, jenis: 'PESAN', judul: 'Semangat!', jumlah: 0, induk: null, tanggal: todayIso, foto: '', disukai: false },
      ],
    });

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/login', component: Login },
        { path: '/', component: Dashboard },
      ],
    });
    await router.push('/login');
    await router.isReady();

    const loginView = mount(Login, { global: { plugins: [router] } });
    await flushPromises();
    expect(loginView.text()).toContain('Login Google belum aktif');
    loginView.unmount();

    // Test Login with Google Identity Services callback (success and failure)
    let googleCb = null;
    window.google = {
      accounts: {
        id: {
          initialize: (opts) => { googleCb = opts.callback; },
          renderButton: vi.fn(),
        },
      },
    };
    vi.spyOn(api, 'googleClient').mockResolvedValueOnce('client-123');
    vi.spyOn(api, 'login').mockRejectedValueOnce(new Error('denied')).mockResolvedValueOnce({ id: 1, username: 'admin' });
    const loginActive = mount(Login, { global: { plugins: [router] } });
    await flushPromises();
    expect(googleCb).toBeTypeOf('function');
    await googleCb({ credential: 'bad' });
    expect(loginActive.text()).toContain('Tidak bisa masuk');
    await googleCb({ credential: 'good' });
    loginActive.unmount();
    delete window.google;

    // Exercise real appRouter auth guards
    clearSession();
    useAuthStore().currentUser = null;
    await appRouter.push('/');
    expect(appRouter.currentRoute.value.path).toBe('/login');
    saveSession({ id: 1, username: 'admin', token: 'tok' });
    useAuthStore().currentUser = { id: 1, username: 'admin' };
    await appRouter.push('/login?from=guard');
    expect(appRouter.currentRoute.value.path).toBe('/');
    await appRouter.push('/');

    const kitaView = mount(Kita);
    await flushPromises();
    expect(kitaView.text()).toContain('Arman & Pasangan');
    const profilBtn = kitaView.findAll('button').find((b) => b.text().includes('Profil kita'));
    await profilBtn.trigger('click');
    const inviteBtn = kitaView.findAll('button').find((b) => b.text().includes('Undang pasangan'));
    await inviteBtn.trigger('click');
    await kitaView.find('form').trigger('submit.prevent');
    await flushPromises();

    // Heart reaction & deposit on goal
    await kitaView.setProps({ roomIndex: 1 });
    const depositBtn = kitaView.findAll('button').find((b) => b.text().includes('Catat setoran'));
    await depositBtn.trigger('click');
    await kitaView.find('form').trigger('submit.prevent');
    await flushPromises();

    await kitaView.setProps({ roomIndex: 2 });
    const likeBtn = kitaView.findAll('button').find((b) => b.text().includes('Suka'));
    await likeBtn.trigger('click');
    await flushPromises();

    await kitaView.setProps({ roomIndex: 3 });
    const kencanBtn = kitaView.findAll('.room-actions button')[0];
    await kencanBtn.trigger('click');
    const ideaBtn = kitaView.findAll('button').find((b) => b.text().includes('Acak ide kencan'));
    await ideaBtn.trigger('click');
    await kitaView.find('form').trigger('submit.prevent');
    await flushPromises();

    for (let idx = 4; idx <= 6; idx++) {
      await kitaView.setProps({ roomIndex: idx });
    }
    await kitaView.setProps({ roomIndex: 0 });
    // Test Dompet kita table filters & search
    expect(kitaView.find('.kita-table').exists()).toBe(true);
    await kitaView.find('[aria-label="Cari catatan dompet kita"]').setValue('tidak-ada');
    expect(kitaView.text()).toContain('Tidak ada catatan yang cocok dengan filter.');
    const resetBtn = kitaView.findAll('button').find((b) => b.text() === 'Reset filter');
    await resetBtn.trigger('click');
    await kitaView.find('[aria-label="Filter jenis dompet kita"]').setValue('MASUK');
    await kitaView.find('[aria-label="Filter kategori dompet kita"]').setValue('Gaji');

    const addMasukBtn = kitaView.findAll('.room-actions button')[0];
    await addMasukBtn.trigger('click');
    await kitaView.find('form').trigger('submit.prevent');
    await flushPromises();
    expect(api.kita).toHaveBeenCalledWith('/entries', 'POST', expect.objectContaining({ ambilDariPribadi: true }));

    // Edit and delete an entry in Dompet kita
    await kitaView.find('[aria-label="Edit catatan"]').trigger('click');
    await kitaView.find('form').trigger('submit.prevent');
    await flushPromises();
    expect(api.kita).toHaveBeenCalledWith('/entries/1', 'PUT', expect.objectContaining({ judul: 'Tabungan' }));

    await kitaView.find('[aria-label="Hapus catatan"]').trigger('click');
    const confirmDeleteBtn = kitaView.findAll('[role="dialog"] button').find((b) => b.text() === 'Hapus');
    await confirmDeleteBtn.trigger('click');
    await flushPromises();
    expect(api.kita).toHaveBeenCalledWith('/entries/1', 'DELETE');
    kitaView.unmount();

    saveSession({ id: 1, username: 'admin', token: 'jwt-ok' });
    const auth = useAuthStore();
    auth.currentUser = { id: 1, username: 'admin' };
    await router.push('/');

    vi.spyOn(api, 'updateTransaction').mockResolvedValue({
      id: 1, title: 'Gaji Baru', amount: 6000000, type: 'PEMASUKAN', categoryId: 1, category: 'Gaji', description: '', date: todayIso,
    });

    const dash = mount(Dashboard, { global: { plugins: [router] } });
    await flushPromises();
    // Test navbar Profile button & modal
    await dash.find('[aria-label="Buka profil"]').trigger('click');
    await flushPromises();
    expect(dash.text()).toContain('Profil pengguna');
    const closeProfileBtn = dash.findAll('[role="dialog"] button').find((b) => b.text() === 'Tutup');
    await closeProfileBtn.trigger('click');

    // Test mobile bottom tabs & "Lainnya" modal
    const navButtons = dash.findAll('nav[aria-label="Menu utama"] button');
    await navButtons[4].trigger('click'); // Lainnya
    const extraBtn = dash.findAll('[role="dialog"] button').find((b) => b.text().includes('Kencan'));
    await extraBtn.trigger('click');
    await navButtons[3].trigger('click'); // Pribadi
    await flushPromises();
    expect(dash.text()).toContain('Ringkasan keuangan');

    await dash.find('[aria-label="Bulan distribusi kategori"]').setValue('2026-11');
    await flushPromises();
    const allMonthsBtn = dash.findAll('button').find((b) => b.text() === 'Semua bulan');
    await allMonthsBtn.trigger('click');
    await flushPromises();
    await dash.find('[aria-label="Cari transaksi"]').setValue('Gaji');
    await dash.find('[aria-label="Filter jenis"]').setValue('PEMASUKAN');
    await dash.find('[aria-label="Filter kategori"]').setValue(1);

    // Edit and create transaction flows in Dashboard
    const tableComp = dash.findComponent(TransactionTable);
    tableComp.vm.$emit('edit', 1);
    await flushPromises();
    const formComp = dash.findComponent(TransactionForm);
    formComp.vm.$emit('submit', {
      title: 'Gaji Baru', amount: 6000000, type: 'PEMASUKAN', category: 'Gaji', categoryId: 1, description: '', date: todayIso,
    });
    await flushPromises();

    await dash.find('[aria-label="Tambah transaksi"]').trigger('click');
    formComp.vm.$emit('submit', {
      title: 'Kopi', amount: 25000, type: 'PENGELUARAN', category: 'Makan', categoryId: 2, description: '', date: todayIso,
    });
    await flushPromises();

    vi.spyOn(api, 'logout').mockResolvedValue();
    await dash.find('[aria-label="Keluar"]').trigger('click');
    await flushPromises();
    dash.unmount();

    const app = mount(App, { global: { plugins: [router] } });
    await flushPromises();
    expect(app.find('#app').exists()).toBe(true);
    app.unmount();

    // Test SavingsPanel interactions (create, sisihkan, tarik, reset kurs, manual rate, delete)
    const savings = mount(SavingsPanel, { props: { lingkup: 'PRIBADI' } });
    await flushPromises();
    expect(savings.text()).toContain('Saldo Bebas Pakai');
    expect(savings.text()).toContain('Dana Ditabung');
    expect(savings.text()).toContain('Total Kekayaan');
    expect(savings.text()).toContain('USD +10%');

    await savings.findAll('button').find((b) => b.text().includes('Target baru')).trigger('click');
    await savings.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();

    await savings.findAll('button').find((b) => b.text() === 'Sisihkan').trigger('click');
    await savings.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();

    await savings.findAll('button').find((b) => b.text() === 'Tarik').trigger('click');
    await savings.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();

    await savings.find('[aria-label="Reset acuan kurs ke kurs saat ini"]').trigger('click');
    await flushPromises();

    await savings.findAll('button').find((b) => b.text().includes('Atur kurs USD')).trigger('click');
    await savings.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();

    await savings.find('[aria-label="Hapus target tabungan"]').trigger('click');
    await flushPromises();
    savings.unmount();

    // Test BudgetAlertBar boundary statuses (69%, 70%, 89%, 90%, 105%) and rule/threshold modals
    const baseBudget = {
      lingkup: 'PRIBADI',
      bulan: '2026-12',
      waspadaPct: 70,
      kritisPct: 90,
      plafonManualIdr: null,
      totalPemasukanBulanIni: 1250000,
      totalPlafonIdr: 1000000,
      rules: [
        { id: 1, namaKantong: 'Kebutuhan', peran: 'KEBUTUHAN', mode: 'PERSEN', nilai: 50, aktif: true },
        { id: 2, namaKantong: 'Keinginan', peran: 'KEINGINAN', mode: 'PERSEN', nilai: 30, aktif: true },
        { id: 3, namaKantong: 'Tabungan', peran: 'TABUNGAN', mode: 'PERSEN', nilai: 20, aktif: true },
      ],
    };
    const boundaryCases = [
      { pct: 69, status: 'AMAN', warna: 'GREEN', label: 'Aman' },
      { pct: 70, status: 'WASPADA', warna: 'AMBER', label: 'Waspada' },
      { pct: 89, status: 'WASPADA', warna: 'AMBER', label: 'Waspada' },
      { pct: 90, status: 'KRITIS', warna: 'RED', label: 'Kritis / Boros' },
      { pct: 105, status: 'KRITIS', warna: 'RED', label: 'Kritis / Boros' },
    ];
    for (const c of boundaryCases) {
      vi.spyOn(api, 'anggaran').mockResolvedValueOnce({
        ...baseBudget,
        totalPengeluaranBulanIni: c.pct * 10000,
        pemakaianPct: c.pct,
        status: c.status,
        warna: c.warna,
      });
      const bar = mount(BudgetAlertBar, { props: { lingkup: 'PRIBADI', bulan: '2026-12' } });
      await flushPromises();
      expect(bar.find('[data-testid="budget-status-badge"]').text()).toContain(c.label);
      expect(bar.find('[data-testid="budget-status-badge"]').text()).toContain(`${c.pct}%`);
      bar.unmount();
    }

    const barInteractive = mount(BudgetAlertBar, { props: { lingkup: 'PRIBADI', bulan: '2026-12' } });
    await flushPromises();
    await barInteractive.findAll('button').find((b) => b.text() === 'Kantong Auto-Split').trigger('click');
    await barInteractive.findAll('[role="dialog"] button').find((b) => b.text().includes('Tambah kantong')).trigger('click');
    // Adding 10% to 50+30+20 makes 110% -> triggers >100% validation
    await barInteractive.find('[role="dialog"] form').trigger('submit.prevent');
    expect(barInteractive.text()).toContain('100%');
    // Switch new pocket to TETAP and submit
    const modeSelects = barInteractive.findAll('[role="dialog"] select');
    await modeSelects[modeSelects.length - 1].setValue('TETAP');
    const nameInputs = barInteractive.findAll('[role="dialog"] input[type="text"], [role="dialog"] input:not([type])');
    nameInputs[nameInputs.length - 1].element.value = 'Sedekah';
    await nameInputs[nameInputs.length - 1].trigger('input');
    await barInteractive.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();

    await barInteractive.findAll('button').find((b) => b.text() === 'Atur ambang').trigger('click');
    await barInteractive.find('[aria-label="Batas Waspada (%)"]').setValue('95');
    await barInteractive.find('[role="dialog"] form').trigger('submit.prevent');
    expect(barInteractive.text()).toContain('Waspada < Kritis');
    await barInteractive.find('[aria-label="Batas Waspada (%)"]').setValue('65');
    await barInteractive.find('[aria-label="Batas Kritis (%)"]').setValue('85');
    await barInteractive.find('[role="dialog"] form').trigger('submit.prevent');
    await flushPromises();
    barInteractive.unmount();

    // Test FeatureNotesModal (filter, copy markdown, create, edit, change status, delete)
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } });
    const notesModal = mount(FeatureNotesModal, { props: { modelValue: false } });
    await notesModal.setProps({ modelValue: true });
    await flushPromises();
    expect(notesModal.text()).toContain('Export PDF');

    // Copy Markdown
    await notesModal.findAll('button').find((b) => b.text().includes('Salin Markdown')).trigger('click');
    await flushPromises();
    expect(writeText).toHaveBeenCalledWith(expect.stringContaining('Export PDF'));

    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: undefined });
    await notesModal.findAll('button').find(b => b.text().includes('Tersalin!')).trigger('click');
    expect(notesModal.text()).toContain('Papan klip tidak tersedia');
    expect(notesModal.text()).not.toContain('Tersalin!');

    // Filter status
    await notesModal.findAll('[aria-label="Filter status catatan"] button')[3].trigger('click'); // Selesai (empty)
    expect(notesModal.text()).toContain('Belum ada catatan pada filter ini');
    await notesModal.findAll('[aria-label="Filter status catatan"] button')[0].trigger('click'); // Semua

    // Change status inline
    await notesModal.find('[aria-label="Ubah status Export PDF"]').setValue('DIRENCANAKAN');
    await flushPromises();

    expect(api.notes).toHaveBeenCalledWith('/1', 'PUT', expect.objectContaining({ status: 'DIRENCANAKAN' }));
    // Create new note
    await notesModal.findAll('button').find((b) => b.text().includes('Tambah catatan')).trigger('click');
    await notesModal.find('[aria-label="Judul catatan"]').setValue('Dark Mode Chart');
    await notesModal.find('[aria-label="Detail catatan"]').setValue('Perjelas garis grid');
    await notesModal.find('form').trigger('submit.prevent');
    await flushPromises();

    expect(api.notes).toHaveBeenCalledWith('', 'POST', expect.objectContaining({ judul: 'Dark Mode Chart' }));
    // Edit note
    await notesModal.find('[aria-label="Edit catatan fitur"]').trigger('click');
    await notesModal.find('form').trigger('submit.prevent');
    await flushPromises();

    window.confirm.mockReturnValueOnce(false);
    await notesModal.find('[aria-label="Hapus catatan fitur"]').trigger('click');
    expect(api.notes).not.toHaveBeenCalledWith('/1', 'DELETE');
    // Delete note
    await notesModal.find('[aria-label="Hapus catatan fitur"]').trigger('click');
    await flushPromises();
    expect(api.notes).toHaveBeenCalledWith('/1', 'DELETE');
    notesModal.unmount();
  });
});

describe('Receipt scanner (Tahap 6)', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('compresses large images and gracefully falls back when canvas is unavailable', async () => {
    const small = new File([new Uint8Array(100)], 'small.jpg', { type: 'image/jpeg' });
    expect(await compressReceiptImage(small)).toBe(small);

    const large = new File([new Uint8Array(500 * 1024)], 'big.png', { type: 'image/png' });
    const origCreateObjectUrl = URL.createObjectURL;
    const origRevokeObjectUrl = URL.revokeObjectURL;
    const origImage = globalThis.Image;
    const origGetContext = HTMLCanvasElement.prototype.getContext;
    const origToBlob = HTMLCanvasElement.prototype.toBlob;

    URL.createObjectURL = vi.fn(() => 'blob:mock-receipt');
    URL.revokeObjectURL = vi.fn();
    globalThis.Image = class {
      width = 2400;
      height = 1800;
      onload = null;
      onerror = null;
      set src(_v) {
        queueMicrotask(() => this.onload && this.onload());
      }
    };

    try {
      HTMLCanvasElement.prototype.getContext = vi.fn(() => null);
      expect(await compressReceiptImage(large)).toBe(large);

      HTMLCanvasElement.prototype.getContext = vi.fn(() => ({ drawImage: vi.fn() }));
      HTMLCanvasElement.prototype.toBlob = function (cb) {
        cb(new Blob([new Uint8Array(120 * 1024)], { type: 'image/jpeg' }));
      };
      const compressed = await compressReceiptImage(large);
      expect(compressed.type).toBe('image/jpeg');
      expect(compressed.name).toBe('big.jpg');
      expect(compressed.size).toBe(120 * 1024);
    } finally {
      URL.createObjectURL = origCreateObjectUrl;
      URL.revokeObjectURL = origRevokeObjectUrl;
      globalThis.Image = origImage;
      HTMLCanvasElement.prototype.getContext = origGetContext;
      HTMLCanvasElement.prototype.toBlob = origToBlob;
    }
  });

  it('sends multipart receipt scan and separates title/description on transaksi API', async () => {
    saveSession({ id: 1, username: 'admin', token: 'secret-jwt' });
    const client = api.client;
    const origAdapter = client.defaults.adapter;
    let capturedDeskripsi = '';

    client.defaults.adapter = async (config) => {
      const ok = (data) => ({ data, status: 200, statusText: 'OK', headers: {}, config });
      if (config.url === '/transaksi/scan-struk') {
        expect(config.method).toBe('post');
        return ok({
          isReceipt: true,
          merchant: 'Alfamart',
          tanggal: '2027-01-02',
          jenis: 'PENGELUARAN',
          kategoriId: 2,
          kategori: 'Makan',
          total: 19000,
          pajak: 0,
          diskon: 0,
          metodePembayaran: 'QRIS',
          items: [{ nama: 'Roti Tawar', qty: 1, hargaSatuan: 19000, subtotal: 19000 }],
          judulSaran: 'Belanja Alfamart',
          deskripsiSaran: '1x Roti Tawar (19000) | Pembayaran: QRIS',
          modelUsed: 'gemini-3.5-flash-lite',
          cached: false,
        });
      }
      if (config.url === '/transaksi' && config.method === 'post') {
        const parsed = typeof config.data === 'string' ? JSON.parse(config.data) : config.data;
        capturedDeskripsi = parsed.deskripsi;
        return ok({ id: 42, tanggal: '2027-01-02', jenis: 'PENGELUARAN', kategoriId: 2, kategori: 'Makan', deskripsi: capturedDeskripsi, jumlah: 19000 });
      }
      return ok({});
    };

    try {
      const file = new File([new Uint8Array([0xff, 0xd8, 0xff])], 'struk.jpg', { type: 'image/jpeg' });
      const scan = await api.scanReceipt(file);
      expect(scan.merchant).toBe('Alfamart');
      expect(scan.total).toBe(19000);

      const saved = await api.createTransaction({
        title: 'Belanja Alfamart',
        description: '1x Roti Tawar (19000) | Pembayaran: QRIS',
        amount: 19000,
        type: 'PENGELUARAN',
        categoryId: 2,
        category: 'Makan',
        date: '2027-01-02',
      });
      expect(capturedDeskripsi).toBe('Belanja Alfamart\n---\n1x Roti Tawar (19000) | Pembayaran: QRIS');
      expect(saved.title).toBe('Belanja Alfamart');
      expect(saved.description).toBe('1x Roti Tawar (19000) | Pembayaran: QRIS');
    } finally {
      client.defaults.adapter = origAdapter;
    }
  });

  it('auto-fills TransactionForm from receipt scan, supports preview/edit, and shows errors', async () => {
    const store = useTransactionStore();
    store.categories = sampleCategories;

    const scanSpy = vi.spyOn(api, 'scanReceipt').mockResolvedValueOnce({
      isReceipt: true,
      merchant: 'Alfamart',
      tanggal: '2027-01-02',
      jenis: 'PENGELUARAN',
      kategoriId: 2,
      kategori: 'Makan',
      total: 19000,
      pajak: 0,
      diskon: 0,
      metodePembayaran: 'QRIS',
      items: [
        { nama: 'Air Mineral', qty: 2, hargaSatuan: 3500, subtotal: 7000 },
        { nama: 'Roti Tawar', qty: 1, hargaSatuan: 12000, subtotal: 12000 },
      ],
      judulSaran: 'Belanja Alfamart',
      deskripsiSaran: '2x Air Mineral (7000), 1x Roti Tawar (12000) | Pembayaran: QRIS',
      modelUsed: 'gemini-3.5-flash-lite',
      cached: false,
    });

    const form = mount(TransactionForm, {
      props: { modelValue: false, submitting: false, saveError: '' },
    });
    await form.setProps({ modelValue: true });

    const origCreateObjectUrl = URL.createObjectURL;
    const origRevokeObjectUrl = URL.revokeObjectURL;
    URL.createObjectURL = vi.fn(() => 'blob:preview-receipt');
    URL.revokeObjectURL = vi.fn();
    try {
      const fileInput = form.find('input[type="file"]');
      const validFile = new File([new Uint8Array([0xff, 0xd8, 0xff])], 'struk.jpg', { type: 'image/jpeg' });
      Object.defineProperty(fileInput.element, 'files', { value: [validFile], configurable: true });
      await fileInput.trigger('change');
      await flushPromises();

      expect(scanSpy).toHaveBeenCalledTimes(1);
      expect(form.text()).toContain('Struk terbaca: Alfamart (2 item)');
      expect(form.text()).toContain('Air Mineral');
      expect(form.find('#transaction-description').element.value).toContain('QRIS');

      await form.find('#receipt-prompt').setValue('ambil kopi saja');
      scanSpy.mockResolvedValueOnce({
        isReceipt: true,
        merchant: 'Alfamart',
        tanggal: '2027-01-02',
        jenis: 'PENGELUARAN',
        kategoriId: 2,
        kategori: 'Makan',
        total: 12000,
        pajak: 0,
        diskon: 0,
        metodePembayaran: 'QRIS',
        items: [{ nama: 'Kopi Susu', qty: 1, hargaSatuan: 12000, subtotal: 12000 }],
        judulSaran: 'Kopi Susu Alfamart',
        deskripsiSaran: '1x Kopi Susu (12000) | Pembayaran: QRIS',
        modelUsed: 'gemini-3.5-flash-lite',
        cached: false,
      });
      await form.findAll('button').find((b) => b.text() === 'Pindai ulang').trigger('click');
      await flushPromises();
      expect(scanSpy).toHaveBeenLastCalledWith(expect.any(File), 'ambil kopi saja');
      expect(form.text()).toContain('Kopi Susu');

      const titleInput = form.findAll('input')[0];
      titleInput.element.value = 'Belanja Mingguan Alfamart';
      await titleInput.trigger('input');
      await form.find('form').trigger('submit.prevent');

      expect(form.emitted('submit')?.[0]?.[0]).toMatchObject({
        title: 'Belanja Mingguan Alfamart',
        amount: 12000,
        type: 'PENGELUARAN',
        categoryId: 2,
        date: '2027-01-02',
      });

      scanSpy.mockRejectedValueOnce({
        isAxiosError: true,
        response: { data: { message: 'Gambar tidak terdeteksi sebagai struk' } },
      });
      await fileInput.trigger('change');
      await flushPromises();
      expect(form.find('[role="alert"]').text()).toContain('Gambar tidak terdeteksi sebagai struk');
    } finally {
      URL.createObjectURL = origCreateObjectUrl;
      URL.revokeObjectURL = origRevokeObjectUrl;
      form.unmount();
    }
  });
});
