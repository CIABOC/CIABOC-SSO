import { Plug } from 'lucide-react'
import { Link } from 'react-router-dom'
import { applications } from '../../api/endpoints'
import { useAuth } from '../../auth/AuthContext'
import { AppIcon } from '../../components/AppIcon'
import { Badge, Loading, LoadProblem, PageHeader } from '../../components/ui'
import { plural } from '../../lib/format'
import { useLoad } from '../../lib/hooks'

/** Everything connected to the SSO, and the SSO itself with its own roles. */
export function ApplicationsPage() {
  const { may } = useAuth()
  const { data, problem, reload } = useLoad(applications.list)

  if (problem && !data) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!data) return <Loading />
  return (
    <>
      <PageHeader
        title="Applications and roles"
        intro="Connect applications to the SSO and define the roles and permissions inside each of them."
        actions={may('applications.manage') && (
          <Link to="/admin/applications/new" className="btn btn-primary"><Plug className="h-4 w-4" aria-hidden="true" /> Connect an application</Link>
        )}
      />
      <ul className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {data.map((application) => (
          <li key={application.id} className="card relative flex flex-col gap-4 p-5 transition-colors hover:border-navy-700/40">
            <div className="flex items-start gap-4">
              <AppIcon name={application.icon} muted={!application.enabled} large />
              <div className="min-w-0">
                <Link to={`/admin/applications/${application.id}`} className="font-semibold text-navy-900 after:absolute after:inset-0">{application.name}</Link>
                <p className="mt-0.5 text-sm text-muted">{application.description}</p>
              </div>
            </div>
            <div className="mt-auto flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-line pt-3 text-xs text-muted">
              <span>{plural(application.people, 'person', 'people')}</span>
              <span>{plural(application.roles, 'role')}</span>
              <span className="ml-auto flex flex-wrap gap-1.5">
                {application.signOutFailing && <Badge tone="warning">Not reachable for sign-outs</Badge>}
                {application.builtIn ? <Badge tone="neutral">Built in</Badge>
                  : application.enabled ? <Badge tone="ok">On</Badge> : <Badge tone="neutral">Switched off</Badge>}
              </span>
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
