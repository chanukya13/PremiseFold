import { expect, test } from '@playwright/test'
import { readFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { once } from 'node:events'

// A separate loopback origin makes real service worker navigations testable
// without sleeping the live service or sending a request to a real database.
test('a returning browser recovers once from a gateway outage and never retries writes', async ({ page }) => {
  const resources = '../src/main/resources/'
  const login = readFileSync(resources + 'hosted/login.html', 'utf8')
  const worker = readFileSync(resources + 'static/workspace-start.js')
  const signin = readFileSync(resources + 'static/signin.js')
  let healthChecks = 0
  let historyVisits = 0
  let writes = 0
  let ready = false
  const server = createServer((req, res) => {
    const reply = (status: number, body: string | Buffer, type = 'text/html') =>
      res.writeHead(status, { 'Content-Type': type, 'Cache-Control': 'no-store' }).end(body)
    if (req.method === 'POST') {
      writes++
      return reply(502, 'Failed write')
    }
    switch (req.url) {
      case '/workspace-start.js': return reply(200, worker, 'application/javascript')
      case '/signin.js': return reply(200, signin, 'application/javascript')
      case '/login': return reply(200, login)
      case '/api/v1/health':
        healthChecks++
        return ready ? reply(200, '{"status":"UP","application":"PremiseFold"}', 'application/json')
          : reply(503, 'Application loading')
      case '/history?page=2':
        historyVisits++
        if (!ready) return reply(502, 'Bad Gateway')
        res.writeHead(303, { Location: '/login' }).end()
        return
      case '/dashboard': return reply(504, 'Gateway Timeout')
      case '/api/v1/validation/history': return reply(503, 'Unavailable')
      default: return reply(404, 'Missing')
    }
  })
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  try {
    const address = server.address()
    if (!address || typeof address === 'string') throw Error('Missing port')
    const origin = 'http://127.0.0.1:' + address.port
    await page.goto(origin + '/login')
    await page.waitForFunction(() => !!navigator.serviceWorker.controller)
    await page.goto(origin + '/history?page=2')
    await expect(page.getByRole('heading')).toHaveText('Opening PremiseFold')
    await expect.poll(() => healthChecks).toBeGreaterThan(0)
    ready = true
    await expect(page).toHaveURL(origin + '/login', { timeout: 10000 })
    await expect(page.getByLabel('Workspace password')).toBeVisible()
    expect(historyVisits).toBe(2)
    // A broken page while the health route is up must not cause an endless reload.
    await page.goto(origin + '/dashboard')
    await expect(page.getByRole('button', { name: 'Try again' })).toBeVisible()
    await page.goto(origin + '/login')
    await expect(page.getByLabel('Workspace password')).toBeVisible()
    expect(await page.evaluate(async () => (await fetch('/api/v1/validation/history')).status)).toBe(503)
    expect(await page.evaluate(async () => (await fetch('/api/v1/validation/evaluate', { method: 'POST' })).status)).toBe(502)
    await page.evaluate(() => (document.querySelector('form') as HTMLFormElement).submit())
    await expect(page.locator('body')).toHaveText('Failed write')
    expect(writes).toBe(2)
    expect(await page.evaluate(() => caches.keys())).toEqual([])
  } finally {
    server.close()
    server.closeAllConnections()
  }
})
