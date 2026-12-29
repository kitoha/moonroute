import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { apiServer } from './plugins/apiServer.ts'
import { linkPreview } from './plugins/linkPreview.ts'
import { operatorNotice } from './plugins/operatorNotice.ts'
import { sampleApi } from './plugins/sampleApi.ts'
import { tossScreen } from './plugins/tossScreen.ts'

const backendUrl = 'http://localhost:8080'

export default defineConfig(({ mode }) => {
  const environment = loadEnv(mode, import.meta.dirname, [
    'VITE_',
    'SITE_',
    'VERCEL_ENV',
    'SAMPLE_API',
  ])
  return {
    cacheDir: mode === 'toss' ? 'node_modules/.vite-toss' : 'node_modules/.vite',
    plugins: [
      react(),
      tailwindcss(),
      tossScreen(mode),
      linkPreview(environment.SITE_URL),
      operatorNotice(environment),
      apiServer(environment),
      sampleApi(environment.SAMPLE_API === 'true'),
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
  }
})
