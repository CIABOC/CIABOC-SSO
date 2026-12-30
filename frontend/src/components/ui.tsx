import { AlertTriangle, ArrowLeft, CheckCircle2, CircleSlash, Info, Loader2, RotateCw, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import type { ApiProblem } from '../api/client'

export function cn(...classes: Array<string | false | null | undefined>) {
  return classes.filter(Boolean).join(' ')
}

export function Spinner({ className }: { className?: string }) {
  return <Loader2 className={cn('animate-spin', className ?? 'h-4 w-4')} aria-hidden="true" />
}

/** Official CIABOC emblem (national emblem of Sri Lanka, as used by CIABOC). */
export function Emblem({ className }: { className?: string }) {
  return <img src="/emblem.svg" alt="CIABOC emblem" className={cn('select-none object-contain', className)} draggable={false} />
}

// ------------------------------------------------------------------ status

export type Tone = 'ok' | 'warning' | 'danger' | 'neutral'

const badges: Record<Tone, { className: string; icon: LucideIcon }> = {
  ok: { className: 'bg-emerald-50 text-emerald-800 ring-emerald-600/20', icon: CheckCircle2 },
  warning: { className: 'bg-amber-50 text-amber-900 ring-amber-500/30', icon: AlertTriangle },
  danger: { className: 'bg-red-50 text-red-800 ring-red-600/20', icon: AlertTriangle },
  neutral: { className: 'bg-slate-100 text-slate-700 ring-slate-400/20', icon: CircleSlash },
}

/** A state in words with an icon, so it never depends on colour alone. */
export function Badge({ tone, icon, children }: { tone: Tone; icon?: LucideIcon; children: ReactNode }) {
  const Icon = icon ?? badges[tone].icon
  return (
    <span className={cn('inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-semibold ring-1', badges[tone].className)}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      {children}
    </span>
  )
}

const alerts = {
  error: { className: 'border-red-200 bg-red-50 text-red-800', icon: AlertTriangle },
  warning: { className: 'border-amber-200 bg-amber-50 text-amber-900', icon: AlertTriangle },
  info: { className: 'border-soft bg-soft-50 text-navy-800', icon: Info },
  success: { className: 'border-emerald-200 bg-emerald-50 text-emerald-900', icon: CheckCircle2 },
}

export function Alert({ tone, title, children, className }: {
  tone: keyof typeof alerts
  title?: ReactNode
  children?: ReactNode
  className?: string
}) {
  const Icon = alerts[tone].icon
  return (
    <div role={tone === 'error' ? 'alert' : 'status'} className={cn('flex gap-3 rounded-lg border px-4 py-3 text-sm', alerts[tone].className, className)}>
      <Icon className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <div className="min-w-0 flex-1">
        {title && <p className="font-semibold">{title}</p>}
        {children}
      </div>
    </div>
  )
}

// ------------------------------------------------------------------ pages

export function PageHeader({ title, intro, back, actions }: {
  title: ReactNode
  intro?: ReactNode
  back?: { to: string; label: string }
  actions?: ReactNode
}) {
  return (
    <div className="mb-6">
      {back && (
        <Link to={back.to} className="mb-3 inline-flex items-center gap-1.5 text-sm font-medium text-navy-700 hover:underline">
          <ArrowLeft className="h-4 w-4" aria-hidden="true" /> {back.label}
        </Link>
      )}
      <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-4">
        <div className="min-w-0">
          <h1 className="text-2xl font-semibold tracking-tight text-navy-900">{title}</h1>
          {intro && <div className="mt-1 max-w-3xl text-sm text-muted">{intro}</div>}
        </div>
        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </div>
  )
}

export function SectionTitle({ icon: Icon, children, note, aside }: {
  icon?: LucideIcon
  children: ReactNode
  note?: ReactNode
  aside?: ReactNode
}) {
  return (
    <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
      <div className="flex min-w-0 items-start gap-3">
        {Icon && (
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-gold-50 text-gold-700">
            <Icon className="h-4 w-4" aria-hidden="true" />
          </span>
        )}
        <div className="min-w-0">
          <h2 className="text-base font-semibold leading-8 text-navy-900">{children}</h2>
          {note && <p className="text-sm text-muted">{note}</p>}
        </div>
      </div>
      {aside}
    </div>
  )
}

export function DetailItem({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-xs font-medium text-muted">{label}</dt>
      <dd className="mt-0.5 break-words text-sm text-ink">{children}</dd>
    </div>
  )
}

export function Loading() {
  return (
    <div className="flex items-center justify-center gap-2 py-16 text-sm text-muted" role="status">
      <Spinner /> Loading…
    </div>
  )
}

export function LoadProblem({ problem, onRetry }: { problem: ApiProblem; onRetry: () => void }) {
  return (
    <div className="mx-auto max-w-lg py-10">
      <Alert tone="error" title="This could not be loaded">
        <p>{problem.message}</p>
        <button type="button" onClick={onRetry} className="btn btn-secondary btn-small mt-3">
          <RotateCw className="h-3.5 w-3.5" aria-hidden="true" /> Try again
        </button>
      </Alert>
    </div>
  )
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="px-6 py-12 text-center">
      <p className="text-sm font-semibold text-navy-900">{title}</p>
      {children && <div className="mx-auto mt-1 max-w-md text-sm text-muted">{children}</div>}
    </div>
  )
}
