import { useCallback, useEffect, useRef, useState } from 'react'
import { toProblem, type ApiProblem } from '../api/client'

/**
 * Loads data when the page opens and again whenever `load` changes, so pass a function from useCallback. While
 * reloading, the previous data stays visible. A slow older answer never replaces a newer one.
 */
export function useLoad<T>(load: () => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [problem, setProblem] = useState<ApiProblem | null>(null)
  const [loading, setLoading] = useState(true)
  const latest = useRef(0)

  const reload = useCallback(async () => {
    const run = ++latest.current
    setLoading(true)
    try {
      const loaded = await load()
      if (run !== latest.current) return
      setData(loaded)
      setProblem(null)
    } catch (error) {
      if (run !== latest.current) return
      setProblem(toProblem(error))
    }
    setLoading(false)
  }, [load])

  useEffect(() => {
    void reload()
    return () => {
      latest.current++
    }
  }, [reload])

  return { data, setData, problem, loading, reload }
}

/** Sends one request at a time and keeps what went wrong, for the form to show. */
export function useSubmit() {
  const [busy, setBusy] = useState(false)
  const [problem, setProblem] = useState<ApiProblem | null>(null)

  // Long forms: bring the first field with an error into view.
  useEffect(() => {
    if (problem) document.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  }, [problem])

  const submit = useCallback(async <T,>(request: () => Promise<T>, done: (result: T) => void) => {
    setBusy(true)
    setProblem(null)
    let result: T
    try {
      result = await request()
    } catch (error) {
      setProblem(toProblem(error))
      return
    } finally {
      setBusy(false)
    }
    done(result)
  }, [])

  return { busy, problem, setProblem, submit }
}

/** The value, but only after it has stopped changing for a moment: for search boxes. */
export function useSettled<T>(value: T, milliseconds = 250): T {
  const [settled, setSettled] = useState(value)
  useEffect(() => {
    const timer = window.setTimeout(() => setSettled(value), milliseconds)
    return () => window.clearTimeout(timer)
  }, [value, milliseconds])
  return settled
}
