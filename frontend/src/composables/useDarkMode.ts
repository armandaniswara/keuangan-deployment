import { ref, watch } from 'vue';

const isDark = ref(localStorage.getItem('theme') === 'dark');

watch(isDark, (dark) => {
  document.documentElement.classList.toggle('dark', dark);
  localStorage.setItem('theme', dark ? 'dark' : 'light');
}, { immediate: true });

export function useDarkMode() {
  return {
    isDark,
    toggle: () => { isDark.value = !isDark.value; },
    setDark: (value: boolean) => { isDark.value = value; },
  };
}
