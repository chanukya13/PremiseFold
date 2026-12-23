import { QueryClient, useQuery } from '@tanstack/react-query'
import { api, ApiError } from './client'

// Allow a short Spring restart. Only retry reads, never a write or AI generation.
const reconnect = {
  retry: (count: number, error: Error) => {
    if (!(error instanceof ApiError)) return false
    // Slow database or gateway timeouts have already spent time waiting for a response.
    if (error.status === 503 || error.status === 504) return count < 2
    return count < 6 && [0, 502].includes(error.status)
  },
  retryDelay: (count: number) => Math.min(1000 * 2 ** count, 8000),
}
export const client = new QueryClient({
  defaultOptions: {
    queries: {
      retry: false,
      refetchOnWindowFocus: (query) => query.state.status === 'error',
      staleTime: 0,
    },
    mutations: { retry: false, networkMode: 'always', gcTime: 0 },
  },
})
export function useCriteria() {
  return useQuery({
    ...reconnect,
    queryKey: ['criteria'],
    queryFn: ({ signal }) => api.criteria(signal),
    staleTime: 300000,
  })
}
export function useExample() {
  return useQuery({
    ...reconnect,
    queryKey: ['example'],
    queryFn: ({ signal }) => api.example(signal),
    staleTime: 300000,
  })
}
export const recordKey = (id: string) => ['evaluation', id] as const
export function useEvaluation(id: string) {
  return useQuery({ ...reconnect, queryKey: recordKey(id), queryFn: ({ signal }) => api.find(id, signal) })
}
export function useHistory(page = 0, size = 6) {
  return useQuery({
    ...reconnect,
    queryKey: ['history', page, size],
    queryFn: ({ signal }) => api.history(page, size, signal),
  })
}
export function useHealth() {
  return useQuery({
    ...reconnect,
    queryKey: ['health'],
    queryFn: ({ signal }) => api.health(signal),
  })
}
export function useReadiness(enabled = true) {
  return useQuery({
    ...reconnect,
    queryKey: ['readiness'],
    enabled,
    staleTime: 60000,
    queryFn: ({ signal }) => api.readiness(signal),
  })
}
