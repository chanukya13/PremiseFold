import { QueryClient, useQuery } from '@tanstack/react-query'
import { api } from './client'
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
    queryKey: ['history', page, size],
    queryFn: ({ signal }) => api.history(page, size, signal),
  })
}
