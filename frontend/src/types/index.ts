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

export interface AuthState {
  user: User | null;
  token: string | null;
  isAuthenticated: boolean;
}

export interface ApiResponse<T> {
  data: T;
  message?: string;
}
