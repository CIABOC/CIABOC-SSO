import { Eye, EyeOff, Search } from 'lucide-react'
import { useState, type ComponentPropsWithoutRef, type ReactNode } from 'react'
import { cn } from './ui'

interface FieldProps {
  id: string
  label: string
  required?: boolean
  hint?: ReactNode
  error?: string
}

/** Label, control, and below it either the explanation or what is wrong with the value. */
export function FormField({ id, label, required, hint, error, children }: FieldProps & { children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="label">
        {label}
        {!required && <span className="ml-1.5 font-normal text-muted">optional</span>}
      </label>
      {children}
      {error ? (
        <p id={`${id}-note`} role="alert" className="mt-1.5 text-xs font-medium text-red-700">{error}</p>
      ) : (
        hint && <p id={`${id}-note`} className="mt-1.5 text-xs text-muted">{hint}</p>
      )}
    </div>
  )
}

const control = ({ id, hint, error }: FieldProps) => ({
  id,
  className: cn('input', error && 'input-error'),
  'aria-invalid': error ? (true as const) : undefined,
  'aria-describedby': error || hint ? `${id}-note` : undefined,
})

interface TextFieldProps extends FieldProps, Omit<ComponentPropsWithoutRef<'input'>, 'id' | 'onChange' | 'value' | 'required'> {
  value: string
  onChange: (value: string) => void
}

export function TextField({ value, onChange, label, required, hint, error, id, ...input }: TextFieldProps) {
  const field = { id, label, required, hint, error }
  return (
    <FormField {...field}>
      <input type="text" autoComplete="off" {...input} {...control(field)} value={value} onChange={(e) => onChange(e.target.value)} />
    </FormField>
  )
}

/** For lists with one value per line, and for longer texts. */
export function TextArea({ value, onChange, rows = 3, ...field }: FieldProps & { value: string; onChange: (value: string) => void; rows?: number }) {
  return (
    <FormField {...field}>
      <textarea {...control(field)} rows={rows} spellCheck={false} value={value} onChange={(e) => onChange(e.target.value)} />
    </FormField>
  )
}

export function SelectField({ value, onChange, children, disabled, ...field }: FieldProps & {
  value: string
  onChange: (value: string) => void
  children: ReactNode
  disabled?: boolean
}) {
  return (
    <FormField {...field}>
      <select {...control(field)} value={value} disabled={disabled} onChange={(e) => onChange(e.target.value)}>
        {children}
      </select>
    </FormField>
  )
}

export function PasswordField({ value, onChange, autoFocus, autoComplete, disabled, ...field }: FieldProps & {
  value: string
  onChange: (value: string) => void
  autoComplete: 'current-password' | 'new-password'
  autoFocus?: boolean
  disabled?: boolean
}) {
  const [shown, setShown] = useState(false)
  const props = control(field)
  return (
    <FormField {...field}>
      <div className="relative">
        <input
          {...props}
          className={cn(props.className, 'pr-11')}
          type={shown ? 'text' : 'password'}
          autoComplete={autoComplete}
          autoFocus={autoFocus}
          disabled={disabled}
          value={value}
          onChange={(e) => onChange(e.target.value)}
        />
        <button
          type="button"
          onClick={() => setShown((v) => !v)}
          className="absolute right-1.5 top-1/2 -translate-y-1/2 rounded p-2 text-muted hover:text-navy-800"
          aria-label={shown ? 'Hide password' : 'Show password'}
          aria-pressed={shown}
        >
          {shown ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
    </FormField>
  )
}

export function Switch({ id, checked, onChange, disabled, label }: {
  id: string
  checked: boolean
  onChange: (value: boolean) => void
  disabled?: boolean
  /** Read to screen-reader users; the visible text stands next to the switch */
  label: string
}) {
  return (
    <button
      id={id}
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={cn(
        'relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors disabled:cursor-not-allowed disabled:opacity-60',
        checked ? 'bg-emerald-600' : 'bg-slate-300',
      )}
    >
      <span className={cn('inline-block h-5 w-5 rounded-full bg-white shadow transition-transform', checked ? 'translate-x-[22px]' : 'translate-x-0.5')} />
    </button>
  )
}

export function SearchBox({ value, onChange, placeholder }: { value: string; onChange: (value: string) => void; placeholder: string }) {
  return (
    <div className="relative w-full sm:w-72">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted" aria-hidden="true" />
      <input
        type="search"
        className="input py-2 pl-9 text-sm"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        aria-label={placeholder}
      />
    </div>
  )
}

/** A small filter above a table; its label is read out but not shown. */
export function FilterSelect({ label, value, onChange, children }: {
  label: string
  value: string
  onChange: (value: string) => void
  children: ReactNode
}) {
  return (
    <select aria-label={label} className="input w-auto py-2 text-sm" value={value} onChange={(e) => onChange(e.target.value)}>
      {children}
    </select>
  )
}

/** Small button in a table row. */
export function RowButton({ tone = 'default', className, ...button }: { tone?: 'default' | 'danger' } & ComponentPropsWithoutRef<'button'>) {
  return (
    <button
      type="button"
      {...button}
      className={cn(
        'inline-flex items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-40',
        tone === 'danger' ? 'text-red-700 hover:bg-red-50' : 'text-navy-800 hover:bg-soft-50',
        className,
      )}
    />
  )
}
