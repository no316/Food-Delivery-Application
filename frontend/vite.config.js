import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // One .env file in the repository root serves both the frontend and the backend.
  const envDir = '..'
  const env = loadEnv(mode, envDir, '')

  return {
    plugins: [react()],
    envDir,
    server: {
      // The backend only accepts logins from http://localhost:5173, so stop with a
      // clear error instead of silently moving to another port when 5173 is busy.
      port: 5173,
      strictPort: true,
      proxy: {
        '/api': 'http://127.0.0.1:8080',
      },
    },
    define: {
      'import.meta.env.VITE_GOOGLE_MAPS_API_KEY': JSON.stringify(
        env.VITE_GOOGLE_MAPS_API_KEY || env.GOOGLE_MAPS_API_KEY || ''
      ),
    },
    test: {
      env: {
        VITE_GOOGLE_MAPS_API_KEY: '',
      },
    },
  }
})
