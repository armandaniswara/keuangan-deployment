<script setup lang="ts">
import PeriodSummary from '@/components/charts/PeriodSummary.vue';
import FinanceCharts from '@/components/charts/FinanceCharts.vue';
import { computed, ref, onMounted, onUnmounted } from 'vue';
import { HeartIcon, PlusIcon, Cog6ToothIcon, ArrowPathIcon, PencilSquareIcon, TrashIcon, ArrowDownLeftIcon, ArrowUpRightIcon, MagnifyingGlassIcon } from '@heroicons/vue/24/outline';
import { api, apiErrorMessage } from '@/services/api';
import { useTransactionStore } from '@/stores/transactions';
import { formatCurrency as money } from '@/utils/format';
import type { AllocationRule, Bulanan, KategoriTotal } from '@/types';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import SavingsPanel from '@/components/ui/SavingsPanel.vue';
import BudgetAlertBar from '@/components/charts/BudgetAlertBar.vue';

const store = useTransactionStore();

const kinds = {
  MASUK:'Uang masuk', KELUAR:'Uang keluar', IMPIAN:'Impian', SETOR:'Setoran',
  PESAN:'Surat cinta', KENCAN:'Rencana kencan', KENANGAN:'Kenangan', HADIAH:'Hadiah rahasia', TANTANGAN:'Tantangan',
};
type Kind = keyof typeof kinds;
interface Person { id:number; nama:string; foto:string }
interface Entry {
  id:number; anggota:number; jenis:Kind; judul:string; jumlah:number; induk:number|null;
  tanggal:string; foto:string; disukai:boolean;
  kategoriId?:number|null; kategori?:string|null; sumberTransaksiId?:number|null;
}
interface Room { canInvite?:boolean; people:Person[]; items:Entry[]; me:number; start:string }
const sections: { name:string; types:Kind[] }[] = [
  { name:'Dompet kita', types:['MASUK','KELUAR'] },
  { name:'Impian', types:['IMPIAN','TANTANGAN'] },
  { name:'Surat cinta', types:['PESAN'] },
  { name:'Kencan', types:['KENCAN'] },
  { name:'Kenangan', types:['KENANGAN'] },
  { name:'Hadiah rahasia', types:['HADIAH'] },
  { name:'Rekap bulanan', types:[] },
];
const room = ref<Room>({people:[],items:[],me:0,start:''});
const roomIndex = defineModel<number>('roomIndex',{default:0});
const section = computed(()=>sections[roomIndex.value]!);
const profile = ref({nama:'',foto:'',mulai:''});
const invitation = ref(false);
const busy = ref(false);
const error = ref('');
const photoBusy = ref(false);
const settings = ref(false);
const creating = ref(false);
const editingId = ref<number|null>(null);
const deleting = ref<Entry|null>(null);
const canManage = (item:Entry) => item.anggota===room.value.me || !['HADIAH','PESAN'].includes(item.jenis);
const dateKey = () => new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Jakarta'}).format(new Date());
const today = ref(dateKey());
const month = ref(today.value.slice(0,7));
const searchQuery = ref('');
const filterKind = ref<'ALL'|'MASUK'|'KELUAR'>('ALL');
const filterCategory = ref('');
const rows = computed(() => room.value.items.filter(i => section.value.types.includes(i.jenis)));
const walletCategories = computed(() => {
  const names = new Set<string>();
  for (const item of room.value.items) {
    if ((item.jenis === 'MASUK' || item.jenis === 'KELUAR') && item.kategori) names.add(item.kategori);
  }
  return [...names].sort((a, b) => a.localeCompare(b, 'id-ID'));
});
const filteredWalletRows = computed(() => {
  let result = rows.value;
  if (filterKind.value !== 'ALL') result = result.filter(i => i.jenis === filterKind.value);
  if (filterCategory.value) result = result.filter(i => (i.kategori || 'Lainnya') === filterCategory.value);
  if (searchQuery.value.trim()) {
    const q = searchQuery.value.trim().toLowerCase();
    result = result.filter(i =>
      i.judul.toLowerCase().includes(q) ||
      (i.kategori || '').toLowerCase().includes(q) ||
      (person(i.anggota)?.nama || '').toLowerCase().includes(q)
    );
  }
  return result;
});
const monthly = computed(() => room.value.items.filter(i => i.tanggal.startsWith(month.value)));
const total = (kind:Kind, list=room.value.items) => list.filter(i=>i.jenis===kind).reduce((s,i)=>s+i.jumlah,0);
const ledger = computed(()=>room.value.items.filter(e=>e.jenis==='MASUK'||e.jenis==='KELUAR')
  .map(e=>({date:e.tanggal,amount:e.jumlah,income:e.jenis==='MASUK',title:e.judul})));
const kitaMonthly = computed<Bulanan>(() => {
  const base = new Date(today.value + 'T12:00:00Z');
  const keys: string[] = [];
  const labels: string[] = [];
  for (let i = 5; i >= 0; i--) {
    const d = new Date(Date.UTC(base.getUTCFullYear(), base.getUTCMonth() - i, 1));
    keys.push(d.toISOString().slice(0, 7));
    labels.push(d.toLocaleDateString('id-ID', { month: 'short', timeZone: 'UTC' }));
  }
  const pemasukan = keys.map(k => room.value.items
    .filter(e => e.jenis === 'MASUK' && e.tanggal.startsWith(k))
    .reduce((s, e) => s + Number(e.jumlah), 0));
  const pengeluaran = keys.map(k => room.value.items
    .filter(e => e.jenis === 'KELUAR' && e.tanggal.startsWith(k))
    .reduce((s, e) => s + Number(e.jumlah), 0));
  return { labels, pemasukan, pengeluaran };
});
const kitaCategories = computed<KategoriTotal[]>(() => {
  const map = new Map<string, KategoriTotal>();
  for (const e of room.value.items) {
    if (e.jenis !== 'MASUK' && e.jenis !== 'KELUAR') continue;
    const jenis = e.jenis === 'MASUK' ? 'PEMASUKAN' : 'PENGELUARAN';
    const kategori = e.kategori || 'Lainnya';
    const key = jenis + ':' + kategori;
    const prev = map.get(key);
    if (prev) prev.total += Number(e.jumlah);
    else map.set(key, { kategori, jenis, total: Number(e.jumlah) });
  }
  return [...map.values()];
});
const formCategories = computed(() => {
  const target = draft.value.jenis === 'MASUK' ? 'PEMASUKAN' : 'PENGELUARAN';
  return store.categories.filter(k => k.aktif && k.jenis === target);
});
const balance = computed(()=>total('MASUK')-total('KELUAR'));
const saved = (item:Entry) => total('SETOR',room.value.items.filter(i=>i.induk===item.id));
const person = (id:number) => room.value.people.find(p=>p.id===id);
const day = (d:string) => new Date(d+'T00:00:00Z');
const display = (d:string) => day(d).toLocaleDateString('id-ID',{dateStyle:'medium',timeZone:'UTC'});
const days = (from:string,to:string) => Math.round((+day(to)-+day(from))/86400000);
const anniversary = computed(()=>{
  const start=room.value.start;
  let year=Number(today.value.slice(0,4));
  if (year+start.slice(4)<today.value || year===Number(start.slice(0,4))) year++;
  return days(today.value,year+start.slice(4));
});
const isGoal = (k:Kind) => ['IMPIAN','HADIAH','TANTANGAN'].includes(k);
const DEFAULT_SPLIT_RULES: AllocationRule[] = [
  { namaKantong: 'Kebutuhan', peran: 'KEBUTUHAN', mode: 'PERSEN', nilai: 50, aktif: true },
  { namaKantong: 'Keinginan', peran: 'KEINGINAN', mode: 'PERSEN', nilai: 30, aktif: true },
  { namaKantong: 'Tabungan', peran: 'TABUNGAN', mode: 'PERSEN', nilai: 20, aktif: true },
];
const kitaSplitRules = ref<AllocationRule[]>([]);
const kitaSavingsPanel = ref<InstanceType<typeof SavingsPanel> | null>(null);
const kitaBudgetBar = ref<InstanceType<typeof BudgetAlertBar> | null>(null);
const blank = (jenis:Kind,induk:number|null=null) => ({
  jenis, induk, judul:'', tanggal:today.value, jumlah:null as number|null, foto:'',
  kategoriId:null as number|null, ambilDariPribadi: jenis === 'MASUK', autoSplit: false,
});
const draft = ref(blank('MASUK'));
const kitaPreviewSplits = computed(() => {
  const amt = Number(draft.value.jumlah || 0);
  let remaining = amt;
  const rules = (kitaSplitRules.value.length ? kitaSplitRules.value : DEFAULT_SPLIT_RULES).filter(r => r.aktif);
  return rules.map(r => {
    const raw = r.mode === 'PERSEN' ? Math.round((amt * r.nilai) / 100) : r.nilai;
    const nominal = Math.max(0, Math.min(remaining, raw));
    remaining = Math.max(0, remaining - nominal);
    return { ...r, nominal };
  });
});
function open(kind:Kind, parent?:Entry) {
  error.value='';
  editingId.value=null;
  draft.value=blank(kind,parent?.id);
  if(parent) draft.value.judul='Setoran untuk '+parent.judul.slice(0,460);
  creating.value=true;
}
function edit(item:Entry) {
  error.value='';
  editingId.value=item.id;
  draft.value={
    jenis:item.jenis, induk:item.induk, judul:item.judul, tanggal:item.tanggal,
    jumlah:item.jumlah, foto:item.foto||'',
    kategoriId:item.kategoriId ?? null, ambilDariPribadi: Boolean(item.sumberTransaksiId), autoSplit: false,
  };
  creating.value=true;
}
function editProfile() {
  const me=person(room.value.me);
  profile.value={nama:me?.nama || '',foto:me?.foto || '',mulai:room.value.start};
  error.value='';
  settings.value=true;
}
async function load() {
  today.value=dateKey();
  const [data] = await Promise.all([
    api.kita<Room>(),
    store.categories.length ? Promise.resolve() : store.fetchCategories().catch(() => {}),
  ]);
  room.value=data;
}
async function run(task:()=>Promise<void>) {
  if(busy.value) return;
  busy.value=true;
  error.value='';
  try { await task(); }
  catch (e) { error.value=apiErrorMessage(e, 'Gagal memuat atau menyimpan data. Coba lagi.'); }
  finally { busy.value=false; }
}
async function invite() {
  if(!window.confirm('Kirim satu undangan Gmail ke pasangan yang terdaftar sekarang?')) return;
  await api.kita('/invite','POST',{confirm:true});
  invitation.value=true;
}
async function saveProfile() {
  await api.kita('/profile','PUT',{...profile.value,mulai:profile.value.mulai||null});
  settings.value=false;
  await load();
}
async function save() {
  const payload={...draft.value,jumlah:draft.value.jumlah||0};
  const isNewMasukSplit = editingId.value===null && draft.value.jenis==='MASUK' && draft.value.autoSplit && payload.jumlah > 0;
  if(editingId.value!==null) await api.kita('/entries/'+editingId.value,'PUT',payload);
  else await api.kita('/entries','POST',payload);
  if(isNewMasukSplit) {
    await api.anggaran('/terapkan','POST',{lingkup:'KITA',jumlah:payload.jumlah,tanggal:draft.value.tanggal});
  }
  creating.value=false;
  editingId.value=null;
  await load();
  void kitaSavingsPanel.value?.load();
  void kitaBudgetBar.value?.load();
}
async function remove() {
  if(!deleting.value) return;
  await api.kita('/entries/'+deleting.value.id,'DELETE');
  deleting.value=null;
  await load();
  void kitaSavingsPanel.value?.load();
  void kitaBudgetBar.value?.load();
}
async function react(id:number) {
  await api.kita('/heart/'+id,'PUT');
  await load();
}
async function photo(event:Event, target:{foto:string}) {
  const file=(event.target as HTMLInputElement).files?.[0];
  if(!file) return;
  photoBusy.value=true;
  error.value='';
  try {
    const img=await createImageBitmap(file);
    const scale=Math.min(1,720/Math.max(img.width,img.height));
    const canvas=document.createElement('canvas');
    canvas.width=Math.round(img.width*scale);
    canvas.height=Math.round(img.height*scale);
    canvas.getContext('2d')!.drawImage(img,0,0,canvas.width,canvas.height);
    img.close();
    const data=canvas.toDataURL('image/jpeg',.72);
    if(data.length>350000) throw Error();
    target.foto=data;
  } catch { error.value='Gunakan foto JPG atau PNG yang lebih kecil.'; }
  finally { photoBusy.value=false; }
}
const ideas=['Piknik sambil melihat senja','Masak menu favorit berdua','Maraton film di rumah','Jalan pagi dan sarapan','Berburu buku bekas','Ngopi dan bertukar surat'];
let timer:number;
onMounted(()=>{
  void run(load);
  timer=window.setInterval(()=>{ if(!document.hidden && !creating.value && !settings.value) void run(load); },60000);
});
onUnmounted(()=>clearInterval(timer));
</script>

<template>
  <main class="space-y-4 sm:space-y-5">
    <div v-if="error && !creating && !settings" role="alert" class="panel p-4">{{ error }}</div>
    <section class="couple relative overflow-hidden rounded-3xl bg-gradient-to-br from-[#C23779] via-[#B72D70] to-[#982452] text-white p-6 sm:p-9">
      <svg class="absolute right-0 bottom-0 w-1/2 h-full opacity-20 pointer-events-none" viewBox="0 0 460 240" preserveAspectRatio="xMaxYMid slice" aria-hidden="true">
        <g transform="translate(300 145) rotate(-16)" fill="none" stroke="#F9EEF0">
          <path v-for="n in 26" :key="n" :transform="'scale('+(0.5+n*.085)+')'" d="M0 65C-140-16-40-99 0-42C40-99 140-16 0 65Z"/>
        </g>
      </svg>
      <div class="relative flex flex-wrap justify-between gap-4 sm:gap-6 items-center">
        <div>
          <div class="flex items-center gap-2 mb-2 sm:mb-4">
            <template v-for="(p,i) in room.people" :key="p.id">
              <HeartIcon v-if="i" class="w-5 h-5 fill-pink-200 text-pink-200"/>
              <img v-if="p.foto" :src="p.foto" :alt="p.nama" class="avatar"/>
              <span v-else class="avatar">{{ p.nama[0]?.toUpperCase() }}</span>
            </template>
            <button @click="editProfile" class="inline-flex items-center gap-2 text-sm rounded-full bg-white/15 px-4 py-2 ml-2 hover:bg-white/25">
              <Cog6ToothIcon class="w-4 h-4"/>Profil kita
            </button>
          </div>
          <h1 class="text-2xl sm:text-4xl tracking-tight font-semibold break-words">
            {{ room.people.map(p=>p.nama).join(' & ') || 'Kita' }}
          </h1>
          <p v-if="room.start" class="mt-2 text-pink-50">{{ days(room.start,today) }} hari bersama · {{ anniversary===0?'Selamat anniversary!':anniversary+' hari menuju anniversary' }}</p>
          <button v-else class="mt-2 text-pink-50 hover:underline" @click="editProfile">Atur tanggal jadian kalian</button>
        </div>
        <div class="max-sm:w-full max-sm:pt-3 max-sm:border-t max-sm:border-white/20 sm:text-right">
          <p class="text-sm text-pink-50">Saldo dompet bersama</p>
          <p class="mt-1 text-2xl sm:text-3xl tracking-tight font-semibold">{{ money(balance) }}</p>
        </div>
      </div>
    </section>
    <div class="hidden md:flex flex-wrap items-center gap-1 border-b border-gray-200 dark:border-gray-700">
      <button v-for="(s,i) in sections" :key="s.name" @click="roomIndex=i" :aria-pressed="section.name===s.name"
        class="px-3 py-3 text-sm border-b-2 font-medium"
        :class="section.name===s.name?'text-primary-600 dark:text-white border-primary-500':'text-gray-500 dark:text-gray-300 border-transparent hover:bg-primary-100 dark:hover:bg-gray-700'">{{ s.name }}</button>
      <button aria-label="Segarkan" class="icon-button ml-auto" @click="run(load)"><ArrowPathIcon class="w-5 h-5"/></button>
    </div>
    <section class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <div class="flex items-center justify-between">
          <h2 class="font-semibold text-xl sm:text-2xl tracking-tight">{{ section.name }}</h2>
          <button class="icon-button md:hidden" aria-label="Segarkan" @click="run(load)"><ArrowPathIcon class="w-5 h-5"/></button>
        </div>
        <p class="text-gray-500 dark:text-gray-300 text-sm mt-1">{{ section.types[0]==='HADIAH'?'Hanya terlihat olehmu, termasuk semua setorannya.':section.types[0]==='MASUK'?'Catatan bersama terpisah dari saldo pribadi.':section.types[0]==='IMPIAN'?'Setoran mencatat progres tanpa mengubah saldo dompet.':section.types[0]==='PESAN'?'Surat untuk pasangan terbuka pada tanggal yang kamu pilih.':'Cerita kalian berdua.' }}</p>
      </div>
      <div class="room-actions flex gap-2 flex-wrap">
        <Button v-for="(k,i) in section.types" :key="k" :variant="i?'secondary':'primary'" @click="open(k)">
          <PlusIcon class="w-4 h-4"/>{{ kinds[k] }}
        </Button>
        <input v-if="!section.types.length" class="field" type="month" aria-label="Bulan rekap" v-model="month"/>
      </div>
    </section>
    <SavingsPanel v-if="section.types[0]==='MASUK'" ref="kitaSavingsPanel" lingkup="KITA" />
    <BudgetAlertBar v-if="section.types[0]==='MASUK'" ref="kitaBudgetBar" lingkup="KITA" @updated="r => kitaSplitRules = r" />
    <PeriodSummary v-if="section.types[0]==='MASUK'" :rows="ledger" shared />
    <FinanceCharts v-if="section.types[0]==='MASUK'" :monthly="kitaMonthly" :categories="kitaCategories" period="Dompet kita" />
    <div v-if="!section.types.length" class="grid gap-4 sm:grid-cols-3">
      <article v-for="k in ['MASUK','KELUAR','SETOR','KENCAN','KENANGAN','PESAN'] as Kind[]" :key="k" class="panel p-6">
        <p class="text-sm">{{ kinds[k] }}</p>
        <p class="text-2xl font-semibold mt-2">{{ ['MASUK','KELUAR','SETOR'].includes(k)?money(total(k,monthly.filter(e=>!room.items.some(g=>g.id===e.induk && g.jenis==='HADIAH')))):monthly.filter(e=>e.jenis===k && e.tanggal<=today).length }}</p>
      </article>
    </div>
    <div v-else-if="!rows.length" class="panel flex flex-col items-center py-12 px-5 text-center">
      <div class="rounded-full bg-[#F9EEF0] p-4 mb-4"><HeartIcon class="w-7 h-7 text-[#A65E75]"/></div>
      <p class="font-medium">Belum ada catatan di sini.</p>
      <button class="text-sm mt-2 text-primary-600 dark:text-primary-200 underline underline-offset-4" @click="open(section.types[0]!)">Tambah {{ kinds[section.types[0]!].toLowerCase() }} pertama</button>
    </div>
    <section v-else-if="section.types[0]==='MASUK'" class="panel overflow-hidden">
      <div class="px-4 sm:px-6 py-4 border-b border-gray-200 dark:border-gray-700 flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <h3 class="text-lg font-semibold tracking-tight">Riwayat dompet kita</h3>
          <span class="text-xs text-gray-500 dark:text-gray-300">{{ filteredWalletRows.length }} catatan</span>
        </div>
        <div class="grid grid-cols-2 sm:flex gap-2 w-full lg:w-auto">
          <div class="relative col-span-2 min-w-0 flex-1 sm:w-56">
            <MagnifyingGlassIcon class="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-gray-500" aria-hidden="true" />
            <input type="search" aria-label="Cari catatan dompet kita" v-model="searchQuery" placeholder="Cari catatan..."
              class="field mt-0 pl-10 py-2" />
          </div>
          <select aria-label="Filter jenis dompet kita" v-model="filterKind" class="field mt-0 w-auto px-3 py-2">
            <option value="ALL">Semua jenis</option>
            <option value="MASUK">Uang masuk</option>
            <option value="KELUAR">Uang keluar</option>
          </select>
          <select aria-label="Filter kategori dompet kita" v-model="filterCategory" class="field mt-0 w-auto px-3 py-2 sm:max-w-[180px]">
            <option value="">Semua kategori</option>
            <option v-for="cat in walletCategories" :key="cat" :value="cat">{{ cat }}</option>
          </select>
        </div>
      </div>
      <div v-if="!filteredWalletRows.length" class="py-10 px-5 text-center text-sm text-gray-500 dark:text-gray-300">
        <p>Tidak ada catatan yang cocok dengan filter.</p>
        <button type="button" class="mt-2 text-primary-600 dark:text-primary-200 underline underline-offset-4 cursor-pointer"
          @click="searchQuery=''; filterKind='ALL'; filterCategory=''">Reset filter</button>
      </div>
      <div v-else class="overflow-x-auto">
        <table class="kita-table w-full text-left text-sm">
          <thead class="bg-gray-50 dark:bg-gray-900/40 text-gray-600 dark:text-gray-300 text-xs">
            <tr>
              <th>Transaksi</th>
              <th class="hidden md:table-cell">Kategori</th>
              <th class="hidden md:table-cell">Tanggal</th>
              <th class="hidden lg:table-cell">Oleh</th>
              <th class="hidden lg:table-cell">Jenis</th>
              <th class="text-right">Jumlah</th>
              <th class="text-right">Aksi</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-gray-200 dark:divide-gray-700">
            <tr v-for="item in filteredWalletRows" :key="item.id" class="hover:bg-gray-50 dark:hover:bg-gray-700/30">
              <td>
                <div class="flex items-center gap-2 sm:gap-3">
                  <div class="grid place-items-center w-8 h-8 sm:w-9 sm:h-9 rounded-full shrink-0"
                    :class="item.jenis==='MASUK' ? 'bg-pink-100 text-[#B72D70] dark:bg-pink-900/40 dark:text-pink-300' : 'bg-gray-100 text-gray-600 dark:bg-gray-700 dark:text-gray-300'">
                    <component :is="item.jenis==='MASUK' ? ArrowDownLeftIcon : ArrowUpRightIcon" class="w-[18px] h-[18px]" stroke-width="2" />
                  </div>
                  <div class="min-w-0 break-words">
                    <p class="font-medium">{{ item.judul }}</p>
                    <p class="md:hidden mt-0.5 text-xs text-gray-500 dark:text-gray-300">
                      {{ item.kategori || 'Lainnya' }} · {{ display(item.tanggal) }} · {{ person(item.anggota)?.nama }}
                    </p>
                  </div>
                </div>
              </td>
              <td class="hidden md:table-cell text-gray-600 dark:text-gray-300">{{ item.kategori || 'Lainnya' }}</td>
              <td class="hidden md:table-cell text-gray-600 dark:text-gray-300 whitespace-nowrap">{{ display(item.tanggal) }}</td>
              <td class="hidden lg:table-cell">{{ person(item.anggota)?.nama }}</td>
              <td class="hidden lg:table-cell">
                <span class="text-xs font-medium px-2.5 py-1 rounded-full"
                  :class="item.jenis==='MASUK' ? 'bg-pink-100 text-[#B72D70] dark:bg-pink-900/40 dark:text-pink-300' : 'bg-gray-100 text-gray-600 dark:bg-gray-700 dark:text-gray-300'">
                  {{ kinds[item.jenis] }}
                </span>
              </td>
              <td class="text-right font-semibold tabular-nums whitespace-nowrap max-sm:text-xs"
                :class="item.jenis==='MASUK' ? 'text-[#B72D70] dark:text-pink-300' : 'text-gray-700 dark:text-gray-300'">
                {{ item.jenis==='MASUK' ? '+' : '−' }}{{ money(item.jumlah) }}
              </td>
              <td>
                <div class="flex justify-end">
                  <button v-if="canManage(item)" type="button" @click="edit(item)" class="icon-button w-9 h-9 sm:w-10 sm:h-10" aria-label="Edit catatan" title="Edit">
                    <PencilSquareIcon class="w-[18px] h-[18px]"/>
                  </button>
                  <button v-if="canManage(item)" type="button" @click="error=''; deleting=item" class="icon-button w-9 h-9 sm:w-10 sm:h-10 hover:text-red-600 dark:hover:text-red-400" aria-label="Hapus catatan" title="Hapus">
                    <TrashIcon class="w-[18px] h-[18px]"/>
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
    <div v-else class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      <article v-for="item in rows" :key="item.id" class="panel p-5 min-w-0">
        <img v-if="item.foto" :src="item.foto" class="w-full rounded-xl aspect-video object-cover mb-4" alt="Foto cerita"/>
        <div class="flex justify-between items-start gap-2 text-xs text-gray-500 dark:text-gray-300">
          <span>{{ kinds[item.jenis] }} · {{ person(item.anggota)?.nama }}</span>
          <div class="flex items-center gap-1 shrink-0">
            <span>{{ display(item.tanggal) }}</span>
            <button v-if="canManage(item)" type="button" @click="edit(item)" class="icon-button w-8 h-8" aria-label="Edit catatan" title="Edit">
              <PencilSquareIcon class="w-4 h-4"/>
            </button>
            <button v-if="canManage(item)" type="button" @click="error=''; deleting=item" class="icon-button w-8 h-8 hover:text-red-600 dark:hover:text-red-400" aria-label="Hapus catatan" title="Hapus">
              <TrashIcon class="w-4 h-4"/>
            </button>
          </div>
        </div>
        <h3 class="font-semibold text-lg my-3 whitespace-pre-line break-words">{{ item.judul }}</h3>
        <template v-if="isGoal(item.jenis)">
          <p class="text-sm">{{ money(saved(item)) }} dari {{ money(item.jumlah) }}</p>
          <progress :value="saved(item)" :max="item.jumlah" class="w-full h-2 my-3 accent-primary-600"/>
          <p v-if="saved(item)>=item.jumlah" class="font-semibold">Target tercapai! ♡</p>
          <Button v-else size="sm" @click="open('SETOR',item)">Catat setoran</Button>
        </template>
        <p v-else-if="item.jenis==='PESAN'" class="text-sm">
          <button v-if="item.anggota!==room.me" @click="run(()=>react(item.id))">{{ item.disukai?'♥ Disukai':'♡ Suka' }}</button>
          <span v-else>{{ item.tanggal>today?'Terjadwal':item.disukai?'♥ Disukai pasangan':'Terkirim' }}</span>
        </p>
        <p v-else-if="item.jumlah" class="font-semibold">{{ item.jenis==='KENCAN'?'Budget ':item.jenis==='MASUK'?'+ ':'− ' }}{{ money(item.jumlah) }}</p>
      </article>
    </div>
    <Modal v-model="settings" title="Profil kita">
      <form class="space-y-4" @submit.prevent="run(saveProfile)">
        <label>Nama panggilanmu<input class="field" required maxlength="40" v-model="profile.nama"/></label>
        <label>Foto profil<input class="block mt-2 text-xs max-w-full" type="file" accept="image/*" @change="photo($event,profile)"/></label>
        <label>Tanggal jadian<input class="field" type="date" :max="today" v-model="profile.mulai"/></label>
        <div v-if="room.canInvite" class="rounded-xl p-4 bg-primary-50 dark:bg-gray-700">
          <p v-if="invitation">Undangan terkirim.</p>
          <button v-else type="button" class="font-semibold" @click="run(invite)">Undang pasangan lewat Gmail</button>
        </div>        <p role="alert">{{ error }}</p>
        <Button type="submit" :disabled="busy||photoBusy">Simpan profil</Button>
      </form>
    </Modal>
    <Modal v-model="creating" :title="(editingId!==null?'Edit ':'')+kinds[draft.jenis]">
      <form class="space-y-4" @submit.prevent="run(save)">
        <label>{{ draft.jenis==='PESAN'?'Pesan untuk pasangan':'Judul atau catatan' }}
          <textarea class="field" rows="3" required maxlength="500" v-model="draft.judul"/>
        </label>
        <button v-if="draft.jenis==='KENCAN'" type="button" class="text-sm underline" @click="draft.judul=ideas[Math.floor(Math.random()*ideas.length)]!">Acak ide kencan</button>
        <label v-if="!['PESAN','KENANGAN'].includes(draft.jenis)">{{ isGoal(draft.jenis)?'Target':draft.jenis==='KENCAN'?'Budget':'Jumlah' }} (Rp)
          <input class="field" type="number" required :min="draft.jenis==='KENCAN'?0:1" v-model.number="draft.jumlah"/>
        </label>
        <label v-if="draft.jenis==='MASUK' || draft.jenis==='KELUAR'">Kategori
          <select class="field" aria-label="Kategori catatan" v-model="draft.kategoriId">
            <option :value="null">Lainnya</option>
            <option v-for="k in formCategories" :key="k.id" :value="k.id">{{ k.nama }}</option>
          </select>
        </label>
        <label v-if="draft.jenis==='MASUK' && editingId===null" class="flex items-center gap-2.5 text-sm font-normal cursor-pointer select-none">
          <input type="checkbox" v-model="draft.ambilDariPribadi" class="w-4 h-4 rounded accent-[#B72D70] cursor-pointer" />
          <span>Ambil dari Dompet Pribadi (otomatis catat pengeluaran pribadi)</span>
        </label>
        <div v-if="draft.jenis==='MASUK' && editingId===null" class="rounded-xl border border-gray-200 dark:border-gray-700 p-3 space-y-2">
          <label class="flex items-center gap-2.5 text-sm font-normal cursor-pointer select-none">
            <input type="checkbox" v-model="draft.autoSplit" class="w-4 h-4 rounded accent-[#B72D70] cursor-pointer" />
            <span>Terapkan Auto-Split ke Kantong Anggaran</span>
          </label>
          <div v-if="draft.autoSplit" class="grid grid-cols-1 sm:grid-cols-3 gap-2 pt-1">
            <div v-for="(s, idx) in kitaPreviewSplits" :key="idx"
              class="rounded-lg bg-gray-50 dark:bg-gray-800 px-2.5 py-1.5 text-xs tabular-nums">
              <p class="text-gray-500 dark:text-gray-300">{{ s.namaKantong }} ({{ s.mode==='PERSEN' ? `${s.nilai}%` : 'Tetap' }})</p>
              <p class="font-semibold mt-0.5">{{ money(s.nominal) }}</p>
            </div>
          </div>
        </div>
        <label>{{ draft.jenis==='PESAN'?'Buka pada':isGoal(draft.jenis)?'Target tanggal':'Tanggal' }}
          <input type="date" class="field" required v-model="draft.tanggal"/>
        </label>
        <label v-if="['IMPIAN','KENANGAN','HADIAH'].includes(draft.jenis)">Foto (opsional)
          <input type="file" class="block text-xs mt-2 max-w-full" accept="image/*" @change="photo($event,draft)"/>
        </label>
        <p role="alert">{{ error }}</p>
        <Button type="submit" :disabled="busy||photoBusy">{{ editingId!==null?'Simpan perubahan':draft.jenis==='PESAN'?'Kirim surat':'Simpan' }}</Button>
      </form>
    </Modal>
    <Modal :model-value="deleting!==null" title="Hapus catatan" size="sm" @update:model-value="deleting=null">
      <p class="text-sm text-gray-700 dark:text-gray-300 mb-4">
        Hapus catatan <strong>{{ deleting?.judul }}</strong>? Tindakan ini tidak dapat dibatalkan.
      </p>
      <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400 mb-3">{{ error }}</p>
      <div class="flex justify-end gap-2">
        <Button variant="secondary" @click="deleting=null">Batal</Button>
        <Button variant="danger" :loading="busy" @click="run(remove)">Hapus</Button>
      </div>
    </Modal>
  </main>
</template>

<style scoped>
.avatar { @apply rounded-full bg-white/15 w-12 h-12 border-2 border-white/75 grid place-items-center object-cover font-semibold text-xl; }
label { @apply block text-sm font-medium; }
.field { @apply mt-1.5; }
.kita-table th, .kita-table td { @apply px-2 sm:px-4 py-3; }
.kita-table th { @apply font-medium; }
.kita-table th:first-child, .kita-table td:first-child { @apply pl-4 sm:pl-6; }
.kita-table th:last-child, .kita-table td:last-child { @apply pr-4 sm:pr-6; }
@media(max-width:639px) {
  .kita-table, .kita-table tbody { display:block; }
  .kita-table thead { position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%); }
  .kita-table tr { display:grid; grid-template-columns:minmax(0,1fr) auto; align-items:center; padding:12px 16px 6px; gap:4px; }
  .kita-table tr td { padding:0; min-width:0; overflow-wrap:anywhere; }
  .kita-table td:first-child { grid-column:1/-1; }
  .kita-table td:nth-child(6) { text-align:left; font-size:14px; }
  .kita-table td:last-child button { width:44px; height:44px; }
}
@media(max-width:767px) {
  .couple { padding:1.1rem; border-radius:20px; overflow-wrap:anywhere; }
  .couple .avatar { width:36px; height:36px; font-size:16px; }
  .couple button { font-size:13px; min-height:36px; margin-left:0; }
  .couple button.rounded-full { padding-inline:10px; }
  .couple p { font-size:13px; }
  .couple p.font-semibold { font-size:1.6rem; }
  .couple + div + section > div { width:100%; min-width:0; }
  .room-actions :deep(button) { flex:1; padding-inline:6px; font-size:13px; gap:4px; }
  .room-actions :deep(button:first-child) { background:#b72d70; }
}
</style>
