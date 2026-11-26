import { lazy, Suspense, useState } from 'react'
import { AlertTriangle, Clock3, Package, RefreshCw, RussianRuble, UserRound, Users } from 'lucide-react'
import { Button, ErrorNotice, Input, LoadingSpinner, PageHeader, Select, StatCard } from '../components/ui'
import { useData } from '../hooks/useData'
import { date, money, number, option, statuses, statusColors } from '../utils/format'

const periods = [
  option('WEEK', 'Последние 7 дней'), option('MONTH_30', 'Последние 30 дней'), option('MONTH', 'Текущий месяц'),
  option('ALL', 'Всё время'), option('CUSTOM', 'Произвольный диапазон'),
]

const StatisticsCharts = lazy(() => import('../components/charts').then((module) => ({ default: module.StatisticsCharts })))

export default function StatisticsPage() {
  const [period, setPeriod] = useState('MONTH_30')
  const [dates, setDates] = useState({ from: '', to: '' })
  const [revision, setRevision] = useState(0)
  const custom = period === 'CUSTOM'
  const valid = !custom || (dates.from && dates.to && dates.from <= dates.to)
  const { data, loading, error } = useData(valid ? '/statistics' : null, { period, ...(custom ? dates : {}) }, revision)
  const totals = data?.totals
  const cards = totals ? [
    ['Пользователи за всё время', number(data.users), Users, 'blue'], ['Клиенты за всё время', number(data.clients), UserRound, 'blue'],
    ['Всего заказов', number(totals.totalOrders), Package, 'teal'], ['Просроченные заказы', number(totals.overdue), AlertTriangle, 'rose'],
    ['Среднее время выполнения', totals.averageHours == null ? '—' : `${number(totals.averageHours)} ч`, Clock3, 'amber'],
    ['Стоимость выданных заказов', money(totals.sumCompleted), RussianRuble, 'teal'],
    ['Средняя стоимость выданного', money(totals.averageCompleted), RussianRuble, 'blue'],
    ['Минимальная стоимость выданного', money(totals.minCompleted), RussianRuble, 'blue'],
    ['Максимальная стоимость выданного', money(totals.maxCompleted), RussianRuble, 'blue'],
  ] : []

  return <>
    <PageHeader title="Статистика" description="Показатели химчистки по датам оформления заказов"
      actions={<Button kind="secondary" disabled={!valid} loading={Boolean(valid && loading)} onClick={() => setRevision(revision + 1)}>
        <RefreshCw size={16} />Обновить</Button>} />
    <section className="panel report-filter">
      <Select label="Период отчёта" value={period} options={periods} onChange={(event) => setPeriod(event.target.value)} />
      {custom && <>
        <Input label="Начало периода" type="date" value={dates.from} max={dates.to || undefined}
          onChange={(event) => setDates({ ...dates, from: event.target.value })} />
        <Input label="Конец периода" type="date" value={dates.to} min={dates.from || undefined}
          onChange={(event) => setDates({ ...dates, to: event.target.value })} />
      </>}
      {valid && data?.from && <div className="report-range">{date(data.from)} — {date(data.to)}</div>}
    </section>
    {custom && !valid && <ErrorNotice message={dates.from && dates.to ? 'Начало периода должно быть раньше окончания или совпадать с ним.' : 'Укажите обе даты периода.'} />}
    {valid && <ErrorNotice message={error} />}
    {valid && loading && !data && <LoadingSpinner />}
    {valid && data && <>
      <div className="stat-grid">{cards.map(([label, value, icon, color]) => <StatCard key={label} {...{ label, value, icon, color }} />)}</div>
      <div className="status-strip">{data.statuses.map(({ status, value }) => <div key={status} style={{ '--strip-color': statusColors[status] }}>
        <span>{statuses[status]}</span><strong>{value}</strong></div>)}</div>
      <Suspense fallback={<LoadingSpinner label="Загрузка графиков…" />}><StatisticsCharts data={data} /></Suspense>
    </>}
  </>
}
