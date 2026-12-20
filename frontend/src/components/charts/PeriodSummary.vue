<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { Bar } from 'vue-chartjs';
import { Chart, BarElement, CategoryScale, LinearScale, Tooltip, type ChartOptions } from 'chart.js';
import { ArrowDownLeftIcon, ArrowUpRightIcon, BanknotesIcon, QueueListIcon, ChevronLeftIcon, ChevronRightIcon } from '@heroicons/vue/24/outline';
import { useDarkMode } from '@/composables/useDarkMode';
import { formatCurrency as money } from '@/utils/format';

Chart.register(BarElement, CategoryScale, LinearScale, Tooltip);
interface Row { date:string; amount:number; income:boolean; title:string }
const props = defineProps<{ rows:Row[]; shared?:boolean; month?:string }>();
const { isDark } = useDarkMode();
const period = ref<'day'|'week'|'month'|'year'>('month');
const income = ref(true);
const today = () => new Intl.DateTimeFormat('sv-SE',{ timeZone:'Asia/Jakarta' }).format(new Date());
const anchor = ref(today());
watch(() => props.month, (val) => {
  if (val && /^\d{4}-\d{2}$/.test(val)) {
    period.value = 'month';
    anchor.value = val + '-01';
  }
}, { immediate: true });
const key = (d:Date) => d.toISOString().slice(0,10);
const date = (s:string) => new Date(s+'T12:00:00Z');
const shift = (s:string,n:number) => key(new Date(+date(s)+n*86400000));
const label = (s:string, opts:Intl.DateTimeFormatOptions) => date(s).toLocaleDateString('id-ID',{...opts,timeZone:'UTC'});
const short = (s:string) => label(s,{day:'numeric',month:'short'});
const range = computed(()=>{
  const end = anchor.value;
  const year = end.slice(0,4);
  if(period.value==='year') return { start:year+'-01-01',end:year+'-12-31',caption:year };
  if(period.value==='month') {
    const start=end.slice(0,7)+'-01';
    const last=date(start);
    last.setUTCMonth(last.getUTCMonth()+1,0);
    return {start,end:key(last),caption:label(start,{month:'long',year:'numeric'})};
  }
  const start=period.value==='week'?shift(end,-6):end;
  return {start,end,caption:(start===end?'':short(start)+' – ')+label(end,{dateStyle:'medium'})};
});
function move(n:number) {
  const d=date(range.value.start);
  if(period.value==='year') d.setUTCFullYear(d.getUTCFullYear()+n);
  else if(period.value==='month') d.setUTCMonth(d.getUTCMonth()+n);
  else d.setUTCDate(d.getUTCDate()+n*(period.value==='week'?7:1));
  anchor.value=key(d);
}
const rows = computed(()=>props.rows.filter(r=>r.date>=range.value.start && r.date<=range.value.end));
const sum = (incoming:boolean) => rows.value.reduce((s,r)=>s+(incoming===r.income?Number(r.amount):0),0);
const cards = computed(()=>{
  const plus=sum(true),minus=sum(false);
  return [
    {title:'Pemasukan',value:money(plus),icon:ArrowDownLeftIcon},
    {title:'Pengeluaran',value:money(minus),icon:ArrowUpRightIcon},
    {title:'Selisih',value:money(plus-minus),icon:BanknotesIcon},
    {title:'Jumlah transaksi',value:rows.value.length,icon:QueueListIcon},
  ];
});
const points = computed(()=>{
  const selected=rows.value.filter(r=>r.income===income.value);
  if(period.value==='day') return selected.map((r,i)=>({label:'#'+(i+1),name:r.title,value:Number(r.amount)}));
  const year=period.value==='year';
  const bins=new Map<string,number>();
  for(const r of selected){
    const bucket=year?r.date.slice(0,7):r.date;
    bins.set(bucket,(bins.get(bucket)||0)+Number(r.amount));
  }
  const size=year?12:period.value==='week'?7:Number(range.value.end.slice(-2));
  return Array.from({length:size},(_,i)=>{
    const d=date(range.value.start);
    if(year) d.setUTCMonth(i);
    else d.setUTCDate(d.getUTCDate()+i);
    const s=key(d);
    return {
      label:year?label(s,{month:'short'}):period.value==='week'?short(s):String(i+1),
      name:year?label(s,{month:'long',year:'numeric'}):label(s,{dateStyle:'long'}),
      value:bins.get(year?s.slice(0,7):s)||0,
    };
  });
});
const series=computed(()=>{
  const peak=Math.max(...points.value.map(p=>p.value),0);
  const accent=props.shared?(isDark.value?'#FFA9CF':'#B72D70'):(isDark.value?'#C2D5FA':'#405881');
  return {labels:points.value.map(p=>p.label),datasets:[{
    data:points.value.map(p=>p.value),maxBarThickness:12,barPercentage:.7,borderRadius:7,
    backgroundColor:points.value.map(p=>p.value===peak?accent:isDark.value?'#7585A1':'#C8CFDB'),
    hoverBackgroundColor:accent,
  }]};
});
const compact = new Intl.NumberFormat('id-ID',{notation:'compact',maximumFractionDigits:1});
const options=computed<ChartOptions<'bar'>>(()=>{
  const color=isDark.value?'#B3BCCD':'#68758B';
  return {
    responsive:true,maintainAspectRatio:false,interaction:{mode:'index',intersect:false},
    scales:{
      x:{border:{display:false},grid:{display:false},ticks:{color,maxRotation:0,autoSkip:true,maxTicksLimit:12}},
      y:{beginAtZero:true,border:{display:false},grid:{color:isDark.value?'#35445D':'#F1F3F6'},ticks:{color,maxTicksLimit:5,callback:v=>compact.format(Number(v))}},
    },
    plugins:{legend:{display:false},tooltip:{backgroundColor:'#141F32',padding:12,displayColors:false,callbacks:{
      title:items=>points.value[items[0]!.dataIndex]?.name.slice(0,38)||'',
      label:ctx=>money(Number(ctx.raw)),
    }}},
  };
});
</script>

<template>
  <section class="grid lg:grid-cols-[1.4fr_1fr] gap-4" aria-label="Ringkasan per periode">
    <article class="panel min-w-0 p-4 sm:p-6">
      <div class="flex flex-wrap gap-2 justify-between items-center">
        <select v-model="income" aria-label="Jenis arus kas" class="bg-transparent font-medium text-sm dark:bg-gray-800">
          <option :value="true">Pemasukan</option><option :value="false">Pengeluaran</option>
        </select>
        <select v-model="period" aria-label="Periode diagram" class="rounded-full bg-gray-100 dark:bg-gray-700 px-3 py-2 text-sm font-medium">
          <option value="day">Harian</option><option value="week">7 hari</option>
          <option value="month">Bulanan</option><option value="year">Tahunan</option>
        </select>
      </div>
      <p class="mt-2 text-2xl sm:text-3xl tracking-tight font-semibold break-words">{{ money(sum(income)) }}</p>
      <div class="flex items-center text-xs text-gray-600 dark:text-gray-300 my-2">
        <button class="icon-button w-10 h-11" aria-label="Periode sebelumnya" @click="move(-1)"><ChevronLeftIcon class="w-4"/></button>
        <span class="text-center">{{ range.caption }}</span>
        <button class="icon-button w-10 h-11" aria-label="Periode berikutnya" @click="move(1)"><ChevronRightIcon class="w-4"/></button>
        <button class="ml-auto min-h-11 underline underline-offset-4" @click="anchor=today()">Hari ini</button>
      </div>
      <div class="h-36 sm:h-44 relative">
        <Bar v-if="points.some(p=>p.value>0)" :data="series" :options="options" :aria-label="range.caption"/>
        <div v-else class="grid place-items-center h-full text-center text-sm text-gray-500 dark:text-gray-300">
          Belum ada {{ income?'pemasukan':'pengeluaran' }} pada periode ini.
        </div>
      </div>
    </article>
    <div class="grid grid-cols-2 gap-3 sm:gap-4">
      <article v-for="card in cards" :key="card.title" class="panel p-3 sm:p-5 flex flex-col justify-between gap-3 sm:gap-6 min-w-0">
        <h3 class="flex justify-between items-center gap-1 text-xs sm:text-sm text-gray-600 dark:text-gray-300">
          {{ card.title }} <component :is="card.icon" class="w-5 shrink-0" :class="shared?'text-pink-500':'text-primary-500'"/>
        </h3>
        <p class="font-semibold tracking-tight text-[clamp(15px,4vw,18px)] sm:text-xl [overflow-wrap:anywhere]">{{ card.value }}</p>
      </article>
    </div>
  </section>
</template>
