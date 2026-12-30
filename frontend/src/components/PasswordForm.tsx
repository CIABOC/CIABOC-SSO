import { useState } from 'react'
import { myAccount } from '../api/endpoints'
import { useSubmit } from '../lib/hooks'
import { PasswordField } from './forms'
import { Alert, Spinner } from './ui'

/** Choosing a new password. The backend checks the rules; only the repetition is checked here. */
export function PasswordForm({ askCurrent, button, onDone }: { askCurrent: boolean; button: string; onDone: () => void }) {
  const { busy, problem, setProblem, submit } = useSubmit()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeated, setRepeated] = useState('')

  const save = () => {
    if (next !== repeated) {
      setProblem({ status: null, message: '', fields: { repeated: 'The two passwords are not the same' } })
      return
    }
    void submit(() => myAccount.changePassword(next, askCurrent ? current : undefined), () => {
      setCurrent('')
      setNext('')
      setRepeated('')
      onDone()
    })
  }

  return (
    <form
      noValidate
      className="space-y-5"
      onSubmit={(event) => {
        event.preventDefault()
        save()
      }}
    >
      {problem && Object.keys(problem.fields).length === 0 && <Alert tone="error">{problem.message}</Alert>}
      {askCurrent && (
        <PasswordField id="current-password" label="Current password" required autoComplete="current-password"
          value={current} onChange={setCurrent} error={problem?.fields.currentPassword} />
      )}
      <PasswordField id="new-password" label="New password" required autoComplete="new-password" autoFocus={!askCurrent}
        value={next} onChange={setNext} error={problem?.fields.newPassword}
        hint="At least 10 characters, with letters and numbers, and without your username." />
      <PasswordField id="repeat-password" label="New password again" required autoComplete="new-password"
        value={repeated} onChange={setRepeated} error={problem?.fields.repeated} />
      <button type="submit" className="btn btn-primary" disabled={busy}>
        {busy && <Spinner />} {button}
      </button>
    </form>
  )
}
