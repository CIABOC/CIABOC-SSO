import { Activity, LayoutGrid, LockKeyhole, UserPlus, UserRoundCheck, UserRoundX, type LucideIcon } from 'lucide-react'
import { Link } from 'react-router-dom'
import { overview } from '../../api/endpoints'
import type { Overview } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { ActivityTable } from '../../components/ActivityTable'
import { AppIcon } from '../../components/AppIcon'
import { SignInChart } from '../../components/SignInChart'
import { Badge, Empty, Loading, LoadProblem, PageHeader, SectionTitle } from '../../components/ui'
import { useLoad } from '../../lib/hooks'

/** The admin dashboard: how many accounts there are, who signs in, and whether anything needs attention. */
export function OverviewPage() {
  const { may } = useAuth()
  const { data, problem, reload } = useLoad(overview)

  if (problem && !data) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!data) return <Loading />

  const { accounts, applications } = data
  const failing = applications.filter((application) => application.signOutFailing).length
  return (
    <>
      <PageHeader
        title="Overview"
        intro="Accounts, applications and sign-ins at a glance."
        actions={may('accounts.manage') && (
          <Link to="/admin/accounts/new" className="btn btn-primary"><UserPlus className="h-4 w-4" aria-hidden="true" /> New account</Link>
        )}
      />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Tile icon={UserRoundCheck} label="Active accounts" value={accounts.active} to="/admin/accounts?status=ACTIVE"
          note={accounts.disabled === 0 ? 'None switched off' : `${accounts.disabled} more switched off`} />
        <Tile icon={UserRoundX} label="Never signed in" value={accounts.neverSignedIn} to="/admin/accounts?status=NEVER_SIGNED_IN"
          note={accounts.neverSignedIn === 0 ? 'Everybody signed in at least once' : 'Still have their temporary password'} />
        <Tile icon={LockKeyhole} label="Locked now" value={accounts.locked} to="/admin/accounts?status=LOCKED"
          note="After too many wrong passwords" />
        <Tile icon={LayoutGrid} label="Connected applications" value={applications.length}
          to={may('applications.manage') || may('administrators.manage') ? '/admin/applications' : undefined}
          note={failing === 0 ? 'All of them answer to sign-outs' : `${failing} not reachable for sign-outs`} />
      </div>

      <div className="mt-6 grid items-start gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <section className="card p-6">
          <SectionTitle icon={UserRoundCheck} note="Last 14 days">Sign-ins per day</SectionTitle>
          <SignInChart days={data.days} />
        </section>
        <section className="card overflow-hidden">
          <div className="px-6 pt-6"><SectionTitle icon={LayoutGrid} note="Last 14 days">Use of applications</SectionTitle></div>
          <ApplicationUse applications={applications} />
        </section>
      </div>

      {may('audit.view') && (
        <section className="card mt-6 overflow-hidden">
          <div className="px-6 pt-6">
            <SectionTitle icon={Activity} aside={<Link to="/admin/activity" className="text-sm font-semibold text-navy-700 hover:underline">Show all</Link>}>
              Latest activity
            </SectionTitle>
          </div>
          <ActivityTable entries={data.recent} />
        </section>
      )}
    </>
  )
}

function Tile({ icon: Icon, label, value, note, to }: { icon: LucideIcon; label: string; value: number; note: string; to?: string }) {
  const content = (
    <>
      <p className="flex items-center gap-2 text-sm font-medium text-muted"><Icon className="h-4 w-4 text-gold-700" aria-hidden="true" /> {label}</p>
      <p className="mt-2 text-3xl font-semibold tracking-tight text-navy-900">{value.toLocaleString('en')}</p>
      <p className="mt-1 text-xs text-muted">{note}</p>
    </>
  )
  return to
    ? <Link to={to} className="card block p-5 transition-colors hover:border-navy-700/40">{content}</Link>
    : <div className="card p-5">{content}</div>
}

function ApplicationUse({ applications }: { applications: Overview['applications'] }) {
  if (applications.length === 0) return <Empty title="No application is connected yet" />
  return (
    <div className="overflow-x-auto">
      <table className="w-full">
        <thead className="border-y border-line bg-page/60">
          <tr>
            <th className="th pl-6">Application</th>
            <th className="th text-right">People</th>
            <th className="th pr-6 text-right">Times opened</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {applications.map((application) => (
            <tr key={application.id}>
              <td className="td pl-6">
                <div className="flex items-center gap-3">
                  <AppIcon name={application.icon} muted={!application.enabled} />
                  <div className="space-y-1">
                    <p className="font-medium text-ink">{application.name}</p>
                    {!application.enabled && <Badge tone="neutral">Switched off</Badge>}
                    {application.signOutFailing && <Badge tone="warning">Not reachable for sign-outs</Badge>}
                  </div>
                </div>
              </td>
              <td className="td text-right tabular-nums">{application.people}</td>
              <td className="td pr-6 text-right tabular-nums">{application.signIns}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
