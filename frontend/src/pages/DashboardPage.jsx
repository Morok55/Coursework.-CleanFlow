import { lazy, Suspense } from 'react'
import { AlertTriangle, ArrowRight, CalendarDays, CheckCircle2, ClipboardList, Clock3, Package, Plus, Shirt } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useData } from '../hooks/useData'
import { EmptyState, ErrorNotice, LinkButton, LoadingSpinner, PageHeader, StatCard, StatusBadge } from '../components/ui'
import { OrderTable } from '../components/OrderTable'
import { date } from '../utils/format'

const OrderTrend = lazy(() => import('../components/charts').then((module) => ({ default: module.OrderTrend })))

export default function DashboardPage() {
  const { user } = useAuth()
  const staff = user.role !== 'CLIENT'
  const { data, error, loading } = useData('/dashboard')
  const counts = Object.fromEntries((data?.statuses ?? []).map(({ status, value }) => [status, value]))
  const cards = staff ? [
    ['Новые заявки', counts.NEW, ClipboardList, 'blue'], ['В обработке', counts.IN_PROGRESS, Clock3, 'amber'],
    ['Готовы к выдаче', counts.READY, CheckCircle2, 'teal'], ['Просрочены', data?.totals.overdue, AlertTriangle, 'rose'],
  ] : [
    ['Все заказы', data?.totals.totalOrders, Package, 'blue'],
    ['Активные заказы', (counts.NEW || 0) + (counts.ACCEPTED || 0) + (counts.IN_PROGRESS || 0) + (counts.READY || 0), Clock3, 'amber'],
    ['Готовы к выдаче', counts.READY, CheckCircle2, 'teal'],
  ]

  return <>
    <PageHeader title={staff ? 'Главная' : `Здравствуйте, ${user.fullName.split(' ')[0]}!`}
      description={staff ? 'Очередь заявок и текущая загрузка химчистки' : 'Ваши заявки, статусы и ближайшие сроки готовности'}
      actions={<>
        {!staff && <LinkButton to="/services" kind="secondary"><Shirt size={17} />Каталог услуг</LinkButton>}
        <LinkButton to="/orders/new"><Plus size={18} />{staff ? 'Создать заказ' : 'Создать заявку'}</LinkButton>
      </>} />
    <ErrorNotice message={error} />
    {loading && !data && <LoadingSpinner />}
    {data && <>
      <div className="stat-grid">{cards.map(([label, value, icon, color]) => <StatCard key={label} {...{ label, value, icon, color }} />)}</div>
      {staff && <Suspense fallback={<LoadingSpinner label="Загрузка графика…" />}><OrderTrend values={data.daily} /></Suspense>}
      {!staff && <section className="panel dashboard-panel">
        <div className="section-head"><h2><CalendarDays size={19} /> Ближайшая готовность</h2></div>
        {data.upcoming.length ? <div className="upcoming">{data.upcoming.map((row) => <Link key={row.id} to={`/orders/${row.id}`}>
          <strong>{row.orderNumber}</strong><span>{date(row.dueDate)}</span><StatusBadge value={row.status} />
        </Link>)}</div> : <EmptyState title="Ближайшие сроки пока не назначены" />}
      </section>}
      <section className="panel dashboard-panel">
        <div className="section-head section-spread"><h2>Последние заказы</h2>
          <Link to="/orders" className="record-link"><span>{staff ? 'Управление заказами' : 'Мои заказы'}</span><ArrowRight size={16} /></Link>
        </div>
        <OrderTable rows={data.recent} staff={staff} compact />
      </section>
    </>}
  </>
}
