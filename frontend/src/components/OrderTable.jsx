import { ArrowUpRight } from 'lucide-react'
import { Link } from 'react-router-dom'
import { DataTable, StatusBadge } from './ui'
import { date, money } from '../utils/format'

export function orderColumns(staff, compact = false) {
  return [
    { key: 'orderNumber', label: 'Номер', render: (row) => <Link className="record-link" to={`/orders/${row.id}`}>{row.orderNumber}</Link> },
    ...(staff ? [{ key: 'client', label: 'Клиент', render: (row) => row.client.fullName }] : []),
    { key: 'createdAt', label: 'Оформлен', className: 'nowrap', render: (row) => date(row.createdAt) },
    ...(!compact ? [{ key: 'itemCount', label: 'Изделий' }] : []),
    { key: 'totalAmount', label: 'Стоимость', className: 'nowrap', render: (row) => money(row.totalAmount) },
    { key: 'status', label: 'Статус', render: (row) => <StatusBadge value={row.status} /> },
    { key: 'dueDate', label: 'Срок', className: 'nowrap', render: (row) => <>
      {date(row.dueDate)}{row.overdue && <small className="due-late">Просрочен</small>}</> },
    ...(!compact && staff ? [{ key: 'employee', label: 'Сотрудник', render: (row) => row.employee?.fullName ?? '—' }] : []),
    ...(!compact ? [{ key: 'actions', label: 'Действия', render: (row) => <Link className="icon-button" to={`/orders/${row.id}`}
      aria-label={`Открыть заказ ${row.orderNumber}`}><ArrowUpRight size={17} /></Link> }] : []),
  ]
}

export function OrderTable({ rows, staff, compact }) {
  return <DataTable columns={orderColumns(staff, compact)} rows={rows} empty="Заказы не найдены" />
}
