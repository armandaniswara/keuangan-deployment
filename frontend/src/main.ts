import { createApp } from 'vue';
import { createPinia } from 'pinia';
import router from './router';
import App from './App.vue';
import './style.css';
import { accessKey } from '@/services/session';

// Discard the previous account's stores when another tab switches accounts.
window.addEventListener('storage', event => {
  if (event.storageArea === localStorage && (event.key === accessKey || event.key === null)) {
    window.location.reload();
  }
});

const app = createApp(App);

app.use(createPinia());
app.use(router);

app.mount('#app');