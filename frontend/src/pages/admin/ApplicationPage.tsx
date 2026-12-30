import { CircleCheck, CirclePower, KeyRound, Plug, Trash2, Users } from 'lucide-react'
import { useCallback, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { applications } from '../../api/endpoints'
import type { ApplicationDetails } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { ApplicationFields, toForm, type ApplicationDraft } from '../../components/ApplicationFields'
import { ClientSecretDialog } from '../../components/ClientSecretDialog'
import { ConfirmDialog, CopyField } from '../../components/dialogs'
import { RolesAndPermissions } from '../../components/RolesAndPermissions'
import { useToast } from '../../components/Toast'
import { Alert, Badge, cn, Empty, Loading, LoadProblem, PageHeader, SectionTitle, Spinner } from '../../components/ui'
import { formatDateTime } from '../../lib/format'
import { useLoad, useSubmit } from '../../lib/hooks'

const TABS = { roles: 'Roles and permissions', people: 'People', connection: 'Connection' }
type Tab = keyof typeof TABS

/** One application: its roles and permissions, the people in it, and how it is connected. */
export function ApplicationPage() {
  const { id = '' } = useParams()
  const { may } = useAuth()
  const [params, setParams] = useSearchParams()
  const { data: details, setData, problem, reload } = useLoad(useCallback(() => applications.get(id), [id]))

  if (problem && !details) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!details) return <Loading />

  const { application } = details
  const tabs = (Object.keys(TABS) as Tab[]).filter((tab) => tab !== 'connection' || (!application.builtIn && may('applications.manage')))
  const tab = tabs.find((one) => one === params.get('tab')) ?? tabs[0]
  return (
    <>
      <PageHeader
        back={{ to: '/admin/applications', label: 'Applications and roles' }}
        title={
          <span className="flex flex-wrap items-center gap-3">
            {application.name}
            {application.builtIn ? <Badge tone="neutral">Built in</Badge>
              : application.enabled ? <Badge tone="ok">On</Badge> : <Badge tone="neutral">Switched off</Badge>}
          </span>
        }
        intro={application.description}
      />
      <div role="tablist" aria-label="Sections of this application" className="mb-6 inline-flex max-w-full gap-1 overflow-x-auto rounded-lg border border-line bg-white p-1">
        {tabs.map((one) => (
          <button key={one} type="button" role="tab" aria-selected={one === tab} onClick={() => setParams({ tab: one }, { replace: true })}
            className={cn('shrink-0 rounded-md px-4 py-2 text-sm font-medium transition-colors', one === tab ? 'bg-navy-800 text-white' : 'text-muted hover:text-navy-800')}>
            {TABS[one]}
          </button>
        ))}
      </div>
      {tab === 'roles' && <RolesAndPermissions details={details} onChange={setData} />}
      {tab === 'people' && <People applicationId={application.id} />}
      {tab === 'connection' && <Connection details={details} onChange={setData} />}
    </>
  )
}

function People({ applicationId }: { applicationId: string }) {
  const { data: people, problem, reload } = useLoad(useCallback(() => applications.people(applicationId), [applicationId]))

  if (problem && !people) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!people) return <Loading />
  return (
    <section className="card overflow-hidden">
      <div className="px-6 pt-6">
        <SectionTitle icon={Users} note="Access is given and taken away on the person's account."
          aside={<Link to="/admin/accounts" className="btn btn-secondary btn-small">Go to accounts</Link>}>
          People with access
        </SectionTitle>
      </div>
      {people.length === 0 ? <Empty title="Nobody has access yet" /> : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[560px]">
            <thead className="border-y border-line bg-page/60">
              <tr>
                <th className="th pl-6">Name</th>
                <th className="th">Role</th>
                <th className="th">Last opened</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {people.map((person) => (
                <tr key={person.accountId}>
                  <td className="td pl-6">
                    <span className="flex flex-wrap items-center gap-2">
                      <Link to={`/admin/accounts/${person.accountId}`} className="font-semibold text-navy-900 hover:underline">{person.fullName}</Link>
                      <span className="text-xs text-muted">{person.username}</span>
                      {!person.enabled && <Badge tone="neutral">Switched off</Badge>}
                    </span>
                  </td>
                  <td className="td">{person.roleName}</td>
                  <td className="td whitespace-nowrap text-muted">{formatDateTime(person.lastOpenedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}

const draftOf = ({ application, ...details }: ApplicationDetails): ApplicationDraft => ({
  clientId: application.clientId,
  clientType: details.clientType,
  name: application.name,
  description: application.description ?? '',
  icon: application.icon,
  launchUrl: details.launchUrl ?? '',
  redirectUris: details.redirectUris.join('\n'),
  signOutUris: details.signOutUris.join('\n'),
  backchannelLogoutUrl: details.backchannelLogoutUrl ?? '',
})

function Connection({ details, onChange }: { details: ApplicationDetails; onChange: (details: ApplicationDetails) => void }) {
  const notify = useToast()
  const navigate = useNavigate()
  const { busy, problem, submit } = useSubmit()
  const [draft, setDraft] = useState(() => draftOf(details))
  const [question, setQuestion] = useState<'secret' | 'disable' | 'delete' | null>(null)
  const [secret, setSecret] = useState<string | null>(null)
  const { application } = details
  const changed = JSON.stringify(draft) !== JSON.stringify(draftOf(details))
  const close = () => setQuestion(null)

  return (
    <div className="space-y-6">
      <section className="card p-6">
        <SectionTitle icon={Plug} note="What the application's own settings need.">Values for the application</SectionTitle>
        <div className="grid gap-5 md:grid-cols-2">
          <CopyField label="Issuer (address of the SSO)" value={details.issuer} />
          <CopyField label="Client ID" value={application.clientId} />
        </div>
        {details.clientType === 'WEB' && (
          <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-5">
            <p className="max-w-xl text-sm text-muted">The SSO keeps only a hash of the client secret, so it cannot be shown. If it was lost or became known, create a new one.</p>
            <button type="button" className="btn btn-secondary" onClick={() => setQuestion('secret')}>
              <KeyRound className="h-4 w-4" aria-hidden="true" /> New client secret
            </button>
          </div>
        )}
        <SignOutState details={details} />
      </section>

      <form
        noValidate
        className="card p-6"
        onSubmit={(event) => {
          event.preventDefault()
          void submit(() => applications.update(application.id, toForm(draft)), (updated) => {
            onChange(updated)
            setDraft(draftOf(updated))
            notify('The application was saved.')
          })
        }}
      >
        <SectionTitle icon={Plug}>Name and addresses</SectionTitle>
        <ApplicationFields value={draft} onChange={setDraft} errors={problem?.fields ?? {}} />
        {problem && <Alert tone="error" className="mt-6">{problem.message}</Alert>}
        <div className="mt-6 flex flex-wrap justify-end gap-3">
          {changed && <button type="button" className="btn btn-secondary" onClick={() => setDraft(draftOf(details))}>Undo changes</button>}
          <button type="submit" className="btn btn-primary" disabled={busy || !changed}>{busy && <Spinner />} Save</button>
        </div>
      </form>

      <section className="card flex flex-wrap items-center justify-between gap-4 p-6">
        <div>
          <h2 className="text-base font-semibold text-navy-900">{application.enabled ? 'Switch off or remove' : 'This application is switched off'}</h2>
          <p className="mt-0.5 text-sm text-muted">Switched off, nobody can sign in to it, but all settings and roles are kept.</p>
        </div>
        <div className="flex flex-wrap gap-3">
          {application.enabled ? (
            <button type="button" className="btn btn-secondary text-red-700" onClick={() => setQuestion('disable')}>
              <CirclePower className="h-4 w-4" aria-hidden="true" /> Switch off
            </button>
          ) : (
            <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void submit(() => applications.setEnabled(application.id, true), (updated) => {
              onChange(updated)
              notify('The application was switched on.')
            })}>
              <CircleCheck className="h-4 w-4" aria-hidden="true" /> Switch on
            </button>
          )}
          <button type="button" className="btn btn-secondary text-red-700" onClick={() => setQuestion('delete')}>
            <Trash2 className="h-4 w-4" aria-hidden="true" /> Remove
          </button>
        </div>
      </section>

      {question === 'secret' && (
        <ConfirmDialog title="Create a new client secret?" confirm="Create new secret" onClose={close}
          action={() => applications.newSecret(application.id)}
          onDone={(created) => {
            close()
            setSecret(created)
          }}>
          <p>The current secret stops working at once. Until the new one is entered in the application, nobody can sign in to it.</p>
        </ConfirmDialog>
      )}
      {question === 'disable' && (
        <ConfirmDialog title={`Switch off ${application.name}?`} confirm="Switch off" danger onClose={close}
          action={() => applications.setEnabled(application.id, false)}
          onDone={(updated) => {
            close()
            onChange(updated)
            notify('The application was switched off.')
          }}>
          <p>Everybody is signed out of it, and nobody can sign in to it until you switch it on again.</p>
        </ConfirmDialog>
      )}
      {question === 'delete' && (
        <ConfirmDialog title={`Remove ${application.name}?`} confirm="Remove" danger onClose={close}
          action={() => applications.remove(application.id)}
          onDone={() => {
            notify('The application was removed.')
            navigate('/admin/applications', { replace: true })
          }}>
          <p>Its connection, roles and permissions are deleted from the SSO. This cannot be undone. It is refused while anybody still has access.</p>
          <p>The application itself and its data are not touched.</p>
        </ConfirmDialog>
      )}
      {secret && <ClientSecretDialog clientId={application.clientId} secret={secret} onClose={() => setSecret(null)} />}
    </div>
  )
}

/** Whether the application can be told about sign-outs. */
function SignOutState({ details }: { details: ApplicationDetails }) {
  if (!details.backchannelLogoutUrl) {
    return <Alert tone="warning" className="mt-5">No sign-out notification address is entered. When somebody signs out of the SSO or loses access, this application keeps their session until it ends by itself.</Alert>
  }
  if (details.signOutError) {
    return (
      <Alert tone="warning" className="mt-5" title="The application did not answer to the last sign-out notification">
        <p>{formatDateTime(details.signOutFailedAt)}: {details.signOutError}. The SSO keeps trying for 24 hours.</p>
      </Alert>
    )
  }
  return details.signOutDeliveredAt && <Alert tone="success" className="mt-5">Sign-out notifications work. Last delivered {formatDateTime(details.signOutDeliveredAt)}.</Alert>
}
