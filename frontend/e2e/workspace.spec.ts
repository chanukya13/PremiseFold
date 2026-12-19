import { test, expect, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
import { randomUUID } from 'node:crypto'
import type { Submission } from '../src/api/contracts'

const fixture = (name: string) =>
  JSON.parse(readFileSync('../src/test/resources/' + name + '.json', 'utf8'))
const input: Submission = fixture('mediqueue')
const base = '/api/v1/validation'
const records = new Set<string>()
const report = fixture('ai/mock-mediqueue-report')
const overflow = async (page: Page) =>
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth - innerWidth),
  ).toBeLessThanOrEqual(1)
const shot = async (page: Page, name: string) => {
  if (process.env.PF_SHOTS) await page.screenshot({ path: process.env.PF_SHOTS + '/' + name + '.png' })
}
test.beforeAll(async () => {
  if (process.env.PF_E2E !== '1')
    throw Error(
      'Set PF_E2E=1 only with a disposable development database. This suite writes test records.',
    )
})
test.beforeEach(async ({ page }) => {
  // Never forward a generation request, even if a local developer has a key set.
  await page.route('**/ai-analysis', (route) =>
    route.request().method() === 'GET'
      ? route.continue()
      : route.fulfill({ status: 503, json: { message: 'AI generation is disabled.', fieldErrors: {} } }),
  )
})
test.afterEach(async ({ request }) => {
  for (const id of records) {
    const deleted = await request.delete(base + '/' + id)
    expect([204, 404]).toContain(deleted.status())
    records.delete(id)
  }
})
test('sample and methodology use the Java example without growing history', async ({
  page,
  request,
}) => {
  const count = async () =>
    (await (await request.get(base + '/history?page=0&size=1')).json()).totalElements
  const start = await count()
  await page.goto('/')
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  await expect(page.locator('.recharts-radar-dot')).toHaveCount(8)
  await overflow(page)
  await shot(page, 'landing')
  await page.getByRole('link', { name: 'Explore methodology' }).click()
  await expect(page.locator('.factor-grid article')).toHaveCount(8)
  await expect(page.locator('tbody tr')).toHaveCount(8)
  await expect(page.getByText(/75 points/)).toBeVisible()
  expect(await count()).toBe(start)
})
test('the landing page and saved history recover from brief outages without another click', async ({ page }) => {
  let exampleReads = 0
  let historyReads = 0
  const writes: string[] = []
  page.on('request', (r) => {
    if (r.method() !== 'GET' && r.url().includes('/api/v1/')) writes.push(r.method())
  })
  await page.route('**/validation/example', (route) =>
    ++exampleReads === 1 ? route.fulfill({ status: 502 }) : route.continue(),
  )
  await page.route('**/validation/history?*', (route) =>
    ++historyReads === 1
      ? route.fulfill({ status: 503, json: { message: 'Storage is temporarily unavailable.' } })
      : route.continue(),
  )
  await page.goto('/')
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  await page.goto('/history')
  await expect(page.getByRole('button', { name: 'Refresh' })).toBeEnabled()
  await expect(page.getByRole('alert')).toHaveCount(0)
  expect(exampleReads).toBeGreaterThanOrEqual(2)
  expect(historyReads).toBeGreaterThanOrEqual(2)
  expect(writes).toEqual([])
})
test('three steps save once, survive refresh, keep score on AI failure and delete after consent', async ({
  page,
}) => {
  let aiPosts = 0,
    saves = 0
  page.on('request', (req) => {
    if (req.method() !== 'POST') return
    if (req.url().endsWith('/ai-analysis')) aiPosts++
    if (req.url().endsWith('/evaluate')) saves++
  })
  const name = 'MediQueue · ' + randomUUID().slice(0, 6)
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto('/dashboard')
  await expect(page.getByText('API online')).toBeVisible()
  await page.getByRole('link', { name: 'Start a validation' }).click()
  const next = page.getByRole('button', { name: 'Continue to ratings' })
  await next.click()
  await expect(page.getByRole('alert')).toHaveCount(7)
  for (const [key, value] of Object.entries({ ...input, startupName: name }))
    if (typeof value === 'string') await page.locator('#' + key).fill(value)
  await overflow(page)
  await shot(page, 'new')
  await next.click()
  await expect(page.getByText('0 of 8 rated')).toBeVisible()
  await overflow(page)
  await shot(page, 'questions')
  const review = page.getByRole('button', { name: 'Review validation' })
  await review.click()
  await expect(page.getByRole('alert')).toHaveCount(8)
  const rate = async (key: string, num: number) =>
    page
      .locator('label')
      .filter({ has: page.locator('input[name="ratings.' + key + '"][value="' + num + '"]') })
      .click()
  await rate('problemSeverity', 0)
  await expect(page.getByText('1 of 8 rated')).toBeVisible()
  for (const [key, rating] of Object.entries(input.ratings)) await rate(key, rating)
  await review.click()
  await expect(page.getByText(name)).toBeVisible()
  await page.getByRole('button', { name: 'Edit information' }).click()
  await expect(page.locator('#startupName')).toHaveValue(name)
  await next.click()
  await expect(page.getByText('8 of 8 rated')).toBeVisible()
  await review.click()
  const saved = page.waitForResponse((r) => r.url().endsWith('/evaluate'))
  await page.getByRole('button', { name: 'Submit validation' }).dblclick()
  const result = await (await saved).json()
  expect(result.id).toBeTruthy()
  records.add(result.id)
  await expect(page).toHaveURL(new RegExp('/evaluations/' + result.id + '$'))
  await page.reload()
  await expect(page.getByRole('heading', { name: result.classification })).toBeVisible()
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  await expect(page.locator('tbody tr')).toHaveCount(8)
  expect(saves).toBe(1)
  const generate = page.getByRole('button', { name: 'Generate AI analysis' })
  await expect(generate).toBeEnabled()
  await page.waitForSelector('.recharts-radar-dot')
  await overflow(page)
  await shot(page, 'result')
  await generate.click()
  await page.getByRole('button', { name: 'Cancel' }).click()
  expect(aiPosts).toBe(0)
  await generate.click()
  await page.getByRole('button', { name: 'Send to Gemini' }).click()
  await expect(page.getByText('AI generation is disabled.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Retry AI analysis' })).toBeEnabled()
  expect(aiPosts).toBe(1)
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  await page.goto('/history')
  await page.getByRole('button', { name: 'Refresh' }).click()
  await overflow(page)
  await page.getByRole('link', { name: 'View report for ' + name }).click()
  await expect(page.getByRole('heading', { name })).toBeVisible()
  await page.goto('/history')
  const del = page.getByRole('button', { name: 'Delete ' + name })
  await del.click()
  await page.getByRole('button', { name: 'Cancel' }).click()
  await del.click()
  await page.getByRole('button', { name: 'Delete permanently' }).click()
  await expect(page.getByText('Evaluation deleted.')).toBeVisible()
  await expect(del).toHaveCount(0)
  expect((await page.request.get(base + '/' + result.id)).status()).toBe(404)
  records.delete(result.id)
  expect(aiPosts).toBe(1)
})
test('pagination reads PostgreSQL records and refreshes the overview', async ({ request, page }) => {
  for (let i = 0; i < 7; i++) {
    const response = await request.post(base + '/evaluate', {
      data: { ...input, startupName: 'Clinic pilot ' + i },
    })
    expect(response.ok()).toBeTruthy()
    records.add((await response.json()).id)
  }
  await page.goto('/dashboard')
  await expect(page.locator('.history-item')).toHaveCount(4)
  await shot(page, 'overview')
  await page.getByRole('link', { name: 'View history' }).click()
  await expect(page.locator('.history-item')).toHaveCount(6)
  await page.getByRole('button', { name: 'Next page' }).click()
  await expect(page.getByText('Clinic pilot 0')).toBeVisible()
  await expect(page).toHaveURL(/\/history\?page=2$/)
  const refreshed = await page.reload()
  expect(refreshed?.status()).toBe(200)
  await expect(page.getByRole('heading', { name: 'Validation history' })).toBeVisible()
  await expect(page.getByText('Clinic pilot 0')).toBeVisible()
  await page.getByRole('button', { name: 'Previous page' }).click()
  await expect(page.getByText('Clinic pilot 6')).toBeVisible()
})
test('mobile navigation, local theme, analysis fixture on GET only and no regeneration', async ({
  request,
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const result = await (await request.post(base + '/evaluate', { data: input })).json()
  expect(result.id).toBeTruthy()
  records.add(result.id)
  let posts = 0
  await page.route('**/ai-analysis', (route) => {
    if (route.request().method() !== 'GET') {
      posts++
      return route.abort()
    }
    return route.fulfill({
      json: {
        evaluationId: result.id,
        attemptId: randomUUID(),
        status: 'COMPLETED',
        provider: 'TEST',
        modelName: 'Fixture',
        promptVersion: 'test',
        schemaVersion: 'test',
        createdAt: result.createdAt,
        report,
      },
    })
  })
  await page.goto('/')
  await page.waitForSelector('.recharts-radar-dot')
  await overflow(page)
  await shot(page, 'mobile')
  await page.getByRole('button', { name: 'Toggle menu' }).click()
  await page.getByRole('navigation').getByText('Dashboard').click()
  await page.getByRole('button', { name: 'Open navigation' }).click()
  await page.getByRole('link', { name: 'Settings' }).filter({ visible: true }).click()
  await page.getByRole('button', { name: 'Dark', exact: true }).click()
  await page.reload()
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark')
  await expect(page.getByRole('heading', { name: 'Workspace status' })).toBeVisible()
  await expect(page.getByText('Connected', { exact: true })).toBeVisible()
  await overflow(page)
  await page.goto('/evaluations/' + result.id)
  await page.getByRole('link', { name: 'View AI analysis' }).click()
  await expect(page.getByText(report.executiveSummary.summary)).toBeVisible()
  await page.reload()
  await expect(page.locator('#ratings details')).toHaveCount(8)
  await expect(page.locator('#assumptions article')).toHaveCount(report.assumptions.length)
  await expect(page.locator('#risks article')).toHaveCount(report.risks.length)
  await expect(page.locator('#swot article')).toHaveCount(4)
  await expect(page.locator('.roadmap li')).toHaveCount(3)
  await expect(page.locator('#business details')).toHaveCount(5)
  await expect(page.getByText(report.aiVerdict.reasoning)).toBeVisible()
  await overflow(page)
  await shot(page, 'report')
  await page.getByRole('link', { name: 'Experiments', exact: true }).click()
  await expect(page.locator('#experiments h2')).toBeInViewport()
  expect(posts).toBe(0)
  expect(await page.evaluate(() => JSON.stringify(localStorage))).not.toContain('MediQueue')
})
