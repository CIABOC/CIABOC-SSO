import { KeyRound, UserRound } from 'lucide-react'
import { myAccount } from '../api/endpoints'
import { PasswordForm } from '../components/PasswordForm'
import { useToast } from '../components/Toast'
import { DetailItem, Loading, LoadProblem, PageHeader, SectionTitle } from '../components/ui'
import { formatDateTime } from '../lib/format'
import { useLoad } from '../lib/hooks'

export function MyAccountPage() {
  const notify = useToast()
  const { data: account, problem, reload } = useLoad(myAccount.get)

  if (problem && !account) return <LoadProblem problem={problem} onRetry={() => void reload()} />
  if (!account) return <Loading />
  return (
    <>
      <PageHeader title="My account" intro="This account signs you in to every CIABOC application you have access to." />
      <div className="grid items-start gap-6 lg:grid-cols-2">
        <section className="card p-6">
          <SectionTitle icon={UserRound} note="An SSO administrator can correct these for you.">Your details</SectionTitle>
          <dl className="grid gap-5 sm:grid-cols-2">
            <DetailItem label="Full name">{account.fullName}</DetailItem>
            <DetailItem label="Username">{account.username}</DetailItem>
            <DetailItem label="Email">{account.email ?? 'Not entered'}</DetailItem>
            <DetailItem label="Role in the SSO">{account.roleName ?? 'None'}</DetailItem>
            <DetailItem label="Signed in since">{formatDateTime(account.signedInAt)}</DetailItem>
          </dl>
        </section>
        <section className="card p-6">
          <SectionTitle icon={KeyRound} note="Everywhere else you are signed in, you will have to sign in again.">Change password</SectionTitle>
          <PasswordForm askCurrent button="Change password" onDone={() => notify('Your password was changed.')} />
        </section>
      </div>
    </>
  )
}
