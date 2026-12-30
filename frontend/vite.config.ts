import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In production the Spring Boot backend serves the built files itself, so there is only one address.
// While developing, this server (port 5175) passes everything that is not a page on to the backend.
const backend = process.env.SSO_BACKEND_URL ?? 'http://localhost:9000'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5175,
    proxy: Object.fromEntries(
      ['/api', '/oauth2', '/connect', '/userinfo', '/.well-known'].map((path) => [path, { target: backend, changeOrigin: false }]),
    ),
  },
})
