import { createContext, useContext, useEffect, useState } from 'react'
import { errorMessage, request } from '../api/client'

const AuthContext = createContext(null)

/** Восстанавливает профиль из серверной сессии и передаёт его защищённым маршрутам. */
export function AuthProvider({ children }) {
  const [state, setState] = useState({ user: null, loading: true, error: '' })
  async function refresh() {
    setState((previous) => ({ ...previous, loading: true, error: '' }))
    try {
      const user = await request('/auth/me')
      setState({ user, loading: false, error: '' })
    } catch (error) {
      setState({ user: null, loading: false, error: error.response?.status === 401 ? '' : errorMessage(error) })
    }
  }

  useEffect(() => {
    refresh()
    function ended() {
      setState({ user: null, loading: false, error: 'Сессия завершилась. Войдите снова.' })
    }
    // API-клиент сообщает, что защищённый запрос больше не авторизован.
    window.addEventListener('cleanflow-session-ended', ended)
    return () => window.removeEventListener('cleanflow-session-ended', ended)
  }, [])

  const setUser = (user) => setState({ user, loading: false, error: '' })
  const login = async (data) => setUser(await request('/auth/login', { method: 'POST', data }))
  const logout = async () => {
    try {
      await request('/auth/logout', { method: 'POST' })
    } catch (error) {
      if (error.response?.status !== 401) throw error
    }
    setUser(null)
  }
  return <AuthContext.Provider value={{ ...state, setUser, login, logout, refresh }}>{children}</AuthContext.Provider>
}

export function useAuth() { return useContext(AuthContext) }
