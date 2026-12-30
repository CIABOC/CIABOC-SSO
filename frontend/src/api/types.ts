export type SsoPermission =
  | 'accounts.view' | 'accounts.manage' | 'applications.manage' | 'audit.view' | 'administrators.manage'

export interface Me {
  id: string
  username: string
  fullName: string
  mustChangePassword: boolean
  roleName: string | null
  permissions: SsoPermission[]
}

export interface PortalTile {
  id: string
  name: string
  description: string | null
  icon: string
  /** null when the person has no access */
  launchUrl: string | null
  roleName: string | null
  lastOpenedAt: string | null
}

export interface MyAccount {
  username: string
  fullName: string
  email: string | null
  roleName: string | null
  signedInAt: string
}

export interface AccountDetails {
  username: string
  fullName: string
  email: string
}

export interface AccessRequest {
  applicationId: string
  roleId: string
  extraPermissionIds: string[]
}

export interface AccessView extends AccessRequest {
  clientId: string
  applicationName: string
  icon: string
  roleName: string
}

export interface Account {
  id: string
  username: string
  fullName: string
  email: string | null
  enabled: boolean
  locked: boolean
  mustChangePassword: boolean
  lastSignInAt: string | null
  createdAt: string
  access: AccessView[]
}

export type AccountStatus = 'ALL' | 'ACTIVE' | 'DISABLED' | 'LOCKED' | 'NEVER_SIGNED_IN'

export interface Permission {
  id: string
  code: string
  name: string
  description: string | null
}

export interface Role {
  id: string
  code: string
  name: string
  description: string | null
  systemRole: boolean
  permissionIds: string[]
  people: number
}

export interface CatalogEntry {
  id: string
  clientId: string
  name: string
  description: string | null
  icon: string
  enabled: boolean
  builtIn: boolean
  roles: Role[]
  permissions: Permission[]
}

export interface ApplicationSummary {
  id: string
  clientId: string
  name: string
  description: string | null
  icon: string
  enabled: boolean
  builtIn: boolean
  people: number
  roles: number
  signOutFailing: boolean
}

export type ClientType = 'WEB' | 'PUBLIC'

export interface ApplicationDetails {
  application: CatalogEntry
  clientType: ClientType
  issuer: string
  launchUrl: string | null
  redirectUris: string[]
  signOutUris: string[]
  backchannelLogoutUrl: string | null
  signOutDeliveredAt: string | null
  signOutFailedAt: string | null
  signOutError: string | null
}

export interface ApplicationForm {
  clientId: string
  clientType: ClientType
  name: string
  description: string
  icon: string
  launchUrl: string
  redirectUris: string[]
  signOutUris: string[]
  backchannelLogoutUrl: string
}

export interface Person {
  accountId: string
  fullName: string
  username: string
  enabled: boolean
  roleName: string
  lastOpenedAt: string | null
}

export type AuditKind = 'ALL' | 'SIGN_INS' | 'CHANGES' | 'PROBLEMS'

export interface AuditEntry {
  id: number
  occurredAt: string
  action: string
  actorId: string | null
  actorName: string | null
  accountId: string | null
  accountName: string | null
  applicationName: string | null
  detail: string | null
  ipAddress: string | null
}

export interface Overview {
  accounts: { total: number; active: number; disabled: number; locked: number; neverSignedIn: number }
  days: { date: string; signIns: number; failed: number }[]
  applications: { id: string; name: string; icon: string; enabled: boolean; people: number; signIns: number; signOutFailing: boolean }[]
  recent: AuditEntry[]
}
