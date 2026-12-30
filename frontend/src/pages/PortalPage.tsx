import { ExternalLink, LockKeyhole } from 'lucide-react'
import { Link } from 'react-router-dom'
import { portal } from '../api/endpoints'
import type { PortalTile } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { AppIcon } from '../components/AppIcon'
import { Empty, Loading, LoadProblem, PageHeader } from '../components/ui'
import { formatDateTime } from '../lib/format'
import { useLoad } from '../lib/hooks'
import { DEMO_APPLICATIONS } from './demoApplications'

/** Home page after sign-in: every connected application, first those this person can open. */
export function PortalPage() {
  const { account, may } = useAuth()
  const { data: tiles, problem, reload } = useLoad(portal.applications)

  if (problem && !tiles) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!tiles) return <Loading />

  const open = tiles.filter((tile) => tile.roleName)
  const closed = [...tiles.filter((tile) => !tile.roleName), ...DEMO_APPLICATIONS]
  return (
    <>
      <PageHeader title={`Welcome, ${account?.fullName}`} intro="Open an application. You do not have to sign in again." />
      {open.length === 0 && (
        <div className="card mb-4">
          <Empty title="You cannot open any application yet">
            {may('accounts.manage')
              ? <>Give yourself access on <Link to={`/admin/accounts/${account?.id}`} className="font-semibold text-navy-700 underline">your account in the administration</Link>.</>
              : 'Ask an SSO administrator to give you access.'}
          </Empty>
        </div>
      )}
      <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {[...open, ...closed].map((tile) => <li key={tile.id}><Tile tile={tile} /></li>)}
      </ul>
    </>
  )
}

function Tile({ tile }: { tile: PortalTile }) {
  const content = (
    <>
      <div className="flex items-start gap-4">
        <AppIcon name={tile.icon} large />
        <div className="min-w-0 flex-1">
          <p className="font-semibold text-navy-900">{tile.name}</p>
          <p className="mt-0.5 text-sm text-muted">{tile.description}</p>
        </div>
        {tile.launchUrl && <ExternalLink className="h-4 w-4 shrink-0 text-muted transition-colors group-hover:text-gold-700" aria-hidden="true" />}
        {!tile.roleName && <LockKeyhole className="h-4 w-4 shrink-0 text-muted" aria-hidden="true" />}
      </div>
      <dl className="mt-auto flex flex-wrap justify-between gap-x-4 gap-y-1 border-t border-line pt-3 text-xs">
        <div className="flex gap-1.5"><dt className="text-muted">Your role</dt><dd className="font-semibold text-ink">{tile.roleName ?? 'No access'}</dd></div>
        <div className="flex gap-1.5"><dt className="text-muted">Last opened</dt><dd className="text-ink">{formatDateTime(tile.lastOpenedAt)}</dd></div>
      </dl>
    </>
  )
  const className = 'card group flex h-full flex-col gap-4 p-5'
  // No start address: no access, or the application can only be opened from its own page.
  return tile.launchUrl
    ? <a href={tile.launchUrl} target="_blank" rel="noopener" className={`${className} transition hover:border-gold-500 hover:shadow-md hover:ring-2 hover:ring-gold-500`}>{content}</a>
    : <div className={className}>{content}</div>
}
