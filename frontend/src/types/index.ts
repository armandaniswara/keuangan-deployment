export type Jenis = 'PEMASUKAN' | 'PENGELUARAN';

export interface Kategori {
  id: number;
  nama: string;
  jenis: Jenis;
  icon: string;
  warna: string;
  aktif: boolean;
}

export interface User {
  id: number;
  username: string;
}

export interface Transaction {
  id: number;
  title: string;
  amount: number;
  type: 'PEMASUKAN' | 'PENGELUARAN';
  categoryId: number | null;
  category: string;
  description?: string;
  date: string;
}

export interface TransactionFormData {
  title: string;
  amount: number;
  type: 'PEMASUKAN' | 'PENGELUARAN';
  categoryId: number | null;
  category: string;
  description?: string;
  date: string;
  autoSplit?: boolean;
}

export interface AllocationRule {
  id?: number;
  lingkup?: 'PRIBADI' | 'KITA';
  namaKantong: string;
  peran: 'TABUNGAN' | 'KEBUTUHAN' | 'KEINGINAN' | 'LAINNYA';
  mode: 'PERSEN' | 'TETAP';
  nilai: number;
  targetTabunganId?: number | null;
  aktif: boolean;
}

export interface BudgetSummary {
  lingkup: 'PRIBADI' | 'KITA';
  bulan: string;
  waspadaPct: number;
  kritisPct: number;
  plafonManualIdr: number | null;
  totalPemasukanBulanIni: number;
  totalPengeluaranBulanIni: number;
  totalPlafonIdr: number;
  pemakaianPct: number;
  status: 'AMAN' | 'WASPADA' | 'KRITIS';
  warna: 'GREEN' | 'AMBER' | 'RED';
  rules: AllocationRule[];
}

export interface Ringkasan {
  pemasukan: number;
  pengeluaran: number;
  saldoBulananIni: number;
  totalSaldo: number;
}

export interface KategoriTotal {
  jenis: Jenis;
  kategori: string;
  total: number;
}

export interface Bulanan {
  labels: string[];
  pemasukan: number[];
  pengeluaran: number[];
}

export interface AuthResponse {
  token: string;
  refreshToken: string;
  type: string;
  id: number;
  username: string;
}
