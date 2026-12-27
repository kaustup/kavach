import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Another Supabase project can be named when building. Only these two are ever written into the pages.
const names = ['SUPABASE_URL', 'SUPABASE_PUBLISHABLE_KEY'];

export default defineConfig({
  plugins: [react()],
  define: Object.fromEntries(names.map((name) => [`process.env.${name}`, JSON.stringify(process.env[name] ?? '')])),
});
