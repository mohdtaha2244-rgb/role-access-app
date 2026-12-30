import { useCallback, useEffect, useState } from 'react'
import { api } from './api'
import DeleteButton from './DeleteButton'
import { canGive } from './permissions'
import RolePicker from './RolePicker'

export default function UsersPage({ me, onError }) {
  const [users, setUsers] = useState(null)
  const [roles, setRoles] = useState([])
  const [message, setMessage] = useState(null)
  const [editing, setEditing] = useState(null) // { id, chosen } while the roles of one user are being changed
  const showError = useCallback((text) => setMessage({ error: true, text }), [])

  const load = useCallback(
    () => Promise.all([api.users(), api.roles()])
      .then(([allUsers, allRoles]) => {
        setUsers(allUsers)
        setRoles(allRoles)
      })
      .catch((e) => onError(e, showError)),
    [onError, showError],
  )
  useEffect(() => { load() }, [load])

  async function run(action, doneText) {
    try {
      await action()
      setMessage({ text: doneText })
      setEditing(null)
      await load()
    } catch (e) {
      onError(e, showError)
    }
  }

  const mayChange = (user) => !user.primaryAdmin && user.id !== me.id && user.roles.every((role) => canGive(me, role))

  return (
    <div className="columns">
      <section>
        <h1>Users</h1>
        <p className="hint">Everyone who can log in, and the roles they have.</p>
        {message && <p className={message.error ? 'message error' : 'message'} role="status">{message.text}</p>}
        {!users && !message && <p className="hint">Loading users…</p>}
        <ul className="list">
          {users?.map((user) => (
            <li key={user.id}>
              <div className="who">
                <strong>{user.fullName}</strong>
                {user.id === me.id && <span className="tag yours">You</span>}
                {user.primaryAdmin && <span className="tag protected">Protected, cannot be deleted</span>}
                <p>{user.username}</p>
              </div>
              <p className="can">{user.roles.map((role) => role.name).join(' · ')}</p>
              {mayChange(user) && editing?.id !== user.id && (
                <div className="actions">
                  <button className="button" aria-label={`Change roles of ${user.fullName}`}
                    onClick={() => setEditing({ id: user.id, chosen: user.roles.map((r) => r.id) })}>Change roles</button>
                  <DeleteButton name={user.fullName}
                    onDelete={() => run(() => api.deleteUser(user.id), `${user.fullName} was deleted.`)} />
                </div>
              )}
              {editing?.id === user.id && (
                <form className="edit" onSubmit={(event) => {
                  event.preventDefault()
                  run(() => api.changeRoles(user.id, editing.chosen), `The roles of ${user.fullName} were changed.`)
                }}>
                  <RolePicker me={me} roles={roles} chosen={editing.chosen} onChange={(chosen) => setEditing({ ...editing, chosen })} />
                  <button className="button main" disabled={!editing.chosen.length}>Save roles</button>
                  <button className="button" type="button" onClick={() => setEditing(null)}>Cancel</button>
                </form>
              )}
            </li>
          ))}
        </ul>
      </section>
      <AddUser me={me} roles={roles} onError={onError} onAdded={(user) => {
        setMessage({ text: `${user.fullName} was added and can log in now.` })
        load()
      }} />
    </div>
  )
}

const EMPTY = { fullName: '', username: '', password: '', roleIds: [] }

function AddUser({ me, roles, onAdded, onError }) {
  const [form, setForm] = useState(EMPTY)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (field) => (event) => setForm({ ...form, [field]: event.target.value })

  async function submit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      onAdded(await api.addUser(form))
      setForm(EMPTY)
    } catch (e) {
      onError(e, setError)
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>Add a user</h2>
      {error && <p className="message error" role="alert">{error}</p>}
      <label>Full name
        <input value={form.fullName} onChange={set('fullName')} maxLength={80} autoComplete="off" required />
      </label>
      <label>Username
        <input value={form.username} onChange={set('username')} minLength={3} maxLength={30} autoComplete="off" required />
      </label>
      <label>Password
        <input type="password" value={form.password} onChange={set('password')} minLength={8} maxLength={64} autoComplete="new-password" required />
        <small>8 characters or more</small>
      </label>
      <RolePicker me={me} roles={roles} chosen={form.roleIds} onChange={(roleIds) => setForm({ ...form, roleIds })} />
      <button className="button main" disabled={busy}>Add user</button>
    </form>
  )
}
