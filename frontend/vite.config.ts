import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { linkPreview } from './plugins/linkPreview.ts'
import { operatorNotice } from './plugins/operatorNotice.ts'

const backendUrl = 'http://localhost:8080'

export default defineConfig(({ mode }) => ({
  plugins: [
    react(),
    tailwindcss(),
    linkPreview(loadEnv(mode, import.meta.dirname, 'SITE_').SITE_URL),
    operatorNotice(loadEnv(mode, import.meta.dirname, ['VITE_', 'VERCEL_ENV'])),
  ],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': backendUrl,
      '/actuator': backendUrl,
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    unstubGlobals: true,
  },
}))
