import { useAuth } from '../context/AuthContext'
import { useMutation } from '../hooks/useMutation'
import { Button, ErrorNotice, Input, PageHeader, RoleBadge } from '../components/ui'
import { date } from '../utils/format'

export default function ProfilePage() {
  const { user, setUser } = useAuth()
  const profile = useMutation()
  const password = useMutation()

  function saveProfile(event) {
    event.preventDefault()
    const data = Object.fromEntries(new FormData(event.currentTarget))
    profile.run('/profile', { method: 'PUT', data }, 'Данные профиля сохранены', setUser)
  }
  function savePassword(event) {
    event.preventDefault()
    const form = event.currentTarget
    const { confirmation, ...data } = Object.fromEntries(new FormData(form))
    password.clear()
    if (confirmation !== data.newPassword) { password.setIssues({ confirmation: 'Пароли должны совпадать' }); return }
    password.run('/profile/password', { method: 'PUT', data }, 'Пароль изменён', () => form.reset())
  }

  return <>
    <PageHeader title="Мой профиль" description="Личные данные и управление паролем" />
    <div className="two-columns align-start">
      <section className="panel form-panel stack">
        <div className="section-head section-spread"><h2>Личные данные</h2><RoleBadge value={user.role} /></div>
        <form className="stack" onSubmit={saveProfile} key={`${user.fullName}-${user.email}-${user.phone}`}>
          <Input label="ФИО" name="fullName" autoComplete="name" defaultValue={user.fullName} required maxLength={120} issue={profile.issues.fullName} />
          <Input label="Электронная почта" name="email" type="email" autoComplete="email" defaultValue={user.email}
            required maxLength={254} issue={profile.issues.email} />
          <Input label="Телефон" name="phone" type="tel" autoComplete="tel" defaultValue={user.phone}
            required maxLength={24} issue={profile.issues.phone} />
          <p className="muted">Дата регистрации · {date(user.createdAt)}</p>
          <ErrorNotice message={profile.error} />
          <div className="form-actions"><Button type="submit" loading={profile.busy}>Сохранить профиль</Button></div>
        </form>
      </section>
      <section className="panel form-panel stack">
        <div className="section-head"><h2>Изменение пароля</h2></div>
        <form className="stack" onSubmit={savePassword}>
          <Input label="Текущий пароль" name="currentPassword" type="password" autoComplete="current-password"
            required maxLength={72} issue={password.issues.currentPassword} />
          <Input label="Новый пароль" name="newPassword" type="password" autoComplete="new-password"
            required minLength={8} maxLength={72} issue={password.issues.newPassword} />
          <Input label="Повторите новый пароль" name="confirmation" type="password" autoComplete="new-password"
            required minLength={8} maxLength={72} issue={password.issues.confirmation} />
          <ErrorNotice message={password.error} />
          <div className="form-actions"><Button type="submit" loading={password.busy}>Изменить пароль</Button></div>
        </form>
      </section>
    </div>
  </>
}
