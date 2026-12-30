import { ShieldCheck } from 'lucide-react'
import type { ReactNode } from 'react'
import { Emblem } from './ui'

/** The page before the portal: emblem on navy with one white card. Same look as the reception's sign-in page. */
export function EntryPage({ title, intro, children }: { title: string; intro?: ReactNode; children?: ReactNode }) {
  return (
    <div className="flex min-h-screen flex-col bg-navy-900">
      <div className="h-1 bg-gold-500" />
      <main className="flex flex-1 items-center justify-center px-4 py-10">
        <div className="w-full max-w-[440px]">
          <div className="mb-8 flex flex-col items-center text-center">
            <Emblem className="h-24 w-auto drop-shadow-lg" />
            <p className="mt-5 text-lg font-semibold leading-snug text-white sm:text-xl">
              Commission to Investigate Allegations
              <br />
              of Bribery or Corruption
            </p>
            <div className="mt-3 flex items-center gap-3">
              <span className="h-px w-10 bg-gold-500/70" />
              <p className="text-sm font-semibold text-gold-400">Single Sign-On</p>
              <span className="h-px w-10 bg-gold-500/70" />
            </div>
          </div>

          <div className="rounded-xl bg-white p-8 shadow-2xl">
            <h1 className="text-lg font-semibold text-navy-900">{title}</h1>
            {intro && <div className="mt-1 text-sm text-muted">{intro}</div>}
            {children}
          </div>

          <p className="mt-6 flex items-center justify-center gap-2 text-center text-xs text-white/65">
            <ShieldCheck className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            Authorised use only. All activity is recorded.
          </p>
        </div>
      </main>
    </div>
  )
}
