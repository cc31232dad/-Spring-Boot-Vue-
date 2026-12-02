import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const target = process.env.AGROMALL_PROXY_TARGET || 'http://localhost:8080'

export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      '/api': {
        target,
        changeOrigin: true
      },
      '/uploads': {
        target,
        changeOrigin: true
      }
    }
  }
})
