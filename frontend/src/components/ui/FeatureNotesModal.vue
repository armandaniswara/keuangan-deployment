<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { api, apiErrorMessage } from '@/services/api';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import { ClipboardDocumentIcon, PencilSquareIcon, PlusIcon, TrashIcon } from '@heroicons/vue/24/outline';

type Kategori = 'IDE_FITUR' | 'KEBUTUHAN' | 'BUG';
type Prioritas = 'RENDAH' | 'SEDANG' | 'TINGGI';
type Status = 'BARU' | 'DIRENCANAKAN' | 'SELESAI';

interface NoteItem {
  id: number;
  userId: number;
  penulis: string;
  judul: string;
  isi: string;
  kategori: Kategori;
  prioritas: Prioritas;
  status: Status;
  createdAt: string;
  updatedAt: string;
}

const props = defineProps<{ modelValue: boolean }>();
const emit = defineEmits<{ (e: 'update:modelValue', value: boolean): void }>();

const notes = ref<NoteItem[]>([]);
const loading = ref(false);
const busy = ref(false);
const error = ref('');
const copied = ref(false);
const filterStatus = ref<'ALL' | Status>('ALL');

const showForm = ref(false);
const editingId = ref<number | null>(null);
const draft = ref<{ judul: string; isi: string; kategori: Kategori; prioritas: Prioritas; status: Status }>({
  judul: '',
  isi: '',
  kategori: 'IDE_FITUR',
  prioritas: 'SEDANG',
  status: 'BARU',
});

const kategoriLabels: Record<Kategori, string> = {
  IDE_FITUR: 'Ide fitur',
  KEBUTUHAN: 'Kebutuhan',
  BUG: 'Bug',
};
const prioritasLabels: Record<Prioritas, string> = {
  RENDAH: 'Rendah',
  SEDANG: 'Sedang',
  TINGGI: 'Tinggi',
};
const statusLabels: Record<Status, string> = {
  BARU: 'Baru',
  DIRENCANAKAN: 'Direncanakan',
  SELESAI: 'Selesai',
};

const filteredNotes = computed(() =>
  filterStatus.value === 'ALL' ? notes.value : notes.value.filter(n => n.status === filterStatus.value)
);

async function load() {
  loading.value = true;
  error.value = '';
  try {
    notes.value = await api.notes<NoteItem[]>('');
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal memuat daftar catatan fitur.');
  } finally {
    loading.value = false;
  }
}

function openCreate() {
  error.value = '';
  editingId.value = null;
  draft.value = { judul: '', isi: '', kategori: 'IDE_FITUR', prioritas: 'SEDANG', status: 'BARU' };
  showForm.value = true;
}

function openEdit(item: NoteItem) {
  error.value = '';
  editingId.value = item.id;
  draft.value = {
    judul: item.judul,
    isi: item.isi,
    kategori: item.kategori,
    prioritas: item.prioritas,
    status: item.status,
  };
  showForm.value = true;
}

async function submitForm() {
  if (busy.value) return;
  busy.value = true;
  error.value = '';
  try {
    if (editingId.value !== null) {
      await api.notes(`/${editingId.value}`, 'PUT', draft.value);
    } else {
      await api.notes('', 'POST', draft.value);
    }
    showForm.value = false;
    editingId.value = null;
    await load();
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal menyimpan catatan fitur.');
  } finally {
    busy.value = false;
  }
}

async function changeStatus(item: NoteItem, nextStatus: Status) {
  if (busy.value || item.status === nextStatus) return;
  busy.value = true;
  error.value = '';
  try {
    await api.notes(`/${item.id}`, 'PUT', {
      judul: item.judul,
      isi: item.isi,
      kategori: item.kategori,
      prioritas: item.prioritas,
      status: nextStatus,
    });
    await load();
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal memperbarui status catatan.');
  } finally {
    busy.value = false;
  }
}

async function removeNote(id: number) {
  if (busy.value || !window.confirm('Hapus catatan ini untuk kalian berdua?')) return;
  busy.value = true;
  error.value = '';
  try {
    await api.notes(`/${id}`, 'DELETE');
    if (editingId.value === id) {
      showForm.value = false;
      editingId.value = null;
    }
    await load();
  } catch (err) {
    error.value = apiErrorMessage(err, 'Gagal menghapus catatan.');
  } finally {
    busy.value = false;
  }
}

async function copyMarkdown() {
  const list = filteredNotes.value;
  const lines = [
    '# Catatan Ide & Feedback Pengembangan',
    '',
    ...list.map((n, i) =>
      `${i + 1}. **[${statusLabels[n.status]} | ${kategoriLabels[n.kategori]} | Prioritas ${prioritasLabels[n.prioritas]}]** ${n.judul}\n   - ${n.isi.replace(/\n+/g, ' ')}`
    ),
  ];
  const text = lines.join('\n');
  try {
    copied.value = false;
    error.value = '';
    if (!navigator.clipboard?.writeText) {
      error.value = 'Papan klip tidak tersedia. Buka aplikasi melalui HTTPS atau localhost.';
      return;
    }
    await navigator.clipboard.writeText(text);
    copied.value = true;
    window.setTimeout(() => { copied.value = false; }, 2000);
  } catch {
    error.value = 'Tidak dapat menyalin ke papan klip.';
  }
}

function statusBadgeClass(st: Status): string {
  if (st === 'SELESAI') return 'bg-emerald-100 text-emerald-800 dark:bg-emerald-900/50 dark:text-emerald-200';
  if (st === 'DIRENCANAKAN') return 'bg-amber-100 text-amber-900 dark:bg-amber-900/50 dark:text-amber-200';
  return 'bg-primary-100 text-primary-800 dark:bg-primary-900/50 dark:text-primary-200';
}

watch(() => props.modelValue, open => {
  if (open) {
    showForm.value = false;
    copied.value = false;
    notes.value = [];
    void load();
  }
}, { immediate: true });
</script>

<template>
  <Modal :model-value="props.modelValue" title="Catatan Ide & Feedback (Plan / Notes)" size="lg"
    @update:model-value="emit('update:modelValue', $event)" @close="emit('update:modelValue', false)">
    <div class="space-y-4">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div class="flex flex-wrap gap-1.5" role="group" aria-label="Filter status catatan">
          <button v-for="opt in ([
            { value: 'ALL', label: 'Semua' },
            { value: 'BARU', label: 'Baru' },
            { value: 'DIRENCANAKAN', label: 'Direncanakan' },
            { value: 'SELESAI', label: 'Selesai' },
          ] as const)" :key="opt.value" type="button"
            :aria-pressed="filterStatus === opt.value"
            @click="filterStatus = opt.value"
            class="px-3 py-1.5 rounded-full text-xs font-medium transition-colors cursor-pointer"
            :class="filterStatus === opt.value
              ? 'bg-primary-600 text-white'
              : 'bg-gray-100 dark:bg-gray-700 text-gray-700 dark:text-gray-200 hover:bg-gray-200 dark:hover:bg-gray-600'">
            {{ opt.label }}
          </button>
        </div>
        <div class="flex flex-wrap gap-2">
          <Button type="button" variant="secondary" size="sm" :disabled="busy || loading || !filteredNotes.length" @click="copyMarkdown">
            <ClipboardDocumentIcon class="w-4 h-4" />{{ copied ? 'Tersalin!' : 'Salin Markdown' }}
          </Button>
          <Button v-if="!showForm" type="button" size="sm" @click="openCreate">
            <PlusIcon class="w-4 h-4" />Tambah catatan
          </Button>
        </div>
      </div>

      <form v-if="showForm" class="rounded-2xl border border-gray-200 dark:border-gray-700 p-4 space-y-3 bg-gray-50/70 dark:bg-gray-800/50"
        @submit.prevent="submitForm">
        <h3 class="text-sm font-semibold">{{ editingId !== null ? 'Edit catatan' : 'Catatan baru' }}</h3>
        <label class="block text-xs font-medium">Judul
          <input class="field mt-1 py-2 text-sm" required maxlength="150" v-model.trim="draft.judul"
            placeholder="Ringkasan ide atau kendala..." aria-label="Judul catatan" />
        </label>
        <div class="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
          <label class="block text-xs font-medium">Kategori
            <select class="field mt-1 py-2 text-sm" v-model="draft.kategori" aria-label="Kategori catatan fitur">
              <option value="IDE_FITUR">Ide fitur</option>
              <option value="KEBUTUHAN">Kebutuhan</option>
              <option value="BUG">Bug</option>
            </select>
          </label>
          <label class="block text-xs font-medium">Prioritas
            <select class="field mt-1 py-2 text-sm" v-model="draft.prioritas" aria-label="Prioritas catatan">
              <option value="RENDAH">Rendah</option>
              <option value="SEDANG">Sedang</option>
              <option value="TINGGI">Tinggi</option>
            </select>
          </label>
          <label class="block text-xs font-medium">Status
            <select class="field mt-1 py-2 text-sm" v-model="draft.status" aria-label="Status catatan">
              <option value="BARU">Baru</option>
              <option value="DIRENCANAKAN">Direncanakan</option>
              <option value="SELESAI">Selesai</option>
            </select>
          </label>
        </div>
        <label class="block text-xs font-medium">Detail catatan
          <textarea class="field mt-1 py-2 text-sm" rows="3" required maxlength="2000" v-model.trim="draft.isi"
            placeholder="Jelaskan alur atau ekspektasi fitur..." aria-label="Detail catatan" />
        </label>
        <div class="flex justify-end gap-2">
          <Button type="button" variant="secondary" size="sm" @click="showForm = false">Batal</Button>
          <Button type="submit" size="sm" :loading="busy">{{ editingId !== null ? 'Simpan perubahan' : 'Simpan catatan' }}</Button>
        </div>
      </form>

      <p v-if="error" role="alert" class="text-sm text-red-600 dark:text-red-400">{{ error }}</p>

      <div v-if="loading" class="py-8 text-center text-sm text-gray-500 dark:text-gray-300">Memuat catatan...</div>
      <p v-else-if="!filteredNotes.length" class="py-8 text-center text-sm text-gray-500 dark:text-gray-300">
        Belum ada catatan pada filter ini. Tambahkan ide fitur atau temuan untuk rencana pengembangan berikutnya.
      </p>
      <ul v-else class="divide-y divide-gray-200 dark:divide-gray-700 max-h-[360px] overflow-y-auto pr-1">
        <li v-for="item in filteredNotes" :key="item.id" class="py-3.5 first:pt-1 last:pb-1 space-y-1.5">
          <div class="flex flex-wrap items-start justify-between gap-2">
            <div class="space-y-1 min-w-0 flex-1">
              <div class="flex flex-wrap items-center gap-1.5">
                <span class="text-[11px] font-semibold px-2 py-0.5 rounded-full" :class="statusBadgeClass(item.status)">
                  {{ statusLabels[item.status] }}
                </span>
                <span class="text-[11px] px-2 py-0.5 rounded-full bg-gray-100 dark:bg-gray-700 text-gray-700 dark:text-gray-200">
                  {{ kategoriLabels[item.kategori] }} · {{ prioritasLabels[item.prioritas] }}
                </span>
              </div>
              <h4 class="font-semibold text-sm break-words">{{ item.judul }}</h4>
              <p class="text-xs text-gray-600 dark:text-gray-300 whitespace-pre-line break-words">{{ item.isi }}</p>
            </div>
            <div class="flex flex-wrap items-center gap-1">
              <select :value="item.status" :aria-label="`Ubah status ${item.judul}`"
                @change="changeStatus(item, ($event.target as HTMLSelectElement).value as Status)"
                class="rounded-lg border border-gray-200 dark:border-gray-600 bg-white dark:bg-gray-800 text-xs px-2 py-1 cursor-pointer">
                <option value="BARU">Baru</option>
                <option value="DIRENCANAKAN">Direncanakan</option>
                <option value="SELESAI">Selesai</option>
              </select>
              <button type="button" @click="openEdit(item)" class="icon-button w-8 h-8" aria-label="Edit catatan fitur">
                <PencilSquareIcon class="w-4 h-4" />
              </button>
              <button type="button" @click="removeNote(item.id)"
                class="icon-button w-8 h-8 hover:text-red-600 dark:hover:text-red-400" aria-label="Hapus catatan fitur">
                <TrashIcon class="w-4 h-4" />
              </button>
            </div>
          </div>
        </li>
      </ul>
    </div>
  </Modal>
</template>
