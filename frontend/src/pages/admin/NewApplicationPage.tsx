import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { applications } from '../../api/endpoints'
import { ApplicationFields, NEW_APPLICATION, toForm } from '../../components/ApplicationFields'
import { ClientSecretDialog } from '../../components/ClientSecretDialog'
import { Alert, PageHeader, Spinner } from '../../components/ui'
import { useSubmit } from '../../lib/hooks'

export function NewApplicationPage() {
  const navigate = useNavigate()
  const { busy, problem, submit } = useSubmit()
  const [draft, setDraft] = useState(NEW_APPLICATION)
  const [created, setCreated] = useState<{ id: string; clientSecret: string } | null>(null)
  const open = (id: string) => navigate(`/admin/applications/${id}?tab=roles`, { replace: true })

  const create = (event: FormEvent) => {
    event.preventDefault()
    void submit(() => applications.create(toForm(draft)), ({ id, clientSecret }) => {
      if (clientSecret) setCreated({ id, clientSecret })
      else open(id)
    })
  }

  return (
    <>
      <form onSubmit={create} noValidate>
        <PageHeader title="Connect an application" back={{ to: '/admin/applications', label: 'Applications and roles' }}
          intro="For any application that supports OpenID Connect. Afterwards you define its roles and permissions." />
        <section className="card mb-6 p-6">
          <ApplicationFields value={draft} onChange={setDraft} errors={problem?.fields ?? {}} isNew />
        </section>
        {problem && <Alert tone="error" className="mb-6">{problem.message}</Alert>}
        <div className="flex flex-wrap justify-end gap-3">
          <Link to="/admin/applications" className="btn btn-secondary">Cancel</Link>
          <button type="submit" className="btn btn-primary" disabled={busy}>{busy && <Spinner />} Connect application</button>
        </div>
      </form>
      {/* Outside the form: browsers do not support a form, which every pop-up is, inside another one. */}
      {created && <ClientSecretDialog clientId={draft.clientId} secret={created.clientSecret} onClose={() => open(created.id)} />}
    </>
  )
}
