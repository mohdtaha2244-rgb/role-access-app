import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  // While developing, React runs on port 5173 and sends API calls to the Java backend on 8080
  server: { proxy: { '/api': 'http://localhost:8080' } },
})
