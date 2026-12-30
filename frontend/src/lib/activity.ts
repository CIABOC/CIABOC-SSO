import {
  AppWindow, Ban, CircleCheck, CirclePower, KeyRound, LockKeyhole, LockKeyholeOpen, LogIn, LogOut, Pencil, Plus, ShieldCheck,
  Trash2, TriangleAlert, UserCog, type LucideIcon,
} from 'lucide-react'

/** The activity log in words. The backend stores only the names on the left (AuditAction.java). */
export const ACTIVITY: Record<string, { label: string; icon: LucideIcon; problem?: true }> = {
  SIGN_IN: { label: 'Signed in', icon: LogIn },
  SIGN_IN_FAILED: { label: 'Sign-in failed', icon: TriangleAlert, problem: true },
  ACCOUNT_LOCKED: { label: 'Account locked', icon: LockKeyhole, problem: true },
  SIGN_OUT: { label: 'Signed out', icon: LogOut },
  PASSWORD_CHANGED: { label: 'Changed own password', icon: KeyRound },
  APPLICATION_SIGN_IN: { label: 'Opened application', icon: AppWindow },
  APPLICATION_DENIED: { label: 'No access to application', icon: Ban, problem: true },

  ACCOUNT_CREATED: { label: 'Account created', icon: Plus },
  ACCOUNT_CHANGED: { label: 'Account details changed', icon: Pencil },
  ACCOUNT_ENABLED: { label: 'Account switched on', icon: CircleCheck },
  ACCOUNT_DISABLED: { label: 'Account switched off', icon: CirclePower },
  ACCOUNT_UNLOCKED: { label: 'Account unlocked', icon: LockKeyholeOpen },
  ACCOUNT_SIGNED_OUT: { label: 'Signed out by administrator', icon: LogOut },
  PASSWORD_RESET: { label: 'Password reset', icon: KeyRound },
  ACCESS_CHANGED: { label: 'Access changed', icon: UserCog },

  APPLICATION_CREATED: { label: 'Application connected', icon: Plus },
  APPLICATION_CHANGED: { label: 'Application changed', icon: Pencil },
  APPLICATION_ENABLED: { label: 'Application switched on', icon: CircleCheck },
  APPLICATION_DISABLED: { label: 'Application switched off', icon: CirclePower },
  APPLICATION_DELETED: { label: 'Application removed', icon: Trash2 },
  CLIENT_SECRET_CHANGED: { label: 'New client secret', icon: KeyRound },
  ROLE_CREATED: { label: 'Role created', icon: Plus },
  ROLE_CHANGED: { label: 'Role changed', icon: ShieldCheck },
  ROLE_DELETED: { label: 'Role deleted', icon: Trash2 },
  PERMISSION_CREATED: { label: 'Permission created', icon: Plus },
  PERMISSION_CHANGED: { label: 'Permission changed', icon: Pencil },
  PERMISSION_DELETED: { label: 'Permission deleted', icon: Trash2 },

  SIGN_OUT_UNDELIVERED: { label: 'Application missed a sign-out', icon: TriangleAlert, problem: true },
}
