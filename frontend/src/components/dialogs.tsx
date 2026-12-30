import { Check, Copy } from 'lucide-react'
import { useLayoutEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { useSubmit } from '../lib/hooks'
import { Alert, cn, Spinner } from './ui'

/**
 * A pop-up. The browser's own <dialog> keeps the keyboard inside it, closes it with Escape and returns to the button
 * that opened it. Show it by rendering it, hide it by not rendering it.
 */
export function Modal({ title, onClose, onSubmit, children, footer, wide, closable = true }: {
  title: string
  onClose: () => void
  onSubmit?: () => void
  children: ReactNode
  footer: ReactNode
  wide?: boolean
  /** false when the content is shown only once, so that Escape does not lose it */
  closable?: boolean
}) {
  const dialog = useRef<HTMLDialogElement>(null)

  useLayoutEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSubmit?.()
  }

  return (
    <dialog
      ref={dialog}
      aria-label={title}
      closedby={closable ? 'closerequest' : 'none'}
      onCancel={(event) => {
        event.preventDefault()
        if (closable) onClose()
      }}
      className={cn(
        'mx-auto mb-auto mt-[10vh] max-h-[85vh] w-[calc(100%-2rem)] overflow-y-auto rounded-xl bg-white text-ink shadow-2xl',
        'backdrop:bg-navy-950/50',
        wide ? 'max-w-2xl' : 'max-w-lg',
      )}
    >
      <form onSubmit={submit} noValidate>
        <h2 className="border-b border-line px-6 py-4 text-lg font-semibold text-navy-900">{title}</h2>
        <div className="space-y-5 px-6 py-5 text-sm">{children}</div>
        <div className="flex flex-wrap justify-end gap-3 border-t border-line bg-page/60 px-6 py-4">{footer}</div>
      </form>
    </dialog>
  )
}

/** Asks before something that signs people out or cannot be undone, runs it, and shows what went wrong. */
export function ConfirmDialog<T>({ title, children, confirm, danger, action, onDone, onClose }: {
  title: string
  children: ReactNode
  confirm: string
  danger?: boolean
  action: () => Promise<T>
  onDone: (result: T) => void
  onClose: () => void
}) {
  const { busy, problem, submit } = useSubmit()
  return (
    <Modal
      title={title}
      onClose={onClose}
      onSubmit={() => submit(action, onDone)}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={onClose}>Cancel</button>
          <button type="submit" className={cn('btn', danger ? 'btn-danger' : 'btn-primary')} disabled={busy}>
            {busy && <Spinner />} {confirm}
          </button>
        </>
      }
    >
      {problem && <Alert tone="error">{problem.message}</Alert>}
      <div className="space-y-2">{children}</div>
    </Modal>
  )
}

/** A value to be copied by hand into another program. */
export function CopyField({ label, value, prominent }: { label: string; value: string; prominent?: boolean }) {
  const input = useRef<HTMLInputElement>(null)
  const [copied, setCopied] = useState(false)

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(value)
    } catch {
      // Browsers allow the clipboard only over HTTPS or on localhost; the older way works everywhere.
      input.current?.select()
      document.execCommand('copy')
    }
    setCopied(true)
    window.setTimeout(() => setCopied(false), 2000)
  }

  return (
    <div>
      <p className="label">{label}</p>
      <div className="flex gap-2">
        <input
          ref={input}
          readOnly
          aria-label={label}
          value={value}
          onFocus={(e) => e.target.select()}
          className={cn('input min-w-0 flex-1 bg-page font-mono', prominent ? 'text-base font-semibold tracking-wide' : 'text-[13px]')}
        />
        <button type="button" onClick={() => void copy()} className="btn btn-secondary w-24 shrink-0 px-3" aria-label={`Copy ${label.toLowerCase()}`}>
          {copied ? <Check className="h-4 w-4 text-emerald-700" aria-hidden="true" /> : <Copy className="h-4 w-4" aria-hidden="true" />}
          {copied ? 'Copied' : 'Copy'}
        </button>
      </div>
    </div>
  )
}
