import type { ApplicationForm, ClientType } from '../api/types'
import { APP_ICONS } from './AppIcon'
import { SelectField, TextArea, TextField } from './forms'
import { cn } from './ui'

/** The form as typed: lists of addresses are texts with one address per line. */
export interface ApplicationDraft extends Omit<ApplicationForm, 'redirectUris' | 'signOutUris'> {
  redirectUris: string
  signOutUris: string
}

export const NEW_APPLICATION: ApplicationDraft = {
  clientId: '', clientType: 'WEB', name: '', description: '', icon: 'app-window', launchUrl: '', redirectUris: '', signOutUris: '', backchannelLogoutUrl: '',
}

export function toForm(draft: ApplicationDraft): ApplicationForm {
  return { ...draft, redirectUris: draft.redirectUris.split('\n'), signOutUris: draft.signOutUris.split('\n') }
}

/** Name and addresses of an application. The client ID and kind can be chosen only while it is new. */
export function ApplicationFields({ value, onChange, errors, isNew }: {
  value: ApplicationDraft
  onChange: (value: ApplicationDraft) => void
  errors: Record<string, string>
  isNew?: boolean
}) {
  const field = <K extends keyof ApplicationDraft>(name: K) => ({
    id: name,
    value: value[name],
    error: errors[name],
    onChange: (next: string) => onChange({ ...value, [name]: next }),
  })
  return (
    <div className="space-y-8">
      <div className="grid gap-5 md:grid-cols-2">
        <TextField {...field('name')} label="Name" required maxLength={100} autoFocus={isNew} hint="Shown in the portal and on the sign-in page." />
        {isNew && (
          <TextField {...field('clientId')} label="Client ID" required spellCheck={false} autoCapitalize="none" maxLength={60}
            hint="The application uses it to identify itself, for example case-files. It cannot be changed later." />
        )}
        <div className="md:col-span-2">
          <TextField {...field('description')} label="Description" maxLength={300} hint="One sentence for the portal." />
        </div>
        {isNew && (
          <SelectField {...field('clientType')} label="Kind of application" required
            onChange={(type) => onChange({ ...value, clientType: type as ClientType })}
            hint="Decides whether the application gets a client secret. It cannot be changed later.">
            <option value="WEB">With its own server (gets a client secret)</option>
            <option value="PUBLIC">Runs only in the browser or on a phone (no secret)</option>
          </SelectField>
        )}
        <IconPicker value={value.icon} onChange={(icon) => onChange({ ...value, icon })} />
      </div>

      <div className="grid gap-5 border-t border-line pt-6 md:grid-cols-2">
        <TextArea {...field('redirectUris')} label="Sign-in addresses" required
          hint="Where the browser returns to after signing in, for example https://files.example.lk/login/callback. One per line, exactly as the application sends them." />
        <TextArea {...field('signOutUris')} label="Sign-out addresses"
          hint="Where the browser may return to after signing out. One per line." />
        <TextField {...field('launchUrl')} label="Start address" type="url" spellCheck={false}
          hint="Opened from the portal. Best is the address in the application that starts the sign-in." />
        <TextField {...field('backchannelLogoutUrl')} label="Sign-out notification address" type="url" spellCheck={false}
          hint="The SSO calls it from server to server when somebody signs out or loses access, so that the application ends their session at once." />
      </div>
    </div>
  )
}

function IconPicker({ value, onChange }: { value: string; onChange: (icon: string) => void }) {
  return (
    <fieldset>
      <legend className="label">Icon</legend>
      <div className="flex flex-wrap gap-1.5">
        {Object.entries(APP_ICONS).map(([name, Icon]) => (
          <label
            key={name}
            title={name}
            className={cn(
              'flex h-9 w-9 cursor-pointer items-center justify-center rounded-lg border transition-colors has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-gold-500',
              value === name ? 'border-navy-800 bg-navy-800 text-gold-400' : 'border-line bg-white text-muted hover:border-navy-700/40 hover:text-navy-800',
            )}
          >
            <input type="radio" name="icon" className="sr-only" checked={value === name} onChange={() => onChange(name)} aria-label={name.replaceAll('-', ' ')} />
            <Icon className="h-4 w-4" aria-hidden="true" />
          </label>
        ))}
      </div>
    </fieldset>
  )
}
