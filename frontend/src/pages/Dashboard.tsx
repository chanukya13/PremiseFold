import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import {
  ArrowRight,
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  ChartNoAxesColumn,
  FileText,
  Plus,
  RefreshCw,
  Trash2,
  Activity,
  Inbox,
} from 'lucide-react'
import { api, ApiError, browserMode, failureText } from '../api/client'
import { recordKey, useHealth, useHistory } from '../api/queries'
import type { Summary } from '../api/contracts'
import {
  dateTime,
  Dialog,
  Failure,
  Loading,
  NewButton,
  PageHeading,
  toResult,
} from '../components/Common'
import { Waves } from '../components/Waves'

function List({ items, remove }: { items: Summary[]; remove?: (row: Summary) => void }) {
  return (
    <ul className="history-list">
      {items.map((item) => (
        <li key={item.id}>
          <Link
            to={toResult(item.id)}
            className="history-item"
            aria-label={'View report for ' + item.startupName}
          >
            <span className="avatar">{item.startupName.slice(0, 1).toUpperCase()}</span>
            <span className="item-name">
              <strong>{item.startupName}</strong>
              <small>{dateTime(item.createdAt, true)}</small>
            </span>
            <span className="item-score">
              {item.score}
              <small>/100</small>
            </span>
            <span className="item-band">{item.classification}</span>
            <span className="link">
              <span>View report</span> <ArrowUpRight />
            </span>
          </Link>
          {remove && (
            <button
              type="button"
              className="icon-btn trash"
              onClick={() => remove(item)}
              aria-label={'Delete ' + item.startupName}
            >
              <Trash2 />
            </button>
          )}
        </li>
      ))}
    </ul>
  )
}
function Empty() {
  return (
    <div className="empty">
      <span className="glyph">
        <Inbox />
      </span>
      <h2>No validations yet</h2>
      <p>Describe an idea and rate it to save your first report here.</p>
      <NewButton />
    </div>
  )
}
function HistoryLoading({ failure }: { failure: Error | null }) {
  return (
    <Loading>
      {failure ? failureText(failure) + ' Reconnecting automatically…' : 'Loading history…'}
    </Loading>
  )
}
export function Overview() {
  const recent = useHistory(0, 4)
  const health = useHealth()
  const storageDown = recent.failureReason instanceof ApiError && recent.failureReason.status === 503
  const latest = recent.data?.items[0]
  return (
    <>
      <PageHeading
        title="Overview"
        description="Your startup evaluations and next steps."
        action={
          <span role="status" className={'pill ' + (health.isSuccess && !storageDown ? 'good' : '')}>
            <Activity />
            {storageDown ? 'Storage unavailable' : browserMode ? (health.isSuccess ? 'Saved in this browser' : health.isPending ? 'Checking storage' : 'Storage unavailable') : health.isSuccess ? 'API online' : health.isPending ? 'Checking API' : 'API unavailable'}
          </span>
        }
      />
      <section className="welcome panel">
        <Waves />
        <div>
          <span className="eyebrow">Startup validation</span>
          <h2>What are you building?</h2>
          <p>Score an idea across eight factors, then choose which assumptions to test.</p>
          <Link className="btn primary" to="/new">
            <Plus />
            Start a validation
          </Link>
        </div>
      </section>
      {recent.data && (
        <div className="metrics">
          <div className="panel">
            <span className="glyph">
              <FileText />
            </span>
            <div>
              <p>Saved evaluations</p>
              <strong>{recent.data.totalElements}</strong>
            </div>
          </div>
          <div className="panel">
            <span className="glyph">
              <ChartNoAxesColumn />
            </span>
            <div>
              <p>Latest score</p>
              {latest ? (
                <Link to={toResult(latest.id)}>
                  <strong>
                    {latest.score}
                    <small>/100</small>
                  </strong>
                  <span>{latest.startupName}</span>
                </Link>
              ) : (
                <strong>—</strong>
              )}
            </div>
          </div>
        </div>
      )}
      <section className="panel list-panel">
        <div className="panel-top">
          <h2>Recent validations</h2>
          <Link className="link" to="/history">
            View history <ArrowRight />
          </Link>
        </div>
        {recent.isPending ? (
          <HistoryLoading failure={recent.failureReason} />
        ) : recent.isError ? (
          <Failure error={recent.error} retry={recent.refetch} />
        ) : recent.data.items.length ? (
          <List items={recent.data.items} />
        ) : (
          <Empty />
        )}
      </section>
    </>
  )
}
export function History() {
  const [params] = useSearchParams()
  const raw = Number(params.get('page'))
  const page = Number.isSafeInteger(raw) && raw > 0 ? raw - 1 : 0
  const history = useHistory(page)
  const nav = useNavigate()
  const [selected, select] = useState<Summary | null>(null)
  const [message, announce] = useState('')
  const qc = useQueryClient()
  const change = (p: number) => nav('/history?page=' + (p + 1))
  const remove = useMutation({
    mutationFn: api.remove,
    onSuccess: (_, id) => {
      select(null)
      announce('Evaluation deleted.')
      qc.removeQueries({ queryKey: recordKey(id) })
      if (history.data?.items.length === 1 && page > 0) change(page - 1)
      void qc.invalidateQueries({ queryKey: ['history'] })
    },
  })
  return (
    <>
      <PageHeading
        title="Validation history"
        description={browserMode ? "Evaluations saved in this browser, newest first." : "Saved evaluations in this shared workspace, newest first."}
        action={
          <button
            type="button"
            className="btn secondary"
            disabled={history.isFetching}
            onClick={() => {
              announce('')
              void history.refetch()
            }}
          >
            <RefreshCw className={history.isFetching ? 'spin' : ''} />
            Refresh
          </button>
        }
      />
      {message && (
        <p role="status" className="notice success">
          {message}
        </p>
      )}
      <section className="panel list-panel">
        {history.isPending ? (
          <HistoryLoading failure={history.failureReason} />
        ) : history.isError ? (
          <Failure error={history.error} retry={history.refetch} />
        ) : history.data.items.length ? (
          <>
            <List
              items={history.data.items}
              remove={(row) => {
                remove.reset()
                select(row)
                announce('')
              }}
            />
            <div className="pagination">
              <span>
                Page {page + 1} of {history.data.totalPages} · {history.data.totalElements} saved
              </span>
              <button
                className="icon-btn"
                aria-label="Previous page"
                disabled={!page}
                onClick={() => change(page - 1)}
              >
                <ChevronLeft />
              </button>
              <button
                className="icon-btn"
                aria-label="Next page"
                disabled={page + 1 >= history.data.totalPages}
                onClick={() => change(page + 1)}
              >
                <ChevronRight />
              </button>
            </div>
          </>
        ) : page ? (
          <div className="empty">
            <h2>No results on this page</h2>
            <button className="link" onClick={() => change(0)}>
              Back to first page
            </button>
          </div>
        ) : (
          <Empty />
        )}
      </section>
      {selected && (
        <Dialog title="Delete evaluation?" busy={remove.isPending} close={() => select(null)}>
          <p>
            This permanently deletes the <strong>{selected.startupName}</strong> evaluation from{' '}
            {dateTime(selected.createdAt, true)}, including its AI report, {browserMode ? 'from this browser' : 'for everyone in this workspace'}. You cannot undo this.
          </p>
          {remove.isError && <Failure error={remove.error} />}
          <div className="actions end">
            <button className="btn secondary" disabled={remove.isPending} onClick={() => select(null)}>
              Cancel
            </button>
            <button
              className="btn danger"
              disabled={remove.isPending}
              onClick={() => remove.mutate(selected.id)}
            >
              {remove.isPending ? 'Deleting…' : 'Delete permanently'}
            </button>
          </div>
        </Dialog>
      )}
    </>
  )
}
