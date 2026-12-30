import { api } from './client'
import type {
  AccessRequest, Account, AccountDetails, AccountStatus, ApplicationDetails, ApplicationForm, ApplicationSummary, AuditEntry,
  AuditKind, CatalogEntry, Me, MyAccount, Overview, Person, PortalTile,
} from './types'

const data = <T>(request: Promise<{ data: T }>) => request.then((response) => response.data)

export const auth = {
  session: () => data<{ account: Me | null }>(api.get('/auth/session')).then((session) => session.account),
  login: (username: string, password: string) =>
    data<{ account: Me }>(api.post('/auth/login', { username, password })).then((session) => session.account),
  logout: () => data<void>(api.post('/auth/logout')),
  application: (clientId: string) =>
    data<{ name: string; icon: string; enabled: boolean }>(api.get('/auth/application', { params: { clientId } })),
}

export const portal = {
  applications: () => data<PortalTile[]>(api.get('/portal/applications')),
}

export const myAccount = {
  get: () => data<MyAccount>(api.get('/account')),
  changePassword: (newPassword: string, currentPassword?: string) =>
    data<void>(api.post('/account/password', { newPassword, currentPassword })),
}

export const overview = () => data<Overview>(api.get('/admin/overview'))

export const accounts = {
  list: (filter: { search: string; status: AccountStatus; applicationId: string; page: number; size: number }) =>
    data<{ accounts: Account[]; total: number }>(
      api.get('/admin/accounts', { params: { ...filter, applicationId: filter.applicationId || undefined } }),
    ),
  get: (id: string) => data<Account>(api.get(`/admin/accounts/${id}`)),
  create: (details: AccountDetails, access: AccessRequest[]) =>
    data<{ id: string; temporaryPassword: string }>(api.post('/admin/accounts', { details, access })),
  update: (id: string, details: AccountDetails) => data<Account>(api.put(`/admin/accounts/${id}`, details)),
  changeAccess: (id: string, access: AccessRequest[]) => data<Account>(api.put(`/admin/accounts/${id}/access`, { access })),
  setEnabled: (id: string, enabled: boolean) => data<Account>(api.post(`/admin/accounts/${id}/status`, { enabled })),
  resetPassword: (id: string) =>
    data<{ temporaryPassword: string }>(api.post(`/admin/accounts/${id}/reset-password`)).then((r) => r.temporaryPassword),
  unlock: (id: string) => data<Account>(api.post(`/admin/accounts/${id}/unlock`)),
  signOut: (id: string) => data<void>(api.post(`/admin/accounts/${id}/sign-out`)),
}

export const catalog = () => data<CatalogEntry[]>(api.get('/admin/catalog'))

export interface RoleForm { code: string; name: string; description: string; permissionIds: string[] }
export interface PermissionForm { code: string; name: string; description: string }

export const applications = {
  list: () => data<ApplicationSummary[]>(api.get('/admin/applications')),
  get: (id: string) => data<ApplicationDetails>(api.get(`/admin/applications/${id}`)),
  people: (id: string) => data<Person[]>(api.get(`/admin/applications/${id}/people`)),
  create: (form: ApplicationForm) => data<{ id: string; clientSecret: string | null }>(api.post('/admin/applications', form)),
  update: (id: string, form: ApplicationForm) => data<ApplicationDetails>(api.put(`/admin/applications/${id}`, form)),
  setEnabled: (id: string, enabled: boolean) => data<ApplicationDetails>(api.post(`/admin/applications/${id}/status`, { enabled })),
  newSecret: (id: string) =>
    data<{ clientSecret: string }>(api.post(`/admin/applications/${id}/secret`)).then((r) => r.clientSecret),
  remove: (id: string) => data<void>(api.delete(`/admin/applications/${id}`)),
  /** Creates the item when there is no id yet */
  saveRole: (id: string, roleId: string | null, form: RoleForm) =>
    data<ApplicationDetails>(roleId ? api.put(`/admin/applications/${id}/roles/${roleId}`, form) : api.post(`/admin/applications/${id}/roles`, form)),
  removeRole: (id: string, roleId: string) => data<ApplicationDetails>(api.delete(`/admin/applications/${id}/roles/${roleId}`)),
  savePermission: (id: string, permissionId: string | null, form: PermissionForm) =>
    data<ApplicationDetails>(permissionId
      ? api.put(`/admin/applications/${id}/permissions/${permissionId}`, form)
      : api.post(`/admin/applications/${id}/permissions`, form)),
  removePermission: (id: string, permissionId: string) =>
    data<ApplicationDetails>(api.delete(`/admin/applications/${id}/permissions/${permissionId}`)),
}

export const audit = (filter: { kind: AuditKind; search: string; from: string; to: string; accountId?: string; before?: number; size?: number }) =>
  data<{ entries: AuditEntry[]; more: boolean }>(
    api.get('/admin/audit', { params: { ...filter, from: filter.from || undefined, to: filter.to || undefined } }),
  )
