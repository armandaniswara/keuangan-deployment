import { defineStore } from 'pinia';
import type { Kategori, Transaction, TransactionFormData, Ringkasan, KategoriTotal, Bulanan } from '@/types';
import { api, apiErrorMessage } from '@/services/api';

export const useTransactionStore = defineStore('transactions', {
  state: () => ({
    categories: [] as Kategori[],
    transactions: [] as Transaction[],
    ringkasan: null as Ringkasan | null,
    kategori: [] as KategoriTotal[],
    bulanan: null as Bulanan | null,
    loading: false,
    error: null as string | null,
  }),

  getters: {
    historyCategories(state): Kategori[] {
      const byId = new Map(state.categories.map(k => [k.id, k]));
      for (const tx of state.transactions) {
        if (tx.categoryId && !byId.has(tx.categoryId)) {
          byId.set(tx.categoryId, {
            id: tx.categoryId, nama: tx.category, jenis: tx.type,
            aktif: false, icon: 'tag', warna: '#68758B',
          });
        }
      }
      return [...byId.values()];
    },
    totalTransactions: (state) => state.transactions.length,
    totalIncome: (state) =>
      state.transactions.reduce((sum, t) => (t.type === 'PEMASUKAN' ? sum + t.amount : sum), 0),
    totalExpense: (state) =>
      state.transactions.reduce((sum, t) => (t.type === 'PENGELUARAN' ? sum + t.amount : sum), 0),
    balance: (state) =>
      state.transactions.reduce(
        (sum, t) => (t.type === 'PEMASUKAN' ? sum + t.amount : sum - t.amount),
        0
      ),
    transactionsByType: (state) => (type: 'PEMASUKAN' | 'PENGELUARAN') =>
      state.transactions.filter((t) => t.type === type),
  },

  actions: {
    async fetchCategories() {
      this.categories = await api.getCategories();
    },
    async fetchTransactions() {
      this.loading = true;
      this.error = null;
      try {
        this.transactions = await api.getTransactions();
      } catch (err) {
        this.error = apiErrorMessage(err, 'Gagal memuat transaksi');
        throw err;
      } finally {
        this.loading = false;
      }
    },

    async fetchTransaction(id: number): Promise<Transaction> {
      return await api.getTransaction(id);
    },

    async createTransaction(data: TransactionFormData): Promise<Transaction> {
      const transaction = await api.createTransaction(data);
      this.transactions.unshift(transaction);
      return transaction;
    },

    async updateTransaction(id: number, data: TransactionFormData): Promise<Transaction> {
      const transaction = await api.updateTransaction(id, data);
      const index = this.transactions.findIndex((t) => t.id === id);
      if (index !== -1) {
        this.transactions[index] = transaction;
      }
      return transaction;
    },

    async deleteTransaction(id: number): Promise<void> {
      await api.deleteTransaction(id);
      // 1. Hapus transaksi dari array lokal
      this.transactions = this.transactions.filter((t) => t.id !== id);


    },

    async fetchRingkasan(bulan?: string) {
      this.ringkasan = await api.getRingkasan(bulan);
    },

    async fetchKategori(bulan?: string) {
      this.kategori = await api.getKategori(bulan);
    },

    async fetchBulanan(jumlah: number = 6) {
      this.bulanan = await api.getBulanan(jumlah);
    },

    async fetchStats(bulan?: string) {
      await Promise.all([this.fetchRingkasan(bulan), this.fetchKategori(bulan), this.fetchBulanan()]);
    },

    clearError() {
      this.error = null;
    },
  },
});
