import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const { API_PORT = '8081' } = loadEnv(mode, process.cwd(), 'API_')
  if (!/^[1-9]\d{0,4}$/.test(API_PORT) || Number(API_PORT) > 65535)
    throw new Error('Check API_PORT in frontend/.env')
  const host = '127.0.0.1'
  const { CODESPACE_NAME, GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN } = process.env
  const privateServer = (port: number) => ({
    host,
    port,
    strictPort: true,
    cors: false as const,
    allowedHosts: CODESPACE_NAME
      ? [
          CODESPACE_NAME +
            '-' +
            port +
            '.' +
            (GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN || 'app.github.dev'),
        ]
      : [],
    proxy: { '^/api/v1/': { target: 'http://127.0.0.1:' + API_PORT, changeOrigin: true } },
  })
  return {
    plugins: [react(), tailwindcss()],
    server: privateServer(5173),
    preview: privateServer(4173),
  }
})
