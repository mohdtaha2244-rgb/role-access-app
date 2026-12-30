import { useState } from 'react'

/** Asks once more before deleting, because a delete cannot be undone. */
export default function DeleteButton({ name, onDelete }) {
  const [asking, setAsking] = useState(false)
  const [busy, setBusy] = useState(false)

  async function confirm() {
    setBusy(true)
    await onDelete()
    setBusy(false)
    setAsking(false)
  }

  if (!asking) {
    return <button className="button danger" aria-label={`Delete ${name}`} onClick={() => setAsking(true)}>Delete</button>
  }
  return (
    <span className="confirm">
      Delete {name}?
      <button className="button danger solid" disabled={busy} onClick={confirm} autoFocus>Yes, delete</button>
      <button className="button" disabled={busy} onClick={() => setAsking(false)}>Cancel</button>
    </span>
  )
}
