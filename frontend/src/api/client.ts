import axios, { type AxiosError } from 'axios'

/**
 * Every request to the backend goes through here. The session is an HttpOnly cookie the pages cannot read. Requests
 * that change something also need the CSRF token: Axios copies it from the cookie into the header.
 */
export const api = axios.create({
  baseURL: '/api',
  xsrfCookieName: 'SSO-XSRF-TOKEN',
  xsrfHeaderName: 'X-SSO-XSRF-TOKEN',
  timeout: 20000,
})

const hasCsrfCookie = () => document.cookie.split('; ').some((cookie) => cookie.startsWith('SSO-XSRF-TOKEN='))

api.interceptors.request.use(async (config) => {
  if (config.method !== 'get' && !hasCsrfCookie()) {
    await axios.get('/api/auth/csrf')
  }
  return config
})

let onSessionEnded: (() => void) | null = null

/** Called when the backend says nobody is signed in any more, for example after 30 minutes without activity. */
export function setSessionEndedHandler(handler: (() => void) | null) {
  onSessionEnded = handler
}

api.interceptors.response.use(undefined, (error: AxiosError) => {
  if (error.response?.status === 401 && !error.config?.url?.startsWith('/auth/')) {
    onSessionEnded?.()
  }
  return Promise.reject(error)
})

export interface ApiProblem {
  status: number | null
  message: string
  /** Messages for single fields, by field name */
  fields: Record<string, string>
}

/** Turns anything that went wrong into words the person at the screen can act on. */
export function toProblem(error: unknown): ApiProblem {
  if (!axios.isAxiosError(error)) {
    return { status: null, message: 'Something went wrong. Reload the page and try again.', fields: {} }
  }
  if (!error.response) {
    return { status: null, message: 'The server cannot be reached. Check the network connection and try again.', fields: {} }
  }
  const body = (error.response.data ?? {}) as { message?: string; fields?: Record<string, string> }
  return {
    status: error.response.status,
    message: body.message ?? 'The request failed. Try again.',
    fields: Object.fromEntries(Object.entries(body.fields ?? {}).map(([name, message]) => [name.replace(/^details\./, ''), message])),
  }
}
