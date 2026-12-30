import { KeyRound, Pencil, Plus, ShieldCheck, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { applications } from '../api/endpoints'
import type { ApplicationDetails, Permission, Role } from '../api/types'
import { suggestRoleCode } from '../lib/access'
import { plural } from '../lib/format'
import { useSubmit } from '../lib/hooks'
import { ConfirmDialog, Modal } from './dialogs'
import { RowButton, TextField } from './forms'
import { useToast } from './Toast'
import { Alert, Badge, Empty, SectionTitle, Spinner } from './ui'

type Editing =
  | { what: 'role' | 'delete-role'; role: Role | null }
  | { what: 'permission' | 'delete-permission'; permission: Permission | null }

/**
 * The roles of one application and the permissions they are made of. The SSO's own permissions are part of its program,
 * so there only the roles can be changed.
 */
export function RolesAndPermissions({ details, onChange }: { details: ApplicationDetails; onChange: (details: ApplicationDetails) => void }) {
  const notify = useToast()
  const [editing, setEditing] = useState<Editing | null>(null)
  const { application } = details
  const close = () => setEditing(null)
  const saved = (message: string) => (updated: ApplicationDetails) => {
    onChange(updated)
    close()
    notify(message)
  }

  return (
    <div className="space-y-6">
      <section className="card overflow-hidden">
        <div className="px-6 pt-6">
          <SectionTitle icon={ShieldCheck} note="Every person has exactly one role in the application. Single permissions can be added on their account."
            aside={<AddButton onClick={() => setEditing({ what: 'role', role: null })}>New role</AddButton>}>
            Roles
          </SectionTitle>
        </div>
        <ul className="divide-y divide-line border-t border-line">
          {application.roles.map((role) => (
            <li key={role.id} className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3 px-6 py-4">
              <div className="min-w-0 flex-1 basis-80">
                <p className="flex flex-wrap items-center gap-2 text-sm font-semibold text-ink">
                  {role.name} <Code>{role.code}</Code> {role.systemRole && <Badge tone="neutral">Fixed</Badge>}
                </p>
                {role.description && <p className="mt-0.5 text-sm text-muted">{role.description}</p>}
                <ul className="mt-2 flex flex-wrap gap-1.5">
                  {application.permissions.filter(({ id }) => role.permissionIds.includes(id)).map((permission) => (
                    <li key={permission.id} className="rounded-md bg-soft-50 px-2 py-0.5 text-xs text-navy-800">{permission.name}</li>
                  ))}
                  {role.permissionIds.length === 0 && <li className="text-xs text-muted">No permissions, only signing in</li>}
                </ul>
              </div>
              <div className="flex items-center gap-1">
                <span className="mr-2 text-xs text-muted">{plural(role.people, 'person', 'people')}</span>
                {!role.systemRole && (
                  <RowActions name={role.name} onEdit={() => setEditing({ what: 'role', role })} onDelete={() => setEditing({ what: 'delete-role', role })} />
                )}
              </div>
            </li>
          ))}
        </ul>
      </section>

      <section className="card overflow-hidden">
        <div className="px-6 pt-6">
          <SectionTitle icon={KeyRound}
            note={application.builtIn ? 'These belong to the SSO and cannot be changed.' : 'What the application asks about before it lets somebody do something. The code must be known to the application.'}
            aside={!application.builtIn && <AddButton onClick={() => setEditing({ what: 'permission', permission: null })}>New permission</AddButton>}>
            Permissions
          </SectionTitle>
        </div>
        {application.permissions.length === 0 && <Empty title="No permissions yet">Without permissions, the application can still tell people apart by their role.</Empty>}
        <ul className="divide-y divide-line border-t border-line">
          {application.permissions.map((permission) => (
            <li key={permission.id} className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2 px-6 py-3">
              <div className="min-w-0">
                <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-ink">{permission.name} <Code>{permission.code}</Code></p>
                {permission.description && <p className="text-xs text-muted">{permission.description}</p>}
              </div>
              {!application.builtIn && (
                <div className="flex gap-1">
                  <RowActions name={permission.name} onEdit={() => setEditing({ what: 'permission', permission })} onDelete={() => setEditing({ what: 'delete-permission', permission })} />
                </div>
              )}
            </li>
          ))}
        </ul>
      </section>

      {editing?.what === 'role' && <RoleDialog details={details} role={editing.role} onSaved={saved('The role was saved.')} onClose={close} />}
      {editing?.what === 'permission' && (
        <PermissionDialog applicationId={application.id} permission={editing.permission} onSaved={saved('The permission was saved.')} onClose={close} />
      )}
      {editing?.what === 'delete-role' && editing.role && (
        <DeleteDialog name={editing.role.name} action={() => applications.removeRole(application.id, editing.role!.id)} onDone={saved('The role was deleted.')} onClose={close} />
      )}
      {editing?.what === 'delete-permission' && editing.permission && (
        <DeleteDialog name={editing.permission.name} action={() => applications.removePermission(application.id, editing.permission!.id)}
          onDone={saved('The permission was deleted.')} onClose={close} />
      )}
    </div>
  )
}

function Code({ children }: { children: string }) {
  return <code className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[11px] font-normal text-slate-700">{children}</code>
}

function AddButton({ onClick, children }: { onClick: () => void; children: string }) {
  return (
    <button type="button" className="btn btn-secondary btn-small" onClick={onClick}>
      <Plus className="h-3.5 w-3.5" aria-hidden="true" /> {children}
    </button>
  )
}

function RowActions({ name, onEdit, onDelete }: { name: string; onEdit: () => void; onDelete: () => void }) {
  return (
    <>
      <RowButton onClick={onEdit} aria-label={`Edit ${name}`}><Pencil className="h-3.5 w-3.5" aria-hidden="true" /> Edit</RowButton>
      <RowButton tone="danger" onClick={onDelete} aria-label={`Delete ${name}`}><Trash2 className="h-3.5 w-3.5" aria-hidden="true" /> Delete</RowButton>
    </>
  )
}

function DeleteDialog({ name, ...dialog }: {
  name: string
  action: () => Promise<ApplicationDetails>
  onDone: (details: ApplicationDetails) => void
  onClose: () => void
}) {
  return (
    <ConfirmDialog title={`Delete "${name}"?`} confirm="Delete" danger {...dialog}>
      <p>This cannot be undone. It is refused while anybody still uses it.</p>
    </ConfirmDialog>
  )
}

function DialogButtons({ busy, onClose }: { busy: boolean; onClose: () => void }) {
  return (
    <>
      <button type="button" className="btn btn-secondary" onClick={onClose}>Cancel</button>
      <button type="submit" className="btn btn-primary" disabled={busy}>{busy && <Spinner />} Save</button>
    </>
  )
}

function RoleDialog({ details, role, onSaved, onClose }: {
  details: ApplicationDetails
  role: Role | null
  onSaved: (details: ApplicationDetails) => void
  onClose: () => void
}) {
  const { application } = details
  const { busy, problem, submit } = useSubmit()
  const [name, setName] = useState(role?.name ?? '')
  const [typedCode, setTypedCode] = useState<string | null>(role?.code ?? null)
  const [description, setDescription] = useState(role?.description ?? '')
  const [permissionIds, setPermissionIds] = useState<string[]>(role?.permissionIds ?? [])
  const code = typedCode ?? suggestRoleCode(name)

  const toggle = (id: string) => setPermissionIds((ids) => (ids.includes(id) ? ids.filter((one) => one !== id) : [...ids, id]))
  return (
    <Modal title={role ? `Edit role "${role.name}"` : 'New role'} wide onClose={onClose}
      onSubmit={() => void submit(() => applications.saveRole(application.id, role?.id ?? null, { name, code, description, permissionIds }), onSaved)}
      footer={<DialogButtons busy={busy} onClose={onClose} />}>
      {problem && <Alert tone="error">{problem.message}</Alert>}
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField id="role-name" label="Name" required autoFocus maxLength={100} value={name} onChange={setName} error={problem?.fields.name} />
        <TextField id="role-code" label="Code" required spellCheck={false} maxLength={50} value={code} onChange={setTypedCode} error={problem?.fields.code}
          disabled={role !== null} hint={role ? 'Fixed, because the application may rely on it.' : 'What the application receives. It cannot be changed later.'} />
      </div>
      <TextField id="role-description" label="Description" maxLength={300} value={description} onChange={setDescription} error={problem?.fields.description} />
      <fieldset>
        <legend className="label">Permissions</legend>
        {application.permissions.length === 0 && <p className="text-muted">This application has no permissions yet.</p>}
        <div className="grid gap-x-6 gap-y-2.5 sm:grid-cols-2">
          {application.permissions.map((permission) => (
            <label key={permission.id} className="flex cursor-pointer items-start gap-2.5">
              <input type="checkbox" className="mt-0.5 h-4 w-4 shrink-0 accent-navy-800" checked={permissionIds.includes(permission.id)} onChange={() => toggle(permission.id)} />
              <span>{permission.name}<span className="block text-xs text-muted">{permission.description}</span></span>
            </label>
          ))}
        </div>
      </fieldset>
      {role !== null && role.people > 0 && (
        <Alert tone="info">
          {plural(role.people, 'person has', 'people have')} this role. When you change its permissions, they are signed out
          of the application and get the new ones at the next sign-in.
        </Alert>
      )}
    </Modal>
  )
}

function PermissionDialog({ applicationId, permission, onSaved, onClose }: {
  applicationId: string
  permission: Permission | null
  onSaved: (details: ApplicationDetails) => void
  onClose: () => void
}) {
  const { busy, problem, submit } = useSubmit()
  const [name, setName] = useState(permission?.name ?? '')
  const [code, setCode] = useState(permission?.code ?? '')
  const [description, setDescription] = useState(permission?.description ?? '')
  return (
    <Modal title={permission ? `Edit permission "${permission.name}"` : 'New permission'} onClose={onClose}
      onSubmit={() => void submit(() => applications.savePermission(applicationId, permission?.id ?? null, { name, code, description }), onSaved)}
      footer={<DialogButtons busy={busy} onClose={onClose} />}>
      {problem && <Alert tone="error">{problem.message}</Alert>}
      <TextField id="permission-name" label="Name" required autoFocus maxLength={100} value={name} onChange={setName} error={problem?.fields.name}
        hint="For the administrator, for example View reports." />
      <TextField id="permission-code" label="Code" required spellCheck={false} maxLength={80} value={code} onChange={setCode} error={problem?.fields.code}
        disabled={permission !== null} hint={permission ? 'Fixed, because the application relies on it.' : 'What the application checks, for example reports.view. It cannot be changed later.'} />
      <TextField id="permission-description" label="Description" maxLength={300} value={description} onChange={setDescription} error={problem?.fields.description} />
    </Modal>
  )
}
