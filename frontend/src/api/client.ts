import { z } from 'zod'
import * as schema from './contracts'

import { ApiError } from './error'
import { browserApi } from './browser'
export { ApiError } from './error'
export const browserMode = import.meta.env.MODE === 'vercel'

const apiError = z.object({
  message: z.string(),
  fieldErrors: z.record(z.string(), z.string()).optional(),
})
export function csrfToken() {
  return document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)?.[1]
}

export async function signOut() {
  const token = csrfToken()
  if (!token) throw new ApiError('Reload this page before signing out.')
  const response = await fetch('/logout', {
    method: 'POST',
    headers: { 'X-XSRF-TOKEN': token },
  })
  if (!response.ok) throw new ApiError('Could not sign out. Reload this page and try again.')
  window.location.replace('/login')
}

async function request<T>(path: string, contract: z.ZodType<T>, init: RequestInit = {}): Promise<T> {
  // Bound stalled reads, including a response whose body never finishes.
  // Writes may already have reached Spring. Never retry or cut them off here.
  const deadline = !init.method || init.method === 'GET' ? AbortSignal.timeout(15_000) : null
  const signal = deadline && init.signal ? AbortSignal.any([init.signal, deadline]) : deadline ?? init.signal
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.method === 'POST' || init.method === 'DELETE') {
    // Spring Security supplies a fresh cookie when the hosted UI loads.
    const token = csrfToken()
    if (token) headers.set('X-XSRF-TOKEN', token)
  }
  let response: Response
  let value: unknown
  try {
    response = await fetch('/api/v1/' + path, {
      cache: 'no-store',
      ...init,
      signal,
      headers,
    })
    value = response.status === 204 ? undefined : await response.json().catch((error: unknown) => {
      if (signal?.aborted) throw error
      return null
    })
  } catch (error) {
    if (init.signal?.aborted) throw error
    if (deadline?.aborted) throw new ApiError('The server took too long to respond.', 504)
    throw new ApiError('Connection lost. Check that PremiseFold is running.')
  }
  if (!response.ok) {
    if (response.status === 401) throw new ApiError('Reload this page to sign in to PremiseFold.', 401)
    if (response.status === 403) throw new ApiError('Reload the page to refresh your access before trying again.', 403)
    const parsed = apiError.safeParse(value)
    throw new ApiError(
      parsed.success
        ? parsed.data.message
        : 'The server could not complete this request. Check the backend connection.',
      response.status,
      parsed.data?.fieldErrors,
    )
  }
  const data = contract.safeParse(value)
  if (!data.success)
    throw new ApiError(
      'The server returned an unexpected response. Check the API version.',
      response.status,
    )
  return data.data
}
function url(id: string) {
  if (!z.uuid().safeParse(id).success) throw new ApiError('This evaluation link is invalid.', 400)
  return 'validation/' + id
}
function reportFor(id: string) {
  return schema.analysis.refine((data) => data.evaluationId === id)
}
async function readAnalysis(id: string, signal?: AbortSignal) {
  try {
    return await request(url(id) + '/ai-analysis', reportFor(id), { signal })
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  }
}
const springApi = {
  health: (signal?: AbortSignal) =>
    request('health', z.object({ status: z.literal('UP'), application: z.string() }), { signal }),
  readiness: (signal?: AbortSignal) =>
    request('health/ready', z.object({
      database: z.literal('UP'),
      gemini: z.enum(['CONFIGURED', 'DISABLED', 'MISCONFIGURED']),
    }), { signal }),
  criteria: (signal?: AbortSignal) => request('validation/criteria', schema.criteria, { signal }),
  example: (signal?: AbortSignal) => request('validation/example', schema.example, { signal }),
  history: (page: number, size: number, signal?: AbortSignal) =>
    request('validation/history?page=' + page + '&size=' + size, schema.history, { signal }),
  evaluate: (input: schema.Submission) =>
    request('validation/evaluate', schema.result, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    }),
  find: (id: string, signal?: AbortSignal) =>
    request(
      url(id),
      schema.result.refine((record) => record.id === id),
      { signal },
    ),
  remove: (id: string) => request(url(id), z.undefined(), { method: 'DELETE' }),
  readAnalysis,
  generate: (id: string) => request(url(id) + '/ai-analysis', reportFor(id), { method: 'POST' }),
}
export const api: typeof springApi = browserMode ? browserApi : springApi
export function failureText(error: unknown) {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  const hint = Object.entries(error.fields)[0]
  return hint ? error.message + ' ' + hint[0] + ' — ' + hint[1] : error.message
}
