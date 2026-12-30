import { AlertTriangle, CheckCircle2, X } from 'lucide-react'
import { createContext, useCallback, useContext, useState, type ReactNode } from 'react'
import { cn } from './ui'

type Notify = (message: string, tone?: 'success' | 'error') => void

const ToastContext = createContext<Notify | null>(null)

/** Short confirmations in the corner that disappear by themselves. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<{ id: number; tone: 'success' | 'error'; message: string }[]>([])

  const dismiss = useCallback((id: number) => setToasts((all) => all.filter((toast) => toast.id !== id)), [])

  const notify = useCallback<Notify>((message, tone = 'success') => {
    const id = Date.now() + Math.random()
    setToasts((all) => [...all, { id, tone, message }])
    window.setTimeout(() => dismiss(id), tone === 'error' ? 8000 : 4500)
  }, [dismiss])

  return (
    <ToastContext.Provider value={notify}>
      {children}
      <div className="pointer-events-none fixed bottom-5 right-5 z-50 flex w-[calc(100%-2.5rem)] max-w-sm flex-col gap-2" aria-live="polite">
        {toasts.map(({ id, tone, message }) => (
          <div
            key={id}
            className={cn(
              'pointer-events-auto flex items-start gap-3 rounded-lg border bg-white px-4 py-3 text-sm shadow-lg',
              tone === 'success' ? 'border-emerald-200' : 'border-red-200',
            )}
          >
            {tone === 'success'
              ? <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
              : <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />}
            <p className="flex-1 text-ink">{message}</p>
            <button type="button" onClick={() => dismiss(id)} className="text-muted hover:text-ink" aria-label="Dismiss">
              <X className="h-4 w-4" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}

export function useToast(): Notify {
  const notify = useContext(ToastContext)
  if (!notify) throw new Error('useToast must be used inside ToastProvider')
  return notify
}
