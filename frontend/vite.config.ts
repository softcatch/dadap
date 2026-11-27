/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  test: { environment: 'jsdom', globals: true, restoreMocks: true, setupFiles: './src/test-setup.ts' },
  server: { proxy: { '/api': process.env.API_URL ?? 'http://localhost:8080' } },
})
