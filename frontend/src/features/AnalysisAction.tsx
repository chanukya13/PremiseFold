import { useEffect, useState, type ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowRight, ShieldCheck, Sparkles } from 'lucide-react'
import { queryOptions, useIsMutating, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError, browserMode } from '../api/client'
import type { Analysis, Report } from '../api/contracts'
import { recordKey, useReadiness } from '../api/queries'
import { dateTime, Dialog, Failure, Loading, toResult } from '../components/Common'

const hints: Record<string, string> = {
  PROVIDER_LIMIT: 'Gemini reached its quota or rate limit. Try later.',
  LIMITED: 'Too many requests. Wait a minute before retrying.',
  TIMEOUT: 'Gemini timed out. You can try again later.',
  INVALID: 'The response failed the report checks.',
  TRUNCATED: 'Gemini returned an incomplete analysis.',
  EMPTY: 'Gemini returned an empty analysis.',
  BLOCKED: 'Gemini blocked the request or response.',
  UNAVAILABLE: 'Gemini was busy or unavailable. Wait a moment before retrying this evaluation.',
  NETWORK: 'Check the server’s internet connection to Gemini before retrying.',
  TLS: 'Check the server’s TLS configuration for connections to Gemini.',
  CLIENT_ERROR: 'Check the Gemini client configuration on the server.',
  CONFIGURATION: 'Check the server’s Gemini configuration before retrying.',
  CREDENTIALS: 'Check the Gemini credentials on the server.',
}
const current = (a: Analysis | null | undefined) =>
  a?.status === 'PROCESSING' && Date.now() - Date.parse(a.createdAt) < 180000

export function AnalysisAction({
  id,
  render,
}: {
  id: string
  render?: (analysis: Analysis, report: Report) => ReactNode
}) {
  const status = useReadiness(browserMode)
  const [confirm, setConfirm] = useState(false)
  const [openWhenReady, setOpenWhenReady] = useState(false)
  const navigate = useNavigate()
  const qc = useQueryClient()
  const key = [...recordKey(id), 'analysis']
  const posting = useIsMutating({ mutationKey: key }) > 0
  const statusQuery = queryOptions({
    queryKey: key,
    queryFn: ({ signal }) => api.readAnalysis(id, signal),
    retry: (count, error) =>
      count < 2 && error instanceof ApiError && [0, 500, 502, 503, 504].includes(error.status),
    retryDelay: (count) => 500 * 2 ** count,
  })
  const saved = useQuery({
    ...statusQuery,
    enabled: !posting,
    staleTime: (q) => (q.state.data?.status === 'COMPLETED' ? 15_000 : 0),
    refetchInterval: (q) => (current(q.state.data) ? 3500 : false),
  })
  const mutation = useMutation({
    mutationKey: key,
    retry: false,
    mutationFn: async () => {
      await qc.cancelQueries({ queryKey: key })
      // Another tab might have finished while the consent dialog was open.
      const existing = await qc.fetchQuery({ ...statusQuery, staleTime: 0 })
      if (existing?.status === 'COMPLETED' || current(existing)) return existing
      return api.generate(id)
    },
    onSuccess: (data) => qc.setQueryData(key, data),
    onError: () => {
      // A lost POST response can still mean a saved report. Reconcile using GET only.
      void qc.invalidateQueries({ queryKey: key })
    },
  })
  const data = saved.data
  const completed = data?.status === 'COMPLETED' && data.report
  useEffect(() => {
    if (openWhenReady && completed) {
      setOpenWhenReady(false)
      void navigate(toResult(id) + '/analysis')
    }
  }, [openWhenReady, completed, id, navigate])
  if (render && completed) return render(data, completed)
  if (browserMode && !completed && !posting && !saved.isPending && !saved.isError && status.data?.gemini !== 'CONFIGURED') {
    return (
      <section className="panel ai-box pad">
        <div className="ai-intro">
          <span className="glyph"><Sparkles /></span>
          <div>
            <h2>AI business analysis</h2>
            <p>{status.isPending ? 'Checking Gemini availability…' : status.isError
              ? 'Gemini is temporarily unavailable. Your evaluation is saved.'
              : 'Gemini is off for this site. Your score and history are available in this browser.'}</p>
          </div>
        </div>
        {!status.isPending && <button className="btn secondary" disabled={status.isFetching}
          onClick={() => void status.refetch()}>Check availability</button>}
      </section>
    )
  }
  const retry = data?.status === 'FAILED' || data?.status === 'PROCESSING' || mutation.isError
  return (
    <section className="panel ai-box pad">
      <div className="ai-intro">
        <span className="glyph">
          <Sparkles />
        </span>
        <div>
          <h2>AI business analysis</h2>
          <p>
            {completed
              ? 'Saved ' + dateTime(data.finishedAt ?? data.createdAt, true) + ' · ' + data.modelName
              : 'Review critical assumptions, risks and a plan for testing them with customers.'}
          </p>
        </div>
      </div>
      {completed ? (
        <Link className="btn primary" to={toResult(id) + '/analysis'}>
          View AI analysis <ArrowRight />
        </Link>
      ) : posting || current(data) ? (
        <Loading>
          Analysis in progress. {browserMode ? 'Keep this tab open until the report is saved.' : 'If Gemini is busy, PremiseFold will retry automatically.'}{' '}
          {openWhenReady ? 'Your report will open when ready.' : !browserMode && 'You can leave and return to this report.'}
        </Loading>
      ) : mutation.isError && saved.isFetching ? (
        <Loading>Checking whether your report was saved…</Loading>
      ) : saved.isPending ? (
        <Loading>Checking for saved analysis…</Loading>
      ) : saved.isError ? (
        <Failure error={saved.error} retry={saved.refetch} />
      ) : (
        <>
          {mutation.isError ? (
            <Failure error={mutation.error} />
          ) : data?.status === 'FAILED' ? (
            <p role="alert" className="notice error">
              {hints[data.errorCode ?? ''] ??
                'The previous attempt failed. Check the server before retrying.'}{' '}
              {data.errorCode && ' (' + data.errorCode + ')'}
            </p>
          ) : data?.status === 'PROCESSING' ? (
            <p className="notice">
              The previous request has stopped updating. Check again or start a new attempt.
            </p>
          ) : null}
          {retry && (
            <p>
              Your saved score is unchanged.{' '}
              <button
                className="link"
                disabled={saved.isFetching}
                onClick={() => {
                  mutation.reset()
                  void saved.refetch()
                }}
              >
                Check status
              </button>
            </p>
          )}
          <button className="btn primary" disabled={saved.isFetching} onClick={() => setConfirm(true)}>
            <Sparkles />
            {retry ? 'Retry AI analysis' : 'Generate AI analysis'}
          </button>
        </>
      )}
      {confirm && !completed && !posting && (
        <Dialog title="Share with Google Gemini?" close={() => setConfirm(false)}>
          <p>
            PremiseFold will send the saved startup details, founder ratings, score breakdown,
            classification and methodology to Google Gemini, an external AI provider. This uses Gemini
            quota. Only continue if you can share this information.
          </p>
          <p>
            The analysis is saved with this evaluation. Its suggestions require real-world checks and
            cannot change the score.
          </p>
          <div className="actions end">
            <button className="btn secondary" onClick={() => setConfirm(false)}>
              Cancel
            </button>
            <button
              className="btn primary"
              onClick={() => {
                setConfirm(false)
                if (!qc.isMutating({ mutationKey: key })) {
                  setOpenWhenReady(!render)
                  mutation.mutate()
                }
              }}
            >
              <ShieldCheck />
              Send to Gemini
            </button>
          </div>
        </Dialog>
      )}
    </section>
  )
}
