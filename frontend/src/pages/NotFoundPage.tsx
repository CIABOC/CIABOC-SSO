import { Link } from 'react-router-dom'
import { EntryPage } from '../components/EntryPage'

export function NotFoundPage() {
  return (
    <EntryPage title="This page does not exist" intro="The address may be mistyped or out of date.">
      <Link to="/" className="btn btn-primary mt-6">Go to my applications</Link>
    </EntryPage>
  )
}
