// All calls to the Java backend go through here.

export class ApiError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

function csrfToken() {
  const cookie = document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))
  return cookie ? decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) : ''
}

async function call(method, path, body) {
  let response
  try {
    // Logging out removes the token. Any GET brings a new one, so the next login works at once.
    if (method !== 'GET' && !csrfToken()) await fetch('/api/me')
    response = await fetch('/api' + path, {
      method,
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrfToken() },
      body: body && JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'The server cannot be reached. Is the backend running?')
  }
  const text = await response.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    // not JSON: the general message below is used
  }
  if (!response.ok) {
    throw new ApiError(response.status, data?.error ?? 'Something went wrong. Please try again.')
  }
  return data
}

export const api = {
  me: () => call('GET', '/me'),
  login: (username, password) => call('POST', '/login', { username, password }),
  logout: () => call('POST', '/logout'),
  roles: () => call('GET', '/roles'),
  addRole: (role) => call('POST', '/roles', role),
  deleteRole: (id) => call('DELETE', `/roles/${id}`),
  users: () => call('GET', '/users'),
  addUser: (user) => call('POST', '/users', user),
  changeRoles: (id, roleIds) => call('PUT', `/users/${id}/roles`, { roleIds }),
  deleteUser: (id) => call('DELETE', `/users/${id}`),
}
