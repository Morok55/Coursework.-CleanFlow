import { Bar, BarChart, CartesianGrid, Cell, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { EmptyState } from './ui'
import { shortDate, statusColors, statuses } from '../utils/format'

const chartStyle = { fontSize: 12, fill: '#56676d' }
const tooltipStyle = { background: '#ffffff', borderColor: '#e1e9e8', borderRadius: 8 }

export function OrderTrend({ values = [] }) {
  return <section className="panel chart-panel">
    <div className="section-head"><h2>Динамика заказов</h2><p>Количество заявок по дате оформления</p></div>
    {values.some((row) => row.value) ? <div className="chart-frame"><ResponsiveContainer width="100%" height="100%">
      <LineChart data={values} margin={{ top: 8, right: 18, bottom: 0, left: -22 }}>
        <CartesianGrid vertical={false} stroke="#e8eeee" strokeDasharray="4 4" />
        <XAxis dataKey="day" tickFormatter={shortDate} tick={chartStyle} tickLine={false} axisLine={false} minTickGap={24} />
        <YAxis allowDecimals={false} tick={chartStyle} tickLine={false} axisLine={false} />
        <Tooltip labelFormatter={shortDate} contentStyle={tooltipStyle} />
        <Line name="Заказы" type="monotone" dataKey="value" stroke="#0b817c" strokeWidth={3} dot={values.length < 10 ? { r: 3 } : false} isAnimationActive={false} />
      </LineChart>
    </ResponsiveContainer></div> : <EmptyState title="За этот период заказов нет" />}
  </section>
}

export function OrderDistribution({ values }) {
  return <section className="panel chart-panel">
    <div className="section-head"><h2>Заказы по статусам</h2><p>Текущее состояние выбранных заказов</p></div>
    {values.some((row) => row.value) ? <div className="distribution">
      <div className="chart-frame"><ResponsiveContainer width="100%" height="100%">
        <PieChart><Pie data={values.map((row) => ({ ...row, name: statuses[row.status] }))} dataKey="value"
          nameKey="name" innerRadius="57%" outerRadius="83%" paddingAngle={2} isAnimationActive={false}>
          {values.map((row) => <Cell key={row.status} fill={statusColors[row.status]} />)}
        </Pie><Tooltip contentStyle={tooltipStyle} /></PieChart>
      </ResponsiveContainer></div>
      <ul className="chart-legend">{values.map((row) => <li key={row.status}>
        <i style={{ background: statusColors[row.status] }} /><span>{statuses[row.status]}</span><strong>{row.value}</strong></li>)}</ul>
    </div> : <EmptyState title="Нет данных по статусам" />}
  </section>
}

export function PopularServices({ values }) {
  return <section className="panel chart-panel">
    <div className="section-head"><h2>Популярные услуги</h2><p>Количество изделий в действующих и выданных заказах</p></div>
    {values.length ? <div className="chart-frame chart-tall"><ResponsiveContainer width="100%" height="100%">
      <BarChart data={values} layout="vertical" margin={{ top: 8, right: 16, bottom: 0, left: 0 }}>
        <CartesianGrid horizontal={false} stroke="#e8eeee" strokeDasharray="4 4" />
        <XAxis type="number" allowDecimals={false} tick={chartStyle} axisLine={false} tickLine={false} />
        <YAxis type="category" dataKey="name" width={128} interval={0} tick={chartStyle} tickLine={false} axisLine={false}
          tickFormatter={(name) => name.length > 20 ? name.slice(0, 18) + '…' : name} />
        <Tooltip contentStyle={tooltipStyle} />
        <Bar name="Изделия" dataKey="value" fill="#328f88" radius={[0, 4, 4, 0]} maxBarSize={19} isAnimationActive={false} />
      </BarChart>
    </ResponsiveContainer></div> : <EmptyState title="Нет данных по услугам" />}
  </section>
}

export function StatisticsCharts({ data }) {
  return <>
    <OrderTrend values={data.daily} />
    <div className="two-columns"><OrderDistribution values={data.statuses} /><PopularServices values={data.popular} /></div>
  </>
}
