import { useState } from 'react'
import { api } from './api'

export default function LoginPage({ notice, onLogin }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      onLogin(await api.login(username, password))
    } catch (e) {
      setError(e.message)
      setPassword('')
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <form className="panel" onSubmit={submit}>
        <h1>Log in</h1>
        <p className="hint">Use the username and password you were given.</p>
        {error ? <p className="message error" role="alert">{error}</p>
          : notice && <p className="message" role="status">{notice}</p>}
        <label>Username
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" autoFocus required />
        </label>
        <label>Password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required />
        </label>
        <button className="button main" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</button>
      </form>
    </main>
  )
}
