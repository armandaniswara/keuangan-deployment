<script setup lang="ts">
import { apiErrorMessage } from '@/services/api';
import { categoryIcon } from './categoryIcons';
import { ref } from 'vue';
import { PencilSquareIcon, TrashIcon, InboxIcon } from '@heroicons/vue/24/outline';
import Modal from '@/components/ui/Modal.vue';
import Button from '@/components/ui/Button.vue';
import type { Transaction } from '@/types';
import { useTransactionStore } from '@/stores/transactions';
import { formatCurrency, formatDate } from '@/utils/format';

defineProps<{ transactions: Transaction[] }>();
const emit = defineEmits<{ edit: [id: number]; delete: [id: number] }>();
const isDeleteModal = ref(false);
const deleteId = ref<number | null>(null);
const store = useTransactionStore();

const handleDelete = (id: number) => {
  deleteId.value = id;
  isDeleteModal.value = true;
};

const confirmDelete = async () => {
  if (deleteId.value !== null) {
    try {
      const id = deleteId.value;
      await store.deleteTransaction(id);
      emit('delete', id);
      isDeleteModal.value = false;
      deleteId.value = null;
    } catch (err) {
      alert(apiErrorMessage(err, 'Gagal menghapus transaksi'));
    }
  }
};

const cancelDelete = () => {
  isDeleteModal.value = false;
  deleteId.value = null;
};

</script>

<template>
  <div class="overflow-x-auto">
    <table class="w-full text-left text-sm">
      <thead class="bg-gray-50 dark:bg-gray-900/40 text-gray-600 dark:text-gray-300 text-xs">
        <tr>
          <th>Transaksi</th>
          <th class="hidden md:table-cell">Tanggal</th>
          <th class="hidden md:table-cell">Kategori</th>
          <th class="hidden lg:table-cell">Jenis</th>
          <th class="text-right">Jumlah</th>
          <th class="text-right">Aksi</th>
        </tr>
      </thead>
      <tbody class="divide-y divide-gray-200 dark:divide-gray-700">
        <tr v-for="tx in transactions" :key="tx.id" class="hover:bg-gray-50 dark:hover:bg-gray-700/30">
          <td>
            <div class="flex items-center gap-1 sm:gap-3">
              <div class="grid place-items-center w-7 h-7 sm:w-9 sm:h-9 rounded-full shrink-0"
                :class="tx.type === 'PEMASUKAN' ? 'bg-primary-100 text-primary-600' : 'bg-gray-100 text-gray-600'">
                <component :is="categoryIcon(store.categories.find(k => k.id === tx.categoryId)?.icon)"
                  class="w-[18px] h-[18px]" stroke-width="2" />
              </div>
              <div class="max-w-[35vw] md:max-w-xs break-words">
                <p class="font-medium">{{ tx.title || tx.category }}</p>
                <p class="md:hidden mt-1 text-xs text-gray-500 dark:text-gray-300">{{ formatDate(tx.date) }} · {{ tx.category }}</p>
              </div>
            </div>
          </td>
          <td class="hidden md:table-cell text-gray-600 dark:text-gray-300">{{ formatDate(tx.date) }}</td>
          <td class="hidden md:table-cell">{{ tx.category }}</td>
          <td class="hidden lg:table-cell">
            <span class="text-xs font-medium px-2.5 py-1 rounded-full"
              :class="tx.type === 'PEMASUKAN' ? 'bg-primary-100 text-primary-700' : 'bg-gray-100 text-gray-600'">
              {{ tx.type === 'PEMASUKAN' ? 'Pemasukan' : 'Pengeluaran' }}
            </span>
          </td>
          <td class="text-right font-semibold tabular-nums max-sm:text-xs"
              :class="tx.type === 'PEMASUKAN' ? 'text-primary-600 dark:text-primary-200' : 'text-gray-700 dark:text-gray-300'">
            {{ tx.type === 'PEMASUKAN' ? '+' : '−' }}{{ formatCurrency(tx.amount) }}
          </td>
          <td>
            <div class="flex justify-end">
              <button @click="emit('edit', tx.id)" class="icon-button w-8 sm:w-10" aria-label="Edit transaksi" title="Edit">
                <PencilSquareIcon class="w-[18px] h-[18px]"/>
              </button>
              <button @click="handleDelete(tx.id)" class="icon-button w-8 sm:w-10 hover:text-red-600 dark:hover:text-red-400"
                aria-label="Hapus transaksi" title="Hapus">
                <TrashIcon class="w-[18px] h-[18px]"/>
              </button>
            </div>
          </td>
        </tr>
        <tr v-if="!transactions.length">
          <td colspan="6" class="text-center text-gray-500 dark:text-gray-400">
            <InboxIcon class="w-8 h-8 mx-auto mt-3 mb-2" />
            <p class="mb-3">Tidak ada transaksi untuk ditampilkan.</p>
          </td>
        </tr>
      </tbody>
    </table>
  </div>

  <!-- Delete Confirmation Modal -->
  <Modal
    v-model="isDeleteModal"
    title="Konfirmasi Hapus"
    size="sm"
    @update:modelValue="cancelDelete"
  >
    <p class="text-gray-700 dark:text-gray-300 mb-4">
      Apakah Anda yakin ingin menghapus transaksi ini? Tindakan ini tidak dapat dibatalkan.
    </p>
    <div class="flex justify-end gap-2">
      <Button variant="secondary" @click="cancelDelete">Batal</Button>
      <Button variant="danger" @click="confirmDelete">Hapus</Button>
    </div>
  </Modal>
</template>

<style scoped>
th, td { @apply px-1.5 sm:px-4 py-3; }
th { @apply font-medium; }
th:first-child, td:first-child { @apply pl-4 sm:pl-6; }
th:last-child, td:last-child { @apply pr-4 sm:pr-6; }
@media(max-width:639px) {
  table,tbody {display:block}
  thead {position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%)}
  tr {display:grid; grid-template-columns:minmax(0,1fr) auto; align-items:center; padding:12px 16px 6px; gap:4px}
  tr td:nth-child(n) {padding:0; min-width:0; overflow-wrap:anywhere}
  td:first-child {grid-column:1/-1}
  td:first-child > div {gap:10px}
  td:first-child > div > div:last-child {max-width:none; min-width:0}
  td:nth-child(5) {text-align:left; font-size:14px; padding-left:0}
  td:last-child button {width:44px; height:44px}
}
</style>
