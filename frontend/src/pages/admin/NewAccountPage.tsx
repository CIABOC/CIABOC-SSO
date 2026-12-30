import { LayoutGrid, UserRound } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { accounts, catalog } from '../../api/endpoints'
import type { AccessRequest } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { AccessEditor } from '../../components/AccessEditor'
import { DetailsFields, NO_DETAILS, TemporaryPasswordDialog } from '../../components/AccountParts'
import { useToast } from '../../components/Toast'
import { Alert, Loading, LoadProblem, PageHeader, SectionTitle, Spinner } from '../../components/ui'
import { withoutRole } from '../../lib/access'
import { useLoad, useSubmit } from '../../lib/hooks'

/** One form for the person, the applications they can open, and their role and permissions in each. */
export function NewAccountPage() {
  const { may } = useAuth()
  const navigate = useNavigate()
  const notify = useToast()
  const { data: applications, problem: loadProblem, reload } = useLoad(catalog)
  const { busy, problem, setProblem, submit } = useSubmit()
  const [details, setDetails] = useState(NO_DETAILS)
  const [access, setAccess] = useState<AccessRequest[]>([])
  const [showMissing, setShowMissing] = useState(false)
  const [created, setCreated] = useState<{ id: string; temporaryPassword: string } | null>(null)

  if (loadProblem && !applications) return <LoadProblem problem={loadProblem} onRetry={() => void reload()} />
  if (!applications) return <Loading />

  const create = (event: FormEvent) => {
    event.preventDefault()
    if (withoutRole(access)) {
      setShowMissing(true)
      setProblem({ status: null, message: 'Choose a role in every application you switched on.', fields: {} })
      return
    }
    void submit(() => accounts.create(details, access), setCreated)
  }

  return (
    <>
      <form onSubmit={create} noValidate>
        <PageHeader title="New account" back={{ to: '/admin/accounts', label: 'Accounts' }}
          intro="The person gets a temporary password, which is shown to you after saving." />

        <section className="card mb-6 p-6">
          <SectionTitle icon={UserRound}>Person</SectionTitle>
          <DetailsFields value={details} onChange={setDetails} errors={problem?.fields ?? {}} autoFocus />
        </section>

        <section className="card mb-6 p-6">
          <SectionTitle icon={LayoutGrid} note="Switch on what this person needs, then choose the role inside each application.">
            Applications, roles and permissions
          </SectionTitle>
          <AccessEditor
            catalog={applications.filter((application) => !application.builtIn || may('administrators.manage'))}
            value={access}
            onChange={setAccess}
            showMissing={showMissing}
          />
        </section>

        {problem && <Alert tone="error" className="mb-6">{problem.message}</Alert>}
        <div className="flex flex-wrap justify-end gap-3">
          <Link to="/admin/accounts" className="btn btn-secondary">Cancel</Link>
          <button type="submit" className="btn btn-primary" disabled={busy}>{busy && <Spinner />} Create account</button>
        </div>
      </form>
      {/* Outside the form: browsers do not support a form, which every pop-up is, inside another one. */}
      {created && (
        <TemporaryPasswordDialog
          fullName={details.fullName}
          username={details.username}
          password={created.temporaryPassword}
          onClose={() => {
            notify('The account was created.')
            navigate(`/admin/accounts/${created.id}`, { replace: true })
          }}
        />
      )}
    </>
  )
}
