import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react()],
  // Same origin as the page, so the session cookie works and no CORS setup is needed.
  server: { port: 5173, strictPort: true, proxy: { '/api': 'http://localhost:8080' } },
});
