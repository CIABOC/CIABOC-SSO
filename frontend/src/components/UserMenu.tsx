import { ChevronDown, KeyRound, LogOut, UserRound } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { toProblem } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { useToast } from './Toast'
import { cn } from './ui'

/** The signed-in person in the top bar, with My account and Sign out. */
export function UserMenu() {
  const { account, logout } = useAuth()
  const notify = useToast()
  const { pathname } = useLocation()
  const [open, setOpen] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  const menuId = useId()

  useEffect(() => setOpen(false), [pathname])
  useEffect(() => {
    if (!open) return
    const onPointer = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false)
    }
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false)
        button.current?.focus()
      }
    }
    document.addEventListener('pointerdown', onPointer)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('pointerdown', onPointer)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  if (!account) return null
  const signOut = () => logout().catch((error: unknown) => notify(toProblem(error).message, 'error'))

  return (
    <div ref={root} className="relative">
      <button
        ref={button}
        type="button"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((v) => !v)}
        className={cn(
          'flex items-center gap-2.5 rounded-lg border border-white/20 py-1.5 pl-1.5 pr-3 text-sm font-semibold text-white transition-colors',
          'hover:border-gold-500 hover:bg-white/10',
          open && 'border-gold-500 bg-white/10',
        )}
      >
        <span className="flex h-8 w-8 items-center justify-center rounded-full bg-gold-500/20 text-gold-400">
          <UserRound className="h-4 w-4" aria-hidden="true" />
        </span>
        <span className="max-w-44 truncate max-sm:sr-only">{account.fullName}</span>
        <ChevronDown className={cn('h-4 w-4 text-white/70 transition-transform', open && 'rotate-180')} aria-hidden="true" />
      </button>

      {open && (
        <div id={menuId} className="absolute right-0 top-full z-50 mt-2 w-64 overflow-hidden rounded-xl border border-line bg-white text-ink shadow-xl">
          <div className="border-b border-line px-4 py-3">
            <p className="truncate text-sm font-semibold text-navy-900">{account.fullName}</p>
            <p className="truncate text-xs text-muted">{account.username}{account.roleName && ` · ${account.roleName}`}</p>
          </div>
          <div className="py-1">
            <Link to="/account" className="flex items-center gap-2.5 px-4 py-2.5 text-sm transition-colors hover:bg-soft-50">
              <KeyRound className="h-4 w-4 text-navy-700" aria-hidden="true" /> My account
            </Link>
            <button
              type="button"
              onClick={() => void signOut()}
              className="flex w-full items-center gap-2.5 px-4 py-2.5 text-left text-sm font-medium text-red-700 transition-colors hover:bg-red-50"
            >
              <LogOut className="h-4 w-4" aria-hidden="true" /> Sign out everywhere
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
