import { defineStore } from 'pinia';
import type { User, AuthState } from '@/types';
import { api } from '@/services/api';

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    user: null,
    token: localStorage.getItem('access_token') || null,
    isAuthenticated: !!localStorage.getItem('access_token'),
  }),

  getters: {
    currentUser: (state) => state.user,
    isLoggedIn: (state) => state.isAuthenticated,
  },

  actions: {
    async login(credential: string) {
      const user = await api.login(credential);
      this.user = user;
      this.token = localStorage.getItem('access_token') || null;
      this.isAuthenticated = true;
      return user;
    },

    async logout() {
      await api.logout();
      this.user = null;
      this.token = null;
      this.isAuthenticated = false;
    },

    restoreSession() {
      const userStr = localStorage.getItem('auth_user');
      const token = localStorage.getItem('access_token');
      if (userStr && token) {
        this.user = JSON.parse(userStr);
        this.token = token;
        this.isAuthenticated = true;
      }
    },
  },
});
