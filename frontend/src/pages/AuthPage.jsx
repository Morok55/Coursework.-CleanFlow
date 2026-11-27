import { useState } from 'react'
import { ArrowRight, Eye, EyeOff, PackageCheck, Shirt, Workflow } from 'lucide-react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { Brand } from '../layouts/AppLayout'
import { Button, ErrorNotice, Field, Input, LoadingSpinner } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { errorMessage, request } from '../api/client'

export default function AuthPage({ register = false }) {
  const { user, loading, error: sessionError, login } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const [visible, setVisible] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [issues, setIssues] = useState({})
  if (loading) return <LoadingSpinner />
  if (user) return <Navigate to="/dashboard" replace />

  async function submit(event) {
    event.preventDefault()
    const { confirmation, ...data } = Object.fromEntries(new FormData(event.currentTarget))
    setError('')
    setIssues({})
    if (register && confirmation !== data.password) {
      setIssues({ confirmation: 'Пароли должны совпадать' })
      return
    }
    setBusy(true)
    try {
      if (register) {
        await request('/auth/register', { method: 'POST', data })
        toast('Учётная запись создана. Теперь можно войти.')
        navigate('/login', { replace: true })
      } else {
        await login(data)
        navigate('/dashboard', { replace: true })
      }
    } catch (failure) {
      setError(errorMessage(failure))
      setIssues(failure.response?.data?.fieldErrors || {})
    } finally { setBusy(false) }
  }

  return <main className="auth-shell">
    <section className="auth-intro">
      <Brand />
      <div className="auth-intro-content">
        <p className="auth-intro-title">Рабочее пространство химчистки</p>
        <ul>
          <li><Shirt size={20} />Цены и сроки в каталоге услуг</li>
          <li><PackageCheck size={20} />Оформление заявок и учёт изделий</li>
          <li><Workflow size={20} />Статусы и история заказов</li>
        </ul>
      </div>
    </section>
    <section className="auth-main">
      <div className="auth-card">
        <h1>{register ? 'Создать аккаунт' : 'Войти в CleanFlow'}</h1>
        <p>{register ? 'После регистрации вы сможете оформить заявку.' : 'Введите email и пароль своей учётной записи.'}</p>
        <form onSubmit={submit} className="stack">
          {register && <Input label="ФИО" name="fullName" autoComplete="name" placeholder="Иван Иванов" maxLength={120} required issue={issues.fullName} />}
          <Input label="Электронная почта" name="email" type="email" autoComplete="email" placeholder="name@example.ru" maxLength={254} required issue={issues.email} />
          {register && <Input label="Телефон" name="phone" type="tel" autoComplete="tel" placeholder="+7 (900) 000-00-00"
            pattern={"\\+?[0-9 \\(\\)\\-]{7,24}"} maxLength={24} required issue={issues.phone} />}
          <Field label="Пароль" issue={issues.password} id="auth-password">
            <div className="password-control">
              <input id="auth-password" className="control" name="password" type={visible ? 'text' : 'password'}
                aria-invalid={Boolean(issues.password)} aria-describedby={issues.password ? 'auth-password-error' : undefined}
                autoComplete={register ? 'new-password' : 'current-password'} minLength={register ? 8 : undefined}
                maxLength={72} required placeholder={register ? 'Не менее 8 символов' : 'Введите пароль'} />
              <button type="button" className="icon-button" aria-label={visible ? 'Скрыть пароль' : 'Показать пароль'} onClick={() => setVisible(!visible)}>
                {visible ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </div>
          </Field>
          {register && <Input label="Повторите пароль" name="confirmation" type={visible ? 'text' : 'password'}
            autoComplete="new-password" required issue={issues.confirmation} />}
          <ErrorNotice message={error || sessionError} />
          <Button type="submit" loading={busy} className="auth-submit">{register ? 'Зарегистрироваться' : 'Войти'}<ArrowRight size={17} /></Button>
        </form>
        <p className="auth-switch">{register ? 'Уже есть аккаунт? ' : 'Нет аккаунта? '}
          <Link to={register ? '/login' : '/register'}>{register ? 'Войти' : 'Зарегистрироваться'}</Link>
        </p>
      </div>
    </section>
  </main>
}
