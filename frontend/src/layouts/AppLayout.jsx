import { useCallback, useEffect, useRef, useState } from 'react'
import { BarChart3, ChevronDown, FolderOpen, Info, LayoutDashboard, LogOut, Menu, Package, Shirt, UserRound, Users, X } from 'lucide-react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { errorMessage } from '../api/client'
import { roles } from '../utils/format'

export function Brand() {
  return <div className="brand"><div className="brand-mark"><Shirt size={22} strokeWidth={2} /></div>
    <div><strong>CleanFlow</strong><span>Система химчистки</span></div></div>
}

function sections(role) {
  const staff = role !== 'CLIENT'
  return [
    { label: 'Рабочий раздел', pages: [
      ['/dashboard', 'Главная', LayoutDashboard],
      ['/orders', staff ? 'Все заказы' : 'Мои заказы', Package],
      ['/services', 'Каталог услуг', Shirt],
      ...(staff ? [['/clients', 'Клиенты', Users], ['/statistics', 'Статистика', BarChart3]] : []),
    ] },
    ...(role === 'ADMIN' ? [{ label: 'Управление', pages: [
      ['/categories', 'Категории', FolderOpen], ['/users', 'Пользователи', Users],
    ] }] : []),
  ]
}

function Navigation({ groups, close }) {
  return <>
      <div className="sidebar-brand"><Brand />{close && <button type="button" className="icon-button" aria-label="Закрыть меню" onClick={close}><X size={20} /></button>}</div>
      <nav aria-label="Основное меню">{groups.map((group) => <div key={group.label} className="nav-group">
        <p>{group.label}</p>{group.pages.map(([path, name, Icon]) =>
          <NavLink key={path} to={path} onClick={close}><Icon size={19} /><span>{name}</span></NavLink>)}
      </div>)}</nav>
      <div className="nav-footer"><NavLink to="/about" onClick={close}><Info size={19} />Об авторе</NavLink></div>
  </>
}

function MobileNavigation({ groups, open, close }) {
  const dialog = useRef(null)

  useEffect(() => {
    const element = dialog.current
    if (!open) return
    element.showModal()
    const desktop = window.matchMedia('(min-width: 1024px)')
    desktop.addEventListener('change', close)
    return () => {
      desktop.removeEventListener('change', close)
      element.close()
    }
  }, [open, close])

  return <dialog id="mobile-navigation" ref={dialog} className="mobile-nav" aria-label="Меню CleanFlow"
    onCancel={(event) => { event.preventDefault(); close() }}
    onClick={(event) => {
      if (event.target === event.currentTarget && event.clientX >= event.currentTarget.getBoundingClientRect().right) close()
    }}>
    {open && <Navigation groups={groups} close={close} />}
  </dialog>
}

export function Header({ title, openMenu, menuOpen }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const location = useLocation()
  const [open, setOpen] = useState(false)
  const profileTrigger = useRef(null)
  const initials = user.fullName.split(/\s+/).slice(0, 2).map((word) => word[0]).join('').toUpperCase()

  useEffect(() => { setOpen(false) }, [location.pathname])
  useEffect(() => {
    if (!open) return
    const escape = (event) => {
      if (event.key === 'Escape') {
        setOpen(false)
        profileTrigger.current?.focus()
      }
    }
    const outside = (event) => { if (!event.target.closest('.profile-menu')) setOpen(false) }
    document.addEventListener('keydown', escape)
    document.addEventListener('pointerdown', outside)
    return () => { document.removeEventListener('keydown', escape); document.removeEventListener('pointerdown', outside) }
  }, [open])

  async function signOut() {
    try { await logout(); navigate('/login', { replace: true }) }
    catch (error) { toast(errorMessage(error), true) }
  }
  return <header className="topbar">
    <div className="breadcrumb"><button type="button" className="icon-button mobile-menu" onClick={openMenu} aria-label="Открыть меню"
      aria-haspopup="dialog" aria-expanded={menuOpen} aria-controls="mobile-navigation"><Menu size={22} /></button>
      <span>{title}</span></div>
    <div className="top-actions">
      <div className="profile-menu">
        <button ref={profileTrigger} type="button" className="profile-trigger" aria-expanded={open} aria-label="Меню профиля" onClick={() => setOpen(!open)}>
          <span className="avatar">{initials}</span><span className="profile-name"><strong>{user.fullName}</strong><small>{roles[user.role]}</small></span><ChevronDown size={15} />
        </button>
        {open && <div className="profile-popover">
          <div className="profile-summary"><strong>{user.fullName}</strong><small>{roles[user.role]}</small></div>
          <Link to="/profile" onClick={() => setOpen(false)}><UserRound size={17} />Мой профиль</Link>
          <button onClick={signOut}><LogOut size={17} />Выйти</button></div>}
      </div>
    </div>
  </header>
}

export default function AppLayout() {
  const { user } = useAuth()
  const { pathname, key } = useLocation()
  const [open, setOpen] = useState(false)
  const closeMenu = useCallback(() => setOpen(false), [])
  useEffect(() => { closeMenu() }, [key, closeMenu])
  const groups = sections(user.role)
  const route = '/' + pathname.split('/')[1]
  const title = groups.flatMap((group) => group.pages).find(([path]) => path === route)?.[1]
    ?? ({ '/profile': 'Профиль', '/about': 'Об авторе' }[route] || 'Рабочее пространство')
  return <div className="app-shell">
    <a className="skip-link" href="#main">К содержимому</a>
    <aside className="sidebar"><Navigation groups={groups} /></aside>
    <MobileNavigation groups={groups} open={open} close={closeMenu} />
    <div className="app-body"><Header title={title} openMenu={() => setOpen(true)} menuOpen={open} />
      <main id="main" className="workspace" key={pathname}><Outlet /></main></div>
  </div>
}
