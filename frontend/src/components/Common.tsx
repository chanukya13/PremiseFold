import { useEffect, useRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { AlertCircle, ArrowRight, LoaderCircle, Plus, RefreshCw, X } from 'lucide-react'
import { failureText } from '../api/client'

export function Brand() {
  return (
    <Link to="/" className="brand" aria-label="PremiseFold home">
      <img src="/fold.svg" width="34" height="36" alt="" />
      PremiseFold
    </Link>
  )
}
export function NewButton() {
  return (
    <Link to="/new" className="btn primary">
      <Plus />
      New validation
    </Link>
  )
}
export function StartButton() {
  return (
    <Link to="/new" className="btn primary big">
      Validate your idea <ArrowRight />
    </Link>
  )
}
export function Loading({ children = 'Loading…' }: { children?: ReactNode }) {
  return (
    <div role="status" className="loading">
      <LoaderCircle className="spin" />
      {children}
    </div>
  )
}
export function Failure({ error, retry }: { error: unknown; retry?: () => void }) {
  return (
    <div role="alert" className="notice error">
      <AlertCircle />
      <div>
        {failureText(error)}
        {retry && (
          <button className="link" type="button" onClick={() => retry()}>
            <RefreshCw />
            Try again
          </button>
        )}
      </div>
    </div>
  )
}
export function Dialog({
  title,
  children,
  close,
  busy = false,
}: {
  title: string
  children: ReactNode
  close: () => void
  busy?: boolean
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const element = ref.current!
    element.showModal()
    return () => element.close()
  }, [])
  return (
    <dialog
      ref={ref}
      aria-labelledby="confirm-title"
      onCancel={(e) => {
        e.preventDefault()
        if (!busy) close()
      }}
    >
      <div className="flex items-center justify-between gap-4">
        <h2 id="confirm-title">{title}</h2>
        <button className="icon-btn" disabled={busy} onClick={close} aria-label="Close">
          <X />
        </button>
      </div>
      {children}
    </dialog>
  )
}
export function dateTime(value: string, time = false) {
  return new Intl.DateTimeFormat('en', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    ...(time ? { hour: 'numeric', minute: '2-digit' } : {}),
  }).format(new Date(value))
}
export function PageHeading({
  title,
  description,
  action,
}: {
  title: string
  description?: string
  action?: ReactNode
}) {
  return (
    <div className="page-heading">
      <div>
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  )
}
export const toResult = (id: string) => '/evaluations/' + id
