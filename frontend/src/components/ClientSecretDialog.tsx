import { CopyField, Modal } from './dialogs'

/** The only moment a client secret is visible: the SSO keeps just a hash of it. */
export function ClientSecretDialog({ clientId, secret, onClose }: { clientId: string; secret: string; onClose: () => void }) {
  return (
    <Modal title="Client secret" closable={false} onClose={onClose} onSubmit={onClose}
      footer={<button type="submit" className="btn btn-primary">I have saved it</button>}>
      <p>Enter these in the application's settings. The secret is shown only now; keep it like a password.</p>
      <CopyField label="Client ID" value={clientId} />
      <CopyField label="Client secret" value={secret} />
    </Modal>
  )
}
