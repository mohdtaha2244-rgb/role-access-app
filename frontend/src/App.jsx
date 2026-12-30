import { useCallback, useEffect, useState } from 'react'
import { api } from './api'
import LoginPage from './LoginPage'
import RolesPage from './RolesPage'
import UsersPage from './UsersPage'

export default function App() {
  const [me, setMe] = useState(undefined) // undefined = still checking, null = not logged in
  const [page, setPage] = useState('roles')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    api.me().then(setMe).catch((error) => {
      if (error.status !== 401) setNotice(error.message)
      setMe(null)
    })
  }, [])

  // Pages give their errors to this function. 401 means the login is over, so we go back to the login page.
  const handleError = useCallback((error, show) => {
    if (error.status === 401) {
      setNotice('Your session has ended. Please log in again.')
      setMe(null)
    } else {
      show(error.message)
    }
  }, [])

  function login(user) {
    setNotice('')
    setPage('roles')
    setMe(user)
  }

  async function logout() {
    try {
      await api.logout()
      setNotice('You are logged out.')
      setMe(null)
    } catch (error) {
      handleError(error, setNotice)
    }
  }

  if (me === undefined) return <p className="loading">Loading…</p>
  if (me === null) return <LoginPage notice={notice} onLogin={login} />

  const managesUsers = me.permissions.includes('MANAGE_USERS')
  return (
    <>
      <header className="topbar">
        <span className="brand">Role Access</span>
        {managesUsers && (
          <nav aria-label="Pages">
            <button aria-current={page === 'roles' ? 'page' : undefined} onClick={() => setPage('roles')}>Roles</button>
            <button aria-current={page === 'users' ? 'page' : undefined} onClick={() => setPage('users')}>Users</button>
          </nav>
        )}
        <div className="account">
          <span>{me.fullName}<small>{me.roles.join(', ')}</small></span>
          <button className="button on-dark" onClick={logout}>Log out</button>
        </div>
      </header>
      <main>
        {notice && <p className="message error" role="alert">{notice}</p>}
        {page === 'users' && managesUsers
          ? <UsersPage me={me} onError={handleError} />
          : <RolesPage me={me} onError={handleError} />}
      </main>
    </>
  )
}
