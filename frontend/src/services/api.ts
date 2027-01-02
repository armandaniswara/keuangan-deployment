import { accessKey, clearSession, saveSession } from './session';
import axios, { type AxiosInstance, type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type {
  Kategori,
  Transaction,
  Ringkasan,
  KategoriTotal,
  Bulanan,
  User,
  TransactionFormData,
  AuthResponse,
  ReceiptScanResponse,
} from '@/types';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';
const DESC_SEPARATOR = '\n---\n';

interface BackendTransaction {
  id: number;
  tanggal: string;
  jenis: Transaction['type'];
  kategoriId: number | null;
  kategori: string | null;
  deskripsi: string | null;
  jumlah: number;
}

export function apiErrorMessage(error: unknown, fallback: string): string {
  const message = axios.isAxiosError(error) ? error.response?.data?.message : undefined;
  return typeof message === 'string' && message.trim() ? message : fallback;
}

class ApiService {
  private client: AxiosInstance;

  constructor() {
    this.client = axios.create({
      baseURL: API_BASE_URL,
      timeout: 10000,
      headers: {
        'Content-Type': 'application/json',
      },
    });

    this.setupInterceptors();
  }

  private setupInterceptors() {
    // Request interceptor - add JWT Bearer token
    this.client.interceptors.request.use(
      (config: InternalAxiosRequestConfig) => {
        const token = localStorage.getItem(accessKey);
        if (token && config.headers && !config.url?.startsWith('/auth/google')) {
          config.headers.Authorization = `Bearer ${token}`;
        }
        return config;
      },
      (error: AxiosError) => Promise.reject(error)
    );

    // Response interceptor - handle 401
    this.client.interceptors.response.use(
      (response) => response,
      (error: AxiosError) => {
        const token = localStorage.getItem(accessKey);
        if (error.response?.status === 401 && token && error.config?.headers.Authorization === 'Bearer ' + token) {
          clearSession();
          window.location.replace('/login');
        }
        return Promise.reject(error);
      }
    );
  }

  // Auth
  async googleClient(): Promise<string> {
    return (await this.client.get<{clientId:string}>('/auth/google/config')).data.clientId;
  }

  async login(credential: string): Promise<User> {
    const response = await this.client.post<AuthResponse>('/auth/google', { credential });
    return saveSession(response.data);
  }

  async kita<T>(path = '', method = 'GET', data?: unknown): Promise<T> {
    return (await this.client.request<T>({ url: '/kita' + path, method, data })).data;
  }

  async tabungan<T>(path = '', method = 'GET', data?: unknown, params?: Record<string, unknown>): Promise<T> {
    return (await this.client.request<T>({ url: '/tabungan' + path, method, data, params })).data;
  }

  async anggaran<T>(path = '', method = 'GET', data?: unknown, params?: Record<string, unknown>): Promise<T> {
    return (await this.client.request<T>({ url: '/anggaran' + path, method, data, params })).data;
  }

  async notes<T>(path = '', method = 'GET', data?: unknown, params?: Record<string, unknown>): Promise<T> {
    return (await this.client.request<T>({ url: '/notes' + path, method, data, params })).data;
  }

  async logout(): Promise<void> {
    try {
      await this.client.post('/auth/logout');
    } catch {
      // Logout still clears this browser's session if the request fails.
    } finally {
      clearSession();
    }
  }

  // Transform frontend data to match backend field names (Indonesian)
  private toBackendTransaction(data: TransactionFormData) {
    const title = data.title.trim();
    const extra = data.description?.trim();
    const deskripsi = extra && extra !== title ? `${title}${DESC_SEPARATOR}${extra}` : title;
    return {
      tanggal: data.date,
      jenis: data.type,
      kategoriId: data.categoryId,
      deskripsi,
      jumlah: data.amount
    };
  }

  // Transform backend response to frontend Transaction type
  private fromBackendTransaction(backendTx: BackendTransaction): Transaction {
    const rawDesc = backendTx.deskripsi || '';
    const sepIdx = rawDesc.indexOf(DESC_SEPARATOR);
    return {
      id: backendTx.id,
      title: sepIdx >= 0 ? rawDesc.slice(0, sepIdx) : rawDesc,
      amount: backendTx.jumlah,
      type: backendTx.jenis,
      categoryId: backendTx.kategoriId,
      category: backendTx.kategori ?? '',
      description: sepIdx >= 0 ? rawDesc.slice(sepIdx + DESC_SEPARATOR.length) : '',
      date: backendTx.tanggal
    };
  }

  async scanReceipt(file: File, prompt?: string): Promise<ReceiptScanResponse> {
    const formData = new FormData();
    formData.append('file', file);
    if (prompt && prompt.trim()) {
      formData.append('prompt', prompt.trim());
    }
    const response = await this.client.post<ReceiptScanResponse>('/transaksi/scan-struk', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 30000,
    });
    return response.data;
  }

  // Transactions
  async getCategories(): Promise<Kategori[]> {
    return (await this.client.get<Kategori[]>('/kategori')).data;
  }

  async getTransactions(): Promise<Transaction[]> {
    // Filter the complete user history, including archived categories on older pages.
    const rows: Transaction[] = [];
    for (let page = 0; ; page++) {
      const { data } = await this.client.get<{ content: BackendTransaction[]; totalPages: number }>('/transaksi', {
        params: { page, size: 200 }
      });
      rows.push(...data.content.map(this.fromBackendTransaction));
      if (page + 1 >= data.totalPages || !data.content.length) return rows;
    }
  }

  async getTransaction(id: number): Promise<Transaction> {
    const response = await this.client.get<BackendTransaction>(`/transaksi/${id}`);
    return this.fromBackendTransaction(response.data);
  }

  async createTransaction(data: TransactionFormData): Promise<Transaction> {
    const response = await this.client.post<BackendTransaction>('/transaksi', this.toBackendTransaction(data));
    return this.fromBackendTransaction(response.data);
  }

  async updateTransaction(id: number, data: TransactionFormData): Promise<Transaction> {
    const response = await this.client.put<BackendTransaction>(`/transaksi/${id}`, this.toBackendTransaction(data));
    return this.fromBackendTransaction(response.data);
  }

  async deleteTransaction(id: number): Promise<void> {
    await this.client.delete(`/transaksi/${id}`);
  }

  // Statistics - mapped to backend endpoints
  private monthRange(bulan?: string) {
    const now = new Date();
    const key = bulan || now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0');
    const [year, month] = key.split('-').map(Number);
    return { dari: key + '-01', sampai: key + '-' + new Date(year, month, 0).getDate() };
  }

  async getRingkasan(bulan?: string): Promise<Ringkasan> {
    const params = this.monthRange(bulan);
    const response = await this.client.get<{ totalPemasukan: number; totalPengeluaran: number; saldo: number }>('/transaksi/statistik/total', { params });
    const data = response.data;
    // For totalSaldo, call /statistik/total/semua
    let totalSaldo = data.saldo;
    try {
      const totalResponse = await this.client.get<{ totalPemasukan: number; totalPengeluaran: number; saldo: number }>('/transaksi/statistik/total/semua');
      totalSaldo = totalResponse.data.saldo;
    } catch {
      // fallback
    }
    return {
      pemasukan: data.totalPemasukan,
      pengeluaran: data.totalPengeluaran,
      saldoBulananIni: data.saldo,
      totalSaldo: totalSaldo
    };
  }

  async getKategori(bulan?: string): Promise<KategoriTotal[]> {
    const params = this.monthRange(bulan);
    // Get both pemasukan and pengeluaran kategori
    const [pemasukanRes, pengeluaranRes] = await Promise.all([
      this.client.get<Omit<KategoriTotal, "jenis">[]>('/transaksi/statistik/kategori/pemasukan', { params }),
      this.client.get<Omit<KategoriTotal, "jenis">[]>('/transaksi/statistik/kategori/pengeluaran', { params })
    ]);
    return [
      ...pemasukanRes.data.map(k => ({ ...k, jenis: 'PEMASUKAN' as const })),
      ...pengeluaranRes.data.map(k => ({ ...k, jenis: 'PENGELUARAN' as const })),
    ];
  }

  async getBulanan(jumlah: number = 6): Promise<Bulanan> {
    const response = await this.client.get<{ labels: string[]; pemasukan: number[]; pengeluaran: number[] }>('/transaksi/statistik/bulanan', {
      params: { jumlah }
    });
    return response.data;
  }
}

export const api = new ApiService();
