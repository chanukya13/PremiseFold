import { test, expect, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
const report = JSON.parse(readFileSync('../src/test/resources/ai/mock-mediqueue-report.json', 'utf8'))

async function submitDemo(page: Page) {
  await page.goto('/new')
  await page.getByRole('button', { name: 'Try MediQueue' }).click()
  await expect(page.locator('#startupName')).toHaveValue('MediQueue')
  await page.getByRole('button', { name: 'Continue to ratings' }).click()
  await expect(page.getByText('8 of 8 rated')).toBeVisible()
  await page.getByRole('button', { name: 'Review validation' }).click()
  await page.getByRole('button', { name: 'Submit validation' }).click()
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  return page.url()
}

test('no login, no Render, no backend dependency for scores, and isolated history', async ({
  page,
  browser,
}) => {
  const network: string[] = []
  page.on('request', (r) => {
    if (r.url().includes('onrender.com') || r.url().includes('/api/v1/') || r.method() !== 'GET')
      network.push(r.url())
  })
  await page.route('**/api/gemini', (r) => r.fulfill({ json: { gemini: 'DISABLED' } }))
  await page.goto('/login')
  await expect(page.getByRole('heading', { level: 1 })).toContainText('Validate before')
  await expect(page.getByRole('img', { name: 'Validation score 75 out of 100' })).toBeVisible()
  const url = await submitDemo(page)
  await page.reload()
  await expect(page.getByText(/Gemini is off/)).toBeVisible()
  await expect(page.locator('tbody tr')).toHaveCount(8)
  const second = await browser.newPage()
  await second.goto(url)
  await expect(second.getByText(/unavailable in this browser/)).toBeVisible()
  await second.goto(new URL('/history', url).href)
  await expect(second.getByText('No validations yet')).toBeVisible()
  await second.close()
  await page.goto('/history')
  await page.reload()
  await expect(page.getByRole('link', { name: /MediQueue/ })).toHaveCount(1)
  await page.getByRole('button', { name: 'Delete MediQueue' }).click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: /Delete/ })
    .click()
  await page.reload()
  await expect(page.getByText('No validations yet')).toBeVisible()
  expect(network).toEqual([])
})

test('mobile report generation requires consent and the result is reused after refresh', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  let posts = 0
  await page.route('**/api/gemini', (r) => {
    if (r.request().method() === 'GET') return r.fulfill({ json: { gemini: 'CONFIGURED' } })
    posts++
    return r.fulfill({ json: { modelName: 'local-test-only', report } })
  })
  const url = await submitDemo(page)
  await page.getByRole('button', { name: 'Generate AI analysis' }).click()
  await page.getByRole('button', { name: 'Cancel' }).click()
  expect(posts).toBe(0)
  await page.getByRole('button', { name: 'Generate AI analysis' }).click()
  await page.getByRole('button', { name: 'Send to Gemini' }).click()
  await expect(page).toHaveURL(url + '/analysis')
  await page.reload()
  await expect(page.getByText(report.executiveSummary.summary)).toBeVisible()
  await expect(page.getByText('local-test-only', { exact: false }).first()).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(1)
  expect(posts).toBe(1)
})
