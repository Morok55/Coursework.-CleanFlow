import { ArrowLeft, FileQuestion, Lock } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { LinkButton } from '../components/ui'

export default function ErrorPage({ forbidden = false }) {
  const { user } = useAuth()
  const Icon = forbidden ? Lock : FileQuestion
  return <main className="route-message">
    <div className="stat-icon stat-teal"><Icon size={22} /></div>
    <h1>{forbidden ? '403 · Доступ запрещён' : '404 · Страница не найдена'}</h1>
    <p>{forbidden ? 'Для этой страницы требуется другая роль или доступ к заказу.' : 'Проверьте адрес страницы или вернитесь на главную.'}</p>
    <LinkButton to={user ? '/dashboard' : '/login'}><ArrowLeft size={17} />{user ? 'На главную' : 'К странице входа'}</LinkButton>
  </main>
}
