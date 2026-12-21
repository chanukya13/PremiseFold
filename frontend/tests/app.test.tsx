import { afterEach, beforeEach, describe, it, expect, vi } from 'vitest'
import '@testing-library/jest-dom/vitest'
import { act, cleanup, configure, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { readFileSync } from 'node:fs'
import { api, ApiError } from '../src/api/client'
import { analysis, questionnaire, type Criteria } from '../src/api/contracts'
import { AnalysisAction } from '../src/features/AnalysisAction'
import { Preferences } from '../src/components/Preferences'
import { Settings } from '../src/pages/Information'
import { History } from '../src/pages/Dashboard'

// Account for slow DOM initialization on a cold two-core Codespace.
configure({ asyncUtilTimeout: 3500 })
const id = '9a39ce27-0f5c-44ad-8248-4afa1809e05a'
const fixture = (name: string) =>
  JSON.parse(readFileSync('../src/test/resources/' + name + '.json', 'utf8'))
const input = fixture('mediqueue')
const full = analysis.parse({
  evaluationId: id,
  attemptId: crypto.randomUUID(),
  status: 'COMPLETED',
  provider: 'TEST',
  modelName: 'fixture',
  promptVersion: 'test',
  schemaVersion: 'test',
  createdAt: new Date().toISOString(),
  report: fixture('ai/mock-mediqueue-report'),
})
const ratings = input.ratings
const criteria = {
  minRating: 0,
  maxRating: 10,
  factors: Object.keys(ratings).map((key) => ({ key })),
} as Criteria
const form = questionnaire(criteria)
afterEach(() => {
  cleanup()
  localStorage.clear()
})
describe('the API boundary', () => {
  it('sends the current CSRF cookie on writes only', async () => {
    const send = vi.fn().mockResolvedValue(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', send)
    document.cookie = 'XSRF-TOKEN=test-token; Path=/'
    try {
      await api.remove(id)
      await api.evaluate(input).catch(() => undefined)
      await api.generate(id).catch(() => undefined)
      await api.history(0, 6).catch(() => undefined)
      const headers = send.mock.calls.map(([, options]) => new Headers(options.headers))
      expect(headers.map(h => h.get('X-XSRF-TOKEN'))).toEqual(['test-token', 'test-token', 'test-token', null])
      expect(headers[1].get('Content-Type')).toBe('application/json')
    } finally {
      document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/'
    }
  })
  it('accepts intentional zero ratings and trims text', () => {
    const data = form.parse({ ...input, country: ' India ', ratings: { ...ratings, marketDemand: 0 } })
    expect(data.country).toBe('India')
    expect(data.ratings.marketDemand).toBe(0)
  })
  it.each([-1, 11, 1.5, NaN, Infinity, '5', undefined, null])(
    'rejects an invalid rating %s',
    (value) => {
      expect(
        form.safeParse({ ...input, ratings: { ...ratings, executionReadiness: value } }).success,
      ).toBe(false)
    },
  )
  it('rejects missing or unsupported criteria and blank fields', () => {
    expect(form.safeParse({ ...input, ratings: {} }).success).toBe(false)
    expect(form.safeParse({ ...input, ratings: { ...ratings, hype: 2 } }).success).toBe(false)
    expect(form.safeParse({ ...input, solution: '   ' }).success).toBe(false)
  })
  it('rejects a completed response missing a validated report', () => {
    expect(analysis.safeParse({ ...full, report: null }).success).toBe(false)
    expect(
      analysis.safeParse({ ...full, report: { ...full.report, scoringCritique: [] } }).success,
    ).toBe(false)
  })
  it('keeps server field messages and never displays raw HTML errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(
          Response.json(
            { message: 'Check fields.', fieldErrors: { country: 'Required' } },
            { status: 400 },
          ),
        )
        .mockResolvedValueOnce(new Response('<html>proxy failure</html>', { status: 502 })),
    )
    await expect(api.evaluate(input)).rejects.toMatchObject({
      status: 400,
      fields: { country: 'Required' },
    })
    await expect(api.history(0, 6)).rejects.toThrow('Check the backend connection.')
  })
  it('rejects a report for another evaluation', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(Response.json({ ...full, evaluationId: crypto.randomUUID() })),
    )
    await expect(api.readAnalysis(id)).rejects.toThrow('unexpected response')
  })
  it('guards invalid report paths before requesting data', async () => {
    vi.stubGlobal('fetch', vi.fn())
    expect(() => api.find('../history')).toThrow('invalid')
    expect(fetch).not.toHaveBeenCalled()
  })
  it('bounds a stalled read without a deadline on a submission', async () => {
    const timeout = vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort())
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('connection lost')))
    await expect(api.example()).rejects.toMatchObject({ status: 504 })
    await expect(api.evaluate(input)).rejects.toMatchObject({ status: 0 })
    expect(timeout).toHaveBeenCalledExactlyOnceWith(15_000)
    expect(fetch).toHaveBeenCalledTimes(2)
  })
  it('treats only 404 as absent for a saved analysis', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response(null, { status: 404 }))
        .mockResolvedValueOnce(new Response(null, { status: 503 })),
    )
    await expect(api.readAnalysis(id)).resolves.toBeNull()
    await expect(api.readAnalysis(id)).rejects.toMatchObject({ status: 503 })
  })
})
describe('validation history connectivity', () => {
  function openHistory() {
    render(
      <MemoryRouter initialEntries={['/history']}>
        <QueryClientProvider client={new QueryClient()}>
          <History />
        </QueryClientProvider>
      </MemoryRouter>,
    )
  }
  it('recovers after a Spring restart without another click', async () => {
    const history = vi.spyOn(api, 'history')
      .mockRejectedValueOnce(new ApiError('Cannot reach Spring Boot on port 8081.', 502))
      .mockResolvedValue({
        page: 0,
        size: 6,
        totalElements: 1,
        totalPages: 1,
        items: [{
          id, startupName: 'MediQueue', createdAt: full.createdAt,
          score: 75, classification: 'Promising but requires improvement',
        }],
      })
    openHistory()
    expect(await screen.findByText(/8081.*Reconnecting automatically/)).toBeVisible()
    expect(await screen.findByRole('link', { name: 'View report for MediQueue' })).toBeVisible()
    expect(history).toHaveBeenCalledTimes(2)
    expect(screen.queryByRole('alert')).toBeNull()
  })
  it('reconnects after a brief storage failure', async () => {
    const history = vi.spyOn(api, 'history')
      .mockRejectedValueOnce(new ApiError('Storage is temporarily unavailable.', 503))
      .mockResolvedValue({ items: [], totalPages: 0, page: 0, size: 6, totalElements: 0 })
    openHistory()
    expect(await screen.findByText(/Storage.*Reconnecting automatically/)).toBeVisible()
    expect(screen.queryByText('No validations yet')).toBeNull()
    expect(await screen.findByText('No validations yet')).toBeVisible()
    expect(history).toHaveBeenCalledTimes(2)
  })
  it('surfaces persistent storage errors after two retries', async () => {
    const history = vi.spyOn(api, 'history')
      .mockRejectedValue(new ApiError('Storage is temporarily unavailable.', 503))
    openHistory()
    expect(await screen.findByRole('alert', {}, { timeout: 6000 })).toHaveTextContent('Storage is temporarily unavailable.')
    expect(screen.queryByText(/Reconnecting automatically|No validations yet/)).toBeNull()
    expect(history).toHaveBeenCalledTimes(3)
  })
})
describe('consent and generation', () => {
  beforeEach(() => {
    Object.defineProperty(HTMLDialogElement.prototype, 'showModal', {
      configurable: true,
      value: function (this: HTMLDialogElement) {
        this.open = true
      },
    })
    Object.defineProperty(HTMLDialogElement.prototype, 'close', {
      configurable: true,
      value: function (this: HTMLDialogElement) {
        this.open = false
      },
    })
  })
  function mount() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <MemoryRouter initialEntries={['/evaluations/' + id]}>
        <QueryClientProvider client={client}>
          <Routes>
            <Route path="/evaluations/:id" element={<AnalysisAction id={id} />} />
            <Route
              path="/evaluations/:id/analysis"
              element={
                <AnalysisAction
                  id={id}
                  render={(_, report) => <h1>{report.executiveSummary.summary}</h1>}
                />
              }
            />
          </Routes>
        </QueryClientProvider>
      </MemoryRouter>,
    )
    return userEvent.setup()
  }
  it('checks again after consent and opens an existing report without generating', async () => {
    vi.spyOn(api, 'readAnalysis').mockResolvedValueOnce(null).mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate')
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    expect(screen.getByText(/external AI provider/)).toBeVisible()
    await user.click(screen.getByText('Send to Gemini'))
    expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent(
      full.report!.executiveSummary.summary,
    )
    expect(post).not.toHaveBeenCalled()
  })
  it('keeps an existing report one link away without automatically leaving the score', async () => {
    const read = vi.spyOn(api, 'readAnalysis').mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate')
    const user = mount()
    const link = await screen.findByRole('link', { name: 'View AI analysis' })
    expect(link).toHaveAttribute('href', '/evaluations/' + id + '/analysis')
    await user.click(link)
    expect(await screen.findByRole('heading', { level: 1 })).toBeVisible()
    expect(read).toHaveBeenCalledTimes(1)
    expect(post).not.toHaveBeenCalled()
  })
  it('recovers a lost response and a failed status read without a second POST', async () => {
    const read = vi.spyOn(api, 'readAnalysis')
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce(null)
      .mockRejectedValueOnce(new ApiError('Temporary connection error', 502))
      .mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate').mockRejectedValue(new ApiError('Connection lost', 0))
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    await user.click(screen.getByText('Send to Gemini'))
    expect(await screen.findByText(/Checking whether your report was saved/)).toBeVisible()
    expect(screen.queryByText('Retry AI analysis')).toBeNull()
    expect(await screen.findByRole('heading', { level: 1 })).toBeVisible()
    expect(read).toHaveBeenCalledTimes(4)
    expect(post).toHaveBeenCalledTimes(1)
  })
  it('recovers a busy status check before sending and reuses an analysis from another tab', async () => {
    const read = vi.spyOn(api, 'readAnalysis')
      .mockResolvedValueOnce(null)
      .mockRejectedValueOnce(new ApiError('Service unavailable', 503))
      .mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate')
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    await user.click(screen.getByText('Send to Gemini'))
    expect(await screen.findByRole('heading', { level: 1 })).toBeVisible()
    expect(read).toHaveBeenCalledTimes(3)
    expect(post).not.toHaveBeenCalled()
  })
  it('waits for a processing report after a lost response and opens it once ready', async () => {
    vi.spyOn(api, 'readAnalysis')
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce({
        ...full,
        status: 'PROCESSING',
        createdAt: new Date().toISOString(),
        report: null,
      })
      .mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate').mockRejectedValue(new ApiError('Connection lost', 0))
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    await user.click(screen.getByText('Send to Gemini'))
    expect(await screen.findByText(/Your report will open when ready/)).toBeVisible()
    expect(screen.queryByText('Retry AI analysis')).toBeNull()
    expect(await screen.findByRole('heading', { level: 1 }, { timeout: 6500 })).toBeVisible()
    expect(post).toHaveBeenCalledTimes(1)
  })
  it('does not offer generation during an active attempt', async () => {
    vi.spyOn(api, 'readAnalysis').mockResolvedValue({
      ...full,
      status: 'PROCESSING',
      report: null,
      createdAt: new Date().toISOString(),
    })
    mount()
    expect(await screen.findByText(/Analysis in progress/)).toBeVisible()
    expect(screen.queryByRole('button')).toBeNull()
  })
  it('blocks repeat requests while the provider replies', async () => {
    let finish!: (data: typeof full) => void
    const pending = new Promise<typeof full>((resolve) => {
      finish = resolve
    })
    vi.spyOn(api, 'readAnalysis')
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce(null)
      .mockResolvedValue(full)
    const post = vi.spyOn(api, 'generate').mockReturnValue(pending)
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    await user.click(screen.getByText('Send to Gemini'))
    await waitFor(() => expect(post).toHaveBeenCalledTimes(1))
    expect(screen.queryByRole('button')).toBeNull()
    await act(async () => finish(full))
    expect(await screen.findByRole('heading', { level: 1 })).toBeVisible()
    expect(post).toHaveBeenCalledTimes(1)
  })
  it.each([
    [429, 'Local rate limit'],
    [503, 'Quota or rate limit'],
    [504, 'Timeout'],
    [502, 'Invalid analysis'],
  ] as const)('keeps status %s visible for manual retry', async (status, message) => {
    vi.spyOn(api, 'readAnalysis').mockResolvedValue(null)
    const post = vi.spyOn(api, 'generate').mockRejectedValue(new ApiError(message, status))
    const user = mount()
    await user.click(await screen.findByText('Generate AI analysis'))
    await user.click(screen.getByText('Send to Gemini'))
    expect(await screen.findByText(message)).toBeVisible()
    expect(await screen.findByText('Retry AI analysis')).toBeEnabled()
    expect(post).toHaveBeenCalledTimes(1)
  })
})
it('stores only display preferences, respects the system and resets them', async () => {
  const readiness = vi.spyOn(api, 'readiness')
    .mockResolvedValueOnce({ database: 'UP', gemini: 'DISABLED' })
    .mockResolvedValue({ database: 'UP', gemini: 'CONFIGURED' })
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: query.includes('dark'),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
  const user = userEvent.setup()
  render(
    <QueryClientProvider client={new QueryClient()}>
      <Preferences>
        <Settings />
      </Preferences>
    </QueryClientProvider>,
  )
  expect(await screen.findByText('Connected')).toBeVisible()
  expect(screen.getByText('Disabled')).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Check again' }))
  expect(await screen.findByText('Configured')).toBeVisible()
  expect(readiness).toHaveBeenCalledTimes(2)
  expect(document.documentElement.dataset.theme).toBe('dark')
  await user.click(screen.getByText('Light'))
  await user.click(screen.getByRole('switch'))
  expect(document.documentElement.dataset.motion).toBe('reduce')
  expect(JSON.parse(localStorage.getItem('premisefold.display.v1')!)).toEqual({
    theme: 'light',
    reduce: true,
  })
  await user.click(screen.getByText('Reset preferences'))
  expect(localStorage.length).toBe(0)
  expect(document.documentElement.dataset.theme).toBe('dark')
})
