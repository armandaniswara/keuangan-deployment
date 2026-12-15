import axios, { type AxiosInstance, type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type { Kategori, Transaction, Ringkasan, KategoriTotal, Bulanan, User, TransactionFormData, AuthResponse } from '@/types';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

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
        const token = localStorage.getItem('access_token');
        if (token && config.headers && config.url !== '/auth/refresh' && !config.url?.startsWith('/auth/google')) {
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
        if (error.response?.status === 401 && !error.config?.url?.startsWith('/auth/google')) {
          localStorage.removeItem('access_token');
          localStorage.removeItem('refresh_token');
          localStorage.removeItem('auth_user');
          window.location.href = '/login';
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
    const { token, refreshToken, id, username: userName } = response.data;
    localStorage.setItem('access_token', token);
    localStorage.setItem('refresh_token', refreshToken);
    localStorage.setItem('auth_user', JSON.stringify({ id, username: userName }));
    return { id, username: userName };
  }

  async kita<T>(path = '', method = 'GET', data?: unknown): Promise<T> {
    return (await this.client.request<T>({ url: '/kita' + path, method, data })).data;
  }

  async logout(): Promise<void> {
    try {
      await this.client.post('/auth/logout');
    } finally {
      localStorage.removeItem('access_token');
      localStorage.removeItem('refresh_token');
      localStorage.removeItem('auth_user');
    }
  }

  async refreshToken(): Promise<string | null> {
    const refreshToken = localStorage.getItem('refresh_token');
    if (!refreshToken) return null;
    try {
      const response = await this.client.post<AuthResponse>('/auth/refresh', null, { headers: { Authorization: `Bearer ${refreshToken}` } });
      const { token, refreshToken: newRefreshToken } = response.data;
      localStorage.setItem('access_token', token);
      localStorage.setItem('refresh_token', newRefreshToken);
      return token;
    } catch {
      localStorage.removeItem('access_token');
      localStorage.removeItem('refresh_token');
      localStorage.removeItem('auth_user');
      return null;
    }
  }

  getCurrentUser(): User | null {
    const userStr = localStorage.getItem('auth_user');
    if (userStr) {
      return JSON.parse(userStr);
    }
    return null;
  }

  isAuthenticated(): boolean {
    return !!localStorage.getItem('access_token');
  }

  getAccessToken(): string | null {
    return localStorage.getItem('access_token');
  }

  // Transform frontend data to match backend field names (Indonesian)
  private toBackendTransaction(data: TransactionFormData) {
    return {
      tanggal: data.date,
      jenis: data.type,
      kategoriId: data.categoryId,
      deskripsi: data.title,
      jumlah: data.amount
    };
  }

  // Transform backend response to frontend Transaction type
  private fromBackendTransaction(backendTx: any): Transaction {
    return {
      id: backendTx.id,
      title: backendTx.deskripsi || '',
      amount: backendTx.jumlah,
      type: backendTx.jenis,
      categoryId: backendTx.kategoriId,
      category: backendTx.kategori,
      description: backendTx.deskripsi || '',
      date: backendTx.tanggal
    };
  }

  // Transactions
  async getCategories(): Promise<Kategori[]> {
    return (await this.client.get<Kategori[]>('/kategori')).data;
  }

  async getTransactions(): Promise<Transaction[]> {
    // Filter the complete user history, including archived categories on older pages.
    const rows: Transaction[] = [];
    for (let page = 0; ; page++) {
      const { data } = await this.client.get<{ content: any[]; totalPages: number }>('/transaksi', {
        params: { page, size: 200 }
      });
      rows.push(...data.content.map(this.fromBackendTransaction));
      if (page + 1 >= data.totalPages || !data.content.length) return rows;
    }
  }

  async getTransaction(id: number): Promise<Transaction> {
    const response = await this.client.get<any>(`/transaksi/${id}`);
    return this.fromBackendTransaction(response.data);
  }

  async createTransaction(data: TransactionFormData): Promise<Transaction> {
    const response = await this.client.post<any>('/transaksi', this.toBackendTransaction(data));
    return this.fromBackendTransaction(response.data);
  }

  async updateTransaction(id: number, data: TransactionFormData): Promise<Transaction> {
    const response = await this.client.put<any>(`/transaksi/${id}`, this.toBackendTransaction(data));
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

  // Health check
  async healthCheck(): Promise<boolean> {
    try {
      await this.client.get('/actuator/health', { baseURL: API_BASE_URL.replace('/api/v1', '') });
      return true;
    } catch {
      return false;
    }
  }
}

export const api = new ApiService();
