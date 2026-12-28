import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import { resolveUiCloudEnv } from './loadCloudConfig.mjs'

export default defineConfig(({ mode }) => {
  const viteEnv = loadEnv(mode, '.', 'VITE_')
  const { apiBaseUrl, googleClientId } = resolveUiCloudEnv(viteEnv)

  return {
    plugins: [react()],
    define: {
      ...(apiBaseUrl ? { 'import.meta.env.VITE_API_BASE_URL': JSON.stringify(apiBaseUrl) } : {}),
      ...(googleClientId ? { 'import.meta.env.VITE_GOOGLE_CLIENT_ID': JSON.stringify(googleClientId) } : {}),
    },
  }
})
