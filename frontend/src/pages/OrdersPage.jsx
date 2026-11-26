import { useState } from 'react'
import { ArrowUpRight, Pencil, Plus, Trash2, XCircle } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useData, useList } from '../hooks/useData'
import { useMutation } from '../hooks/useMutation'
import { ConfirmDialog, ErrorNotice, FilterPanel, Input, LinkButton, ListTable, PageHeader, Select } from '../components/ui'
import { orderColumns } from '../components/OrderTable'
import { option, statusOptions } from '../utils/format'

export function OrdersList({ path = '/orders' }) {
  const { user } = useAuth()
  const staff = user.role !== 'CLIENT'
  const list = useList(path, { sort: 'createdAt', direction: 'desc' })
  const employees = useData(staff ? '/employees' : null)
  const mutation = useMutation()
  const [dialog, setDialog] = useState(null)

  function open(type, row) { mutation.clear(); setDialog({ type, row }) }
  function done() { setDialog(null); list.reload() }
  const columns = orderColumns(staff).slice(0, -1)
  columns.push({ key: 'actions', label: 'Действия', render: (row) => <div className="row-actions">
    <Link className="icon-button" to={`/orders/${row.id}`} aria-label={`Открыть заказ ${row.orderNumber}`}><ArrowUpRight size={17} /></Link>
    {staff && ['NEW', 'ACCEPTED'].includes(row.status) && <Link className="icon-button" to={`/orders/${row.id}/edit`}
      aria-label={`Редактировать заказ ${row.orderNumber}`}><Pencil size={16} /></Link>}
    {(!staff ? row.status === 'NEW' : ['NEW', 'ACCEPTED'].includes(row.status)) && <button className="icon-button danger-icon"
      aria-label={`Отменить заявку ${row.orderNumber}`} onClick={() => open('cancel', row)}><XCircle size={16} /></button>}
    {user.role === 'ADMIN' && ['NEW', 'CANCELLED'].includes(row.status) && <button className="icon-button danger-icon"
      aria-label={`Удалить заказ ${row.orderNumber}`} onClick={() => open('delete', row)}><Trash2 size={16} /></button>}
  </div> })

  return <section className="panel records-panel">
    <ErrorNotice message={employees.error} />
    <FilterPanel list={list} placeholder={staff ? 'Номер, клиент или услуга' : 'Номер заказа или услуга'}
      sorts={[option('createdAt', 'По дате оформления'), option('totalAmount', 'По стоимости'),
        option('orderNumber', 'По номеру'), option('dueDate', 'По дате готовности')]}>
      <Select label="Статус" empty="Все статусы" options={statusOptions} value={list.params.status || ''}
        onChange={(event) => list.change('status', event.target.value)} />
      {[
        ['from', 'Оформлен с', 'date'], ['to', 'Оформлен по', 'date'],
        ['minPrice', 'Стоимость от, ₽', 'number'], ['maxPrice', 'Стоимость до, ₽', 'number'],
        ['dueFrom', 'Готовность с', 'date'], ['dueTo', 'Готовность по', 'date'],
      ].map(([key, label, type]) => <Input key={key} label={label} type={type} min={type === 'number' ? '0' : undefined}
        step={type === 'number' ? '0.01' : undefined} value={list.params[key] || ''} onChange={(event) => list.change(key, event.target.value)} />)}
      {staff && <Select label="Ответственный" empty="Все сотрудники" options={(employees.data || []).map((item) => option(item.id, item.fullName))}
        value={list.params.employeeId || ''} onChange={(event) => list.change('employeeId', event.target.value)} />}
    </FilterPanel>
    <ListTable list={list} columns={columns} empty="Заказы не найдены" />
    {dialog && <ConfirmDialog title={dialog.type === 'delete' ? 'Удалить заказ?' : 'Отменить заявку?'}
      message={dialog.row.orderNumber} label={dialog.type === 'delete' ? 'Удалить' : 'Отменить заявку'}
      close={() => setDialog(null)} busy={mutation.busy} error={mutation.error}
      confirm={() => dialog.type === 'delete' ?
        mutation.run(`/orders/${dialog.row.id}`, { method: 'DELETE' }, 'Заказ удалён', done) :
        mutation.run(`/orders/${dialog.row.id}/status`, { method: 'PATCH', data: { status: 'CANCELLED' } }, 'Заявка отменена', done)} />}
  </section>
}

export default function OrdersPage() {
  const staff = useAuth().user.role !== 'CLIENT'
  return <>
    <PageHeader title={staff ? 'Все заказы' : 'Мои заказы'}
      description={staff ? 'Очередь заявок, сроки и ответственные сотрудники' : 'Ваши заявки, стоимость и сроки готовности'}
      actions={<LinkButton to="/orders/new"><Plus size={18} />{staff ? 'Создать заказ' : 'Создать заявку'}</LinkButton>} />
    <OrdersList />
  </>
}
