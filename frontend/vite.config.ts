import { defineConfig, loadEnv, type ProxyOptions } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const { API_PORT = '8081' } = loadEnv(mode, process.cwd(), 'API_')
  if (!/^[1-9]\d{0,4}$/.test(API_PORT) || Number(API_PORT) > 65535)
    throw new Error('Check API_PORT in frontend/.env')
  const host = '127.0.0.1'
  const apiProxy: ProxyOptions = {
    target: 'http://127.0.0.1:' + API_PORT,
    changeOrigin: true,
    configure(proxy) {
      // Vite otherwise sends an empty 502. Keep Spring's own error responses intact.
      proxy.on('error', (error, _request, response) => {
        if (!('writeHead' in response) || response.headersSent || response.writableEnded) return
        const message =
          'code' in error && error.code === 'ECONNREFUSED'
            ? `Cannot reach Spring Boot on port ${API_PORT}. Check that the backend has started on this port.`
            : `The connection to the backend on port ${API_PORT} was interrupted.`
        response
          .writeHead(502, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' })
          .end(JSON.stringify({ status: 502, error: 'Bad Gateway', message, fieldErrors: {} }))
      })
    },
  }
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
    proxy: { '^/api/v1/': apiProxy },
  })
  return {
    plugins: [react(), tailwindcss()],
    server: privateServer(5173),
    preview: privateServer(4173),
  }
})
