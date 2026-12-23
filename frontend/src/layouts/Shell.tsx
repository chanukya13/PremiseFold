import { useEffect, useRef } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'
import {
  BookOpen,
  ChevronRight,
  History,
  LayoutDashboard,
  LockKeyhole,
  Menu,
  SquarePen,
  Settings,
  X,
} from 'lucide-react'
import { Brand, NewButton } from '../components/Common'
import { browserMode } from '../api/client'
import { ThemeToggle } from '../components/Preferences'
const links = [
  ['/dashboard', 'Overview', LayoutDashboard],
  ['/new', 'New validation', SquarePen],
  ['/history', 'Validation history', History],
  ['/methodology', 'Methodology', BookOpen],
  ['/settings', 'Settings', Settings],
] as const
function Sidebar({ close }: { close?: () => void }) {
  return (
    <div className="side-content">
      <div className="flex items-center justify-between">
        <Brand />
        {close && (
          <button className="icon-btn" onClick={close} aria-label="Close navigation">
            <X />
          </button>
        )}
      </div>
      <nav aria-label="Workspace" onClick={close}>
        {links.map(([url, name, Icon]) => (
          <NavLink to={url} key={url}>
            <Icon />
            {name}
          </NavLink>
        ))}
      </nav>
      <div className="privacy-note">
        <LockKeyhole />
        <div>
          <b>{browserMode ? 'Saved on this browser' : 'Workspace privacy'}</b>
          <p>{browserMode ? 'Clearing site data removes your history.' : 'Keep access private. Use non-sensitive examples only.'}</p>
        </div>
      </div>
    </div>
  )
}
export default function Shell() {
  const drawer = useRef<HTMLDialogElement>(null)
  const { pathname } = useLocation()
  const title =
    links.find(([url]) => url === pathname)?.[1] ??
    (pathname.endsWith('/analysis') ? 'AI analysis' : 'Validation report')
  useEffect(() => {
    drawer.current?.close()
  }, [pathname])
  return (
    <div className="workspace">
      <aside className="side">
        <Sidebar />
      </aside>
      <dialog ref={drawer} className="drawer" aria-label="Workspace navigation">
        <Sidebar close={() => drawer.current?.close()} />
      </dialog>
      <div className="canvas">
        <header className="appbar">
          <button
            type="button"
            aria-label="Open navigation"
            className="icon-btn compact-only"
            onClick={() => drawer.current?.showModal()}
          >
            <Menu />
          </button>
          <div className="crumb">
            <span>Workspace</span>
            <ChevronRight />
            {title}
          </div>
          <div className="app-actions">
            <ThemeToggle />
            {pathname !== '/new' && <NewButton />}
          </div>
        </header>
        <main id="main" tabIndex={-1} className="page">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
