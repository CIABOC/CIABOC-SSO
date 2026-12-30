import { Hourglass, LockKeyhole } from 'lucide-react'
import type { Account, AccountDetails } from '../api/types'
import { CopyField, Modal } from './dialogs'
import { TextField } from './forms'
import { Badge } from './ui'

/** The one state of an account that matters most right now. */
export function AccountState({ account }: { account: Pick<Account, 'enabled' | 'locked' | 'mustChangePassword'> }) {
  if (!account.enabled) return <Badge tone="neutral">Switched off</Badge>
  if (account.locked) return <Badge tone="danger" icon={LockKeyhole}>Locked</Badge>
  if (account.mustChangePassword) return <Badge tone="warning" icon={Hourglass}>Temporary password</Badge>
  return <Badge tone="ok">Active</Badge>
}

export const NO_DETAILS: AccountDetails = { username: '', fullName: '', email: '' }

export function DetailsFields({ value, onChange, errors, autoFocus }: {
  value: AccountDetails
  onChange: (value: AccountDetails) => void
  errors: Record<string, string>
  autoFocus?: boolean
}) {
  return (
    <div className="grid gap-5 md:grid-cols-3">
      <TextField id="full-name" label="Full name" required autoFocus={autoFocus} maxLength={150} error={errors.fullName}
        value={value.fullName} onChange={(fullName) => onChange({ ...value, fullName })} />
      <TextField id="username" label="Username" required autoCapitalize="none" spellCheck={false} maxLength={50} error={errors.username}
        hint="For signing in. Letters, numbers, dots, hyphens and underscores."
        value={value.username} onChange={(username) => onChange({ ...value, username })} />
      <TextField id="email" label="Email" type="email" autoCapitalize="none" spellCheck={false} maxLength={254} error={errors.email}
        value={value.email} onChange={(email) => onChange({ ...value, email })} />
    </div>
  )
}

/** The only moment the temporary password is visible, so it closes only with its button. */
export function TemporaryPasswordDialog({ fullName, username, password, onClose }: {
  fullName: string
  username: string
  password: string
  onClose: () => void
}) {
  return (
    <Modal
      title={`Sign-in details for ${fullName}`}
      closable={false}
      onClose={onClose}
      onSubmit={onClose}
      footer={<button type="submit" className="btn btn-primary">I have passed it on</button>}
    >
      <p>
        Pass these on to the person. The temporary password is shown only now, and has to be replaced at the first sign-in.
      </p>
      <CopyField label="Address" value={window.location.origin} />
      <CopyField label="Username" value={username} />
      <CopyField label="Temporary password" value={password} prominent />
    </Modal>
  )
}
