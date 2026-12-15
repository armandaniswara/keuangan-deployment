<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { api } from '@/services/api';
import Brand from '@/components/ui/Brand.vue';
import ThemeToggle from '@/components/ui/ThemeToggle.vue';
import CardArtwork from '@/components/ui/CardArtwork.vue';

const router = useRouter();
const auth = useAuthStore();
const button = ref<HTMLDivElement>();
const message = ref('Menyiapkan login Google…');
type GoogleAccounts = {
  initialize(options:{client_id:string;callback:(result:{credential:string})=>void}):void;
  renderButton(element:HTMLElement,options:Record<string,unknown>):void;
};
const accounts = () => (window as Window & {google?:{accounts:{id:GoogleAccounts}}}).google?.accounts.id;

async function signIn(result:{credential:string}) {
  message.value='Memeriksa akun…';
  try {
    await auth.login(result.credential);
    await router.replace('/');
  } catch {
    message.value='Tidak bisa masuk. Gunakan salah satu dari dua akun Google yang terdaftar.';
  }
}

onMounted(async()=>{
  try {
    const id=await api.googleClient();
    if (!id) {
      message.value='Login Google belum aktif. Pemilik aplikasi perlu menambahkan Client ID Google.';
      return;
    }
    if(!accounts()) await new Promise<void>((resolve,reject)=>{
      const script=document.createElement('script');
      script.src='https://accounts.google.com/gsi/client';
      script.onload=()=>resolve();
      script.onerror=reject;
      document.head.appendChild(script);
    });
    const google=accounts();
    if(!google || !button.value) throw Error();
    google.initialize({client_id:id,callback:signIn});
    google.renderButton(button.value,{theme:'outline',size:'large',shape:'pill',locale:'id',width:Math.min(360,button.value.clientWidth)});
    message.value='';
  } catch {
    message.value='Login Google belum tersedia. Coba muat ulang halaman.';
  }
});
</script>
<template>
  <main class="auth-layout bg-white dark:bg-gray-900">
    <section class="showcase">
      <Brand class="relative z-10 [&>svg]:bg-white [&>svg]:text-primary-600 [&>svg]:rounded-xl" />
      <div class="intro">
        <h1>Dua hati,<br/><span class="text-primary-200">satu tujuan.</span></h1>
        <p class="mt-5 text-primary-100 leading-relaxed max-w-sm">
          Dari kencan sederhana hingga rumah impian, kita rencanakan bersama.
        </p>
      </div>
      <svg viewBox="0 0 680 500" class="waves" preserveAspectRatio="none" aria-hidden="true">
        <path v-for="n in 38" :key="n" fill="none" stroke="currentColor"
          :d="'M-20 ' + (105 + n*11) + ' C 250 ' + (120+n*14) + ', 385 ' + (570-n*7) + ', 710 ' + (n*8-26)" />
      </svg>
      <CardArtwork class="artwork" />
    </section>

    <section class="relative flex flex-col items-center justify-center px-6 py-20 sm:px-10">
      <ThemeToggle class="absolute right-4 sm:right-6 top-4 sm:top-6 border border-gray-200 dark:border-gray-700" />
      <div class="w-full max-w-[390px]">
        <h2 class="font-semibold text-[32px] tracking-tight">Selamat datang</h2>
        <p class="mt-3 text-gray-600 dark:text-gray-300">Ruang pribadi untuk kalian berdua. Masuk dengan akun Google yang terdaftar.</p>
        <div ref="button" class="mt-8 flex justify-center"></div>
        <p v-if="message" role="status" class="text-sm rounded-xl p-4 bg-primary-50 dark:bg-gray-800">{{ message }}</p>
      </div>
    </section>
  </main>
</template><style scoped>
.auth-layout {
  display: grid;
  min-height: 100dvh;
  padding: 18px;
  grid-template-columns: 49% 1fr;
}
.showcase {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  overflow: hidden;
  border-radius: 24px;
  padding: clamp(32px, 4vw, 76px);
  color: white;
  background: radial-gradient(ellipse at 80% 85%, #657da0, transparent 68%), #405881;
}
.intro { margin-block: auto 0; padding-top: 3rem; }
.intro h1 {
  font-size: clamp(2.2rem, min(4vw, 6.6vh), 4.6rem);
  line-height: 1.1;
  letter-spacing: -.05em;
  font-weight: 600;
}
.artwork {
  position: relative;
  width: 112%;
  max-height: 46vh;
  margin: auto -6% -5%;
}
.waves { position: absolute; z-index: -1; bottom: 0; left: 0; width: 100%; height: 56%; opacity: .18; }
@media (max-width: 849px) {
  .auth-layout { padding: 12px; grid-template-columns: minmax(0, 1fr); grid-template-rows: auto 1fr; }
  .showcase { padding: 18px; border-radius: 18px; background:linear-gradient(125deg,#bf3879,#922350); }
  .intro, .artwork { display: none; }
  .auth-layout > section:last-child { padding-inline: 12px; padding-block: 70px 56px; }
  .waves { left: 40%; height: 115%; }
}
@media (max-width: 359px) {
  .auth-layout > section { padding-inline: 14px; }
  .auth-layout h2 { font-size: 28px; }
}
</style>
