import { openDB, type DBSchema } from 'idb'
import { z } from 'zod'
import demo from './mediqueue.json'
import {
  analysis,
  example,
  profile,
  result,
  type Evaluation,
  type Analysis,
  type Submission,
} from './contracts'
import { evaluate, rules } from './scoring'
import { ApiError } from './error'

interface Workspace extends DBSchema {
  evaluations: { key: string; value: Evaluation; indexes: { createdAt: string } }
  reports: { key: string; value: Analysis }
}

const connect = () =>
  openDB<Workspace>('premisefold', 1, {
    upgrade(db) {
      db.createObjectStore('evaluations', { keyPath: 'id' }).createIndex('createdAt', 'createdAt')
      db.createObjectStore('reports', { keyPath: 'evaluationId' })
    },
  })
let pending: ReturnType<typeof connect> | undefined
async function storage() {
  try {
    return await (pending ??= connect())
  } catch {
    pending = undefined
    throw new ApiError('Allow site storage in this browser to save and open evaluations.', 400)
  }
}
const missing = () =>
  new ApiError('This report is unavailable in this browser. Open it on the device where you saved it.', 404)

async function find(id: string) {
  const record = await (await storage()).get('evaluations', id)
  if (!record) throw missing()
  return result.parse(record)
}
async function history(page = 0, size = 10) {
  if (!Number.isSafeInteger(page) || page < 0 || !Number.isInteger(size) || size < 1 || size > 50)
    throw new ApiError('Invalid history page.', 400)
  const tx = (await storage()).transaction('evaluations')
  const totalElements = await tx.store.count()
  const items = []
  if (page * size < totalElements) {
    let cursor = await tx.store.index('createdAt').openCursor(null, 'prev')
    if (cursor && page) cursor = await cursor.advance(page * size)
    while (cursor && items.length < size) {
      const { id, createdAt, startupName, score, classification } = cursor.value
      items.push({ id, createdAt, startupName, score, classification })
      cursor = await cursor.continue()
    }
  }
  return { items, page, size, totalElements, totalPages: Math.ceil(totalElements / size) }
}

const capability = z.object({ gemini: z.enum(['CONFIGURED', 'DISABLED', 'MISCONFIGURED']) })
async function readiness(signal?: AbortSignal) {
  await storage()
  const deadline = AbortSignal.timeout(8000)
  try {
    const response = await fetch('/api/gemini', {
      cache: 'no-store',
      signal: signal ? AbortSignal.any([signal, deadline]) : deadline,
    })
    if (!response.ok) throw new Error()
    return { database: 'UP' as const, ...capability.parse(await response.json()) }
  } catch {
    throw new ApiError('Could not check Gemini. Your scores and history are available in this browser.', 500)
  }
}

async function readAnalysis(id: string) {
  const item = await (await storage()).get('reports', id)
  return item ? analysis.parse(item) : null
}
async function generate(id: string) {
  const run = async () => {
    const record = await find(id)
    const cached = await readAnalysis(id)
    if (cached?.status === 'COMPLETED') return cached
    const ratings = Object.fromEntries(record.breakdown.map((row) => [row.key, row.rating]))
    const createdAt = new Date().toISOString()
    let response: Response
    try {
      response = await fetch('/api/gemini', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...profile.parse(record), ratings }),
        signal: AbortSignal.timeout(85000),
      })
    } catch {
      throw new ApiError('The connection to Gemini timed out. Your score is safe.', 504)
    }
    const data = await response.json().catch(() => null)
    if (!response.ok || !data?.report) {
      throw new ApiError(
        data?.message || 'Gemini could not complete the report. Try again later.',
        response.status,
      )
    }
    const completed = analysis.parse({
      evaluationId: id,
      attemptId: crypto.randomUUID(),
      status: 'COMPLETED',
      provider: 'GEMINI',
      modelName: data.modelName,
      promptVersion: 'v3',
      schemaVersion: 'v2',
      createdAt,
      finishedAt: new Date().toISOString(),
      report: data.report,
    })
    // Don't revive an evaluation deleted from another tab during generation.
    const tx = (await storage()).transaction(['evaluations', 'reports'], 'readwrite')
    if (!(await tx.objectStore('evaluations').getKey(id))) throw missing()
    await tx.objectStore('reports').put(completed)
    await tx.done
    return completed
  }
  return navigator.locks ? navigator.locks.request('premisefold-' + id, run) : run()
}

export const browserApi = {
  health: async () => {
    await storage()
    return { status: 'UP' as const, application: 'PremiseFold' }
  },
  readiness,
  criteria: async () => rules,
  example: async () => example.parse(evaluate(demo)),
  evaluate: async (input: Submission) => {
    const record = result.parse({
      ...evaluate(input),
      id: crypto.randomUUID(),
      createdAt: new Date().toISOString(),
    })
    const db = await storage()
    try {
      await db.add('evaluations', record)
      return record
    } catch {
      throw new ApiError('This browser could not save your evaluation. Check available site storage.', 507)
    }
  },
  find,
  history,
  readAnalysis,
  generate,
  remove: async (id: string) => {
    const tx = (await storage()).transaction(['evaluations', 'reports'], 'readwrite')
    await Promise.all([
      tx.objectStore('evaluations').delete(id),
      tx.objectStore('reports').delete(id),
      tx.done,
    ])
    return undefined
  },
}
