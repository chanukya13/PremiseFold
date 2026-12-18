import { z } from 'zod'
import * as schema from './contracts'

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status = 0,
    readonly fields: Record<string, string> = {},
  ) {
    super(message)
  }
}
const apiError = z.object({
  message: z.string(),
  fieldErrors: z.record(z.string(), z.string()).optional(),
})
async function request<T>(path: string, contract: z.ZodType<T>, init: RequestInit = {}): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api/v1/' + path, {
      cache: 'no-store',
      ...init,
      headers: { Accept: 'application/json', ...init.headers },
    })
  } catch (error) {
    if (init.signal?.aborted) throw error
    throw new ApiError('Connection lost. Check that PremiseFold is running.')
  }
  const value: unknown = response.status === 204 ? undefined : await response.json().catch(() => null)
  if (!response.ok) {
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
export const api = {
  health: (signal?: AbortSignal) =>
    request('health', z.object({ status: z.literal('UP'), application: z.string() }), { signal }),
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
export function failureText(error: unknown) {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  const hint = Object.entries(error.fields)[0]
  return hint ? error.message + ' ' + hint[0] + ' — ' + hint[1] : error.message
}
