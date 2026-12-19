import { QueryClient, useQuery } from '@tanstack/react-query'
import { api, ApiError } from './client'

// Allow a short Spring restart. Only retry reads, never a write or AI generation.
const reconnect = {
  retry: (count: number, error: Error) =>
    count < 6 && error instanceof ApiError && [0, 502, 504].includes(error.status),
  retryDelay: (count: number) => Math.min(1000 * 2 ** count, 8000),
}
export const client = new QueryClient({
  defaultOptions: {
    queries: { retry: false, refetchOnWindowFocus: false, staleTime: 0 },
    mutations: { retry: false, networkMode: 'always', gcTime: 0 },
  },
})
export function useCriteria() {
  return useQuery({
    queryKey: ['criteria'],
    queryFn: ({ signal }) => api.criteria(signal),
    staleTime: 300000,
  })
}
export function useExample() {
  return useQuery({
    queryKey: ['example'],
    queryFn: ({ signal }) => api.example(signal),
    staleTime: 300000,
  })
}
export const recordKey = (id: string) => ['evaluation', id] as const
export function useEvaluation(id: string) {
  return useQuery({ queryKey: recordKey(id), queryFn: ({ signal }) => api.find(id, signal) })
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
