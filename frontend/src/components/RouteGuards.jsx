import { Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Button, ErrorNotice, LoadingSpinner } from './ui'

/** Дожидается проверки сессии, прежде чем открыть страницу или отправить пользователя на вход. */
export function ProtectedRoute() {
  const { user, loading, error, refresh } = useAuth()
  if (loading) return <LoadingSpinner />
  if (!user && error && !error.includes('Войдите снова')) {
    return <main className="route-message"><ErrorNotice message={error} /><Button onClick={refresh}>Проверить подключение</Button></main>
  }
  return user ? <Outlet /> : <Navigate to="/login" replace />
}

/** Управляет переходом в интерфейсе. Права на данные проверяет сервер. */
export function RoleGuard({ roles }) {
  const { user } = useAuth()
  return roles.includes(user.role) ? <Outlet /> : <Navigate to="/403" replace />
}
