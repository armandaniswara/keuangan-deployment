import { defineStore } from 'pinia';
import { api } from '@/services/api';
import { readSession } from '@/services/session';

export const useAuthStore = defineStore('auth', {
  state: () => ({ currentUser: readSession() }),
  getters: {
    isLoggedIn: state => state.currentUser !== null,
  },
  actions: {
    async login(credential: string) {
      this.currentUser = await api.login(credential);
    },
    async logout() {
      try {
        await api.logout();
      } finally {
        this.currentUser = null;
        // Drop all in-memory financial data, even if the server is unreachable.
        window.location.replace('/login');
      }
    },
  },
});
