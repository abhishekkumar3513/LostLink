import { defineConfig } from 'vite'
import tailwind from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'

const target = process.env.API_ORIGIN || 'http://localhost:8080'
export default defineConfig({
  plugins: [react(), tailwind()],
  server: { proxy: { '/ws': { target, ws:true }, '^/(api/|swagger-ui|v3/api-docs)': target } }
})
