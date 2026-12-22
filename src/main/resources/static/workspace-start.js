// Hosted pages only. Leave sign-in submissions, APIs, assets and external links alone.
// Do not store page responses, cookies, form fields or reports.
const page = /^\/(?:login|dashboard|new|history|settings|methodology|evaluations\/[\w-]+(?:\/analysis)?)?$/

self.addEventListener('activate', event => event.waitUntil(self.clients.claim()))
self.addEventListener('fetch', event => {
  const request = event.request
  if (request.method !== 'GET' || request.mode !== 'navigate') return
  const url = new URL(request.url)
  if (url.origin !== self.location.origin || !page.test(url.pathname)) return
  event.respondWith(openPage(request))
})

async function openPage(request) {
  try {
    const response = await fetch(request, { signal: AbortSignal.timeout(12000) })
    if (![502, 503, 504].includes(response.status)) return response
  } catch {
    // The gateway can time out before it sends an HTTP response.
  }
  // Keep the waiting page self-contained. Even static assets may be unavailable.
  const nonce = crypto.randomUUID()
  return new Response(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Opening PremiseFold</title>
  <style nonce="${nonce}">
    :root { color-scheme: light dark; font: 16px/1.5 system-ui,sans-serif }
    body { margin:0; background:#f8f9fd; color:#171828; display:grid; min-height:100svh; place-items:center }
    main { width:min(88vw,420px); text-align:center; padding-block:2rem }
    h1 { margin:1.2rem 0 .6rem; font-size:1.65rem; letter-spacing:-.04em }
    p { margin:.5rem 0; color:#505e75 }
    progress { accent-color:#7353ef; height:.55rem; margin-top:1.4rem }
    button { margin-top:1rem; padding:.75rem 1.4rem; font:inherit; font-weight:600;
      background:#6845e9; color:white; border:0; border-radius:.65rem; cursor:pointer }
    @media (prefers-color-scheme: dark) { body { background:#0b0d14; color:#f5f6fc } p { color:#bdc4d4 } }
    @media (prefers-reduced-motion: reduce) { progress { display:none } }
  </style>
</head>
<body>
  <main>
    <svg width="45" height="47" viewBox="0 0 40 42" aria-hidden="true">
      <path fill="#7654fb" d="M3 11.5 21 1l16 9.3-18 10.6z"/>
      <path fill="#a894ff" d="M3 11.5 19 21v19L3 30.5z"/>
      <path fill="#6743ee" d="M3 11.5 19 21v19z"/>
      <path fill="#825fff" d="M21.9 22.4 37 13.5v9.1l-15.1 9z"/>
    </svg>
    <h1>Opening PremiseFold</h1>
    <p role="status">The server may be waking up. Keep this tab open and your page will load automatically.</p>
    <progress aria-label="Waiting for the server"></progress>
    <button hidden>Try again</button>
  </main>
  <script nonce="${nonce}">
    const retry = document.querySelector('button')
    const key = 'premisefold.lastWakeReload'
    function stop() {
      document.querySelector('progress').hidden = true
      document.querySelector('h1').textContent = 'Still waiting for the server'
      document.querySelector('p').textContent = 'Check your connection or try again in a minute.'
      retry.hidden = false
    }
    retry.onclick = () => location.reload()
    async function waitForServer() {
      // A single broken page can fail even when the health check passes.
      // Guard against repeated reloads, including when storage is disabled.
      try {
        if (Date.now() - Number(sessionStorage.getItem(key)) < 120000) return stop()
      } catch { return stop() }
      const deadline = Date.now() + 120000
      while (Date.now() < deadline) {
        try {
          const response = await fetch('/api/v1/health', {
            cache: 'no-store', credentials: 'omit', redirect: 'error',
            headers: { Accept: 'application/json' }, signal: AbortSignal.timeout(12000)
          })
          const data = response.ok && await response.json()
          if (data.application === 'PremiseFold' && data.status === 'UP') {
            sessionStorage.setItem(key, String(Date.now()))
            location.reload()
            return
          }
        } catch { /* A sleeping service may return an HTML page or time out. */ }
        await new Promise(resolve => setTimeout(resolve, 4000))
      }
      stop()
    }
    waitForServer()
  </script>
</body>
</html>`, {
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'Referrer-Policy': 'no-referrer',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': `default-src 'none'; style-src 'nonce-${nonce}'; script-src 'nonce-${nonce}'; connect-src 'self'; form-action 'none'; frame-ancestors 'none'; base-uri 'none'`,
    },
  })
}
