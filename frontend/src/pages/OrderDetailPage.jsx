import { useState } from 'react'
import { ArrowLeft, Pencil, Trash2 } from 'lucide-react'
import { Navigate, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useData } from '../hooks/useData'
import { useMutation } from '../hooks/useMutation'
import { Button, ConfirmDialog, DataTable, ErrorNotice, Input, LinkButton, LoadingSpinner, Modal, PageHeader, StatusBadge, Textarea } from '../components/ui'
import { date, dateTime, money, transitions } from '../utils/format'

const columns = [
  { key: 'serviceName', label: 'Услуга' }, { key: 'itemDescription', label: 'Описание изделия' },
  { key: 'quantity', label: 'Количество' },
  { key: 'unitPrice', label: 'Цена за единицу', render: (item) => money(item.unitPrice) },
  { key: 'subtotal', label: 'Стоимость позиции', render: (item) => money(item.subtotal) },
]

export default function OrderDetailPage() {
  const { id } = useParams()
  const staff = useAuth().user.role !== 'CLIENT'
  const navigate = useNavigate()
  const [revision, setRevision] = useState(0)
  const [dialog, setDialog] = useState(null)
  const mutation = useMutation()
  const { data, error, loading, status } = useData(`/orders/${id}`, undefined, revision)
  if (status === 403 || status === 404) return <Navigate to={`/${status}`} replace />
  if (error) return <ErrorNotice message={error} retry={() => setRevision(revision + 1)} />
  if (loading && !data) return <LoadingSpinner />
  if (!data) return null
  const { summary } = data
  const path = `/orders/${id}`
  const facts = [
    ['Клиент', summary.client.fullName], ['Ответственный', summary.employee?.fullName || '—'],
    ['Оформлен', dateTime(summary.createdAt)], ['Принят', dateTime(data.acceptedAt)],
    ['Плановая готовность', date(summary.dueDate)], ['Фактическая готовность', dateTime(data.readyAt)],
    ['Выдан', dateTime(data.completedAt)], ['Нормативный срок', `${data.estimatedDays} дн.`],
  ]

  function open(value) { mutation.clear(); setDialog(value) }
  function changed() { setDialog(null); setRevision(revision + 1) }
  function submit(event) {
    event.preventDefault()
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    mutation.run(`${path}/status`, { method: 'PATCH', data: { status: dialog, dueDate: fields.dueDate || null, comment: fields.comment } },
      'Статус заказа обновлён', changed)
  }

  return <>
    <PageHeader title={`Заказ ${summary.orderNumber}`} description={summary.overdue ? 'Плановый срок готовности истёк' : undefined}
      actions={<>
        <LinkButton to="/orders" kind="secondary"><ArrowLeft size={17} />{staff ? 'Все заказы' : 'Мои заказы'}</LinkButton>
        {data.editable && <LinkButton to={`${path}/edit`} kind="secondary"><Pencil size={16} />Редактировать</LinkButton>}
        {data.deletable && <Button kind="quiet" onClick={() => open('delete')}><Trash2 size={16} />Удалить</Button>}
      </>} />
    <div className="detail-layout">
      <div className="stack">
        <section className="panel form-panel stack">
          <div className="section-head section-spread"><h2>Сведения о заказе</h2><StatusBadge value={summary.status} /></div>
          <dl className="details-grid">{facts.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
          {data.comment && <div className="comment-box"><strong>Комментарий</strong><p>{data.comment}</p></div>}
          {data.availableStatuses.length > 0 && <div className="actions">{data.availableStatuses.map((item) =>
            <Button key={item} kind={item === 'CANCELLED' ? 'secondary' : 'primary'} onClick={() => open(item)}>{transitions[item]}</Button>)}</div>}
        </section>
        <section className="panel">
          <div className="section-head padded"><h2>Состав заказа</h2><p>Изделий в заказе: {summary.itemCount}</p></div>
          <DataTable rows={data.items} columns={columns} />
          <div className="order-total"><span>Итоговая стоимость</span><strong>{money(summary.totalAmount)}</strong></div>
        </section>
      </div>
      <section className="panel form-panel timeline-panel">
        <div className="section-head"><h2>История статусов</h2></div>
        <ol className="timeline">{data.history.map((event) => <li key={event.id}>
          <StatusBadge value={event.newStatus} /><time>{dateTime(event.changedAt)}</time>
          <span>{event.changedBy.fullName}</span>{event.comment && <p>{event.comment}</p>}
        </li>)}</ol>
      </section>
    </div>
    {dialog === 'delete' && <ConfirmDialog title="Удалить заказ?" message={summary.orderNumber} label="Удалить"
      close={() => setDialog(null)} busy={mutation.busy} error={mutation.error}
      confirm={() => mutation.run(path, { method: 'DELETE' }, 'Заказ удалён', () => navigate('/orders'))} />}
    {dialog && dialog !== 'delete' && <Modal title={transitions[dialog]} close={() => setDialog(null)} busy={mutation.busy}>
      <form onSubmit={submit} className="modal-body stack">
        <p className="modal-copy compact">{summary.orderNumber} · {summary.client.fullName}</p>
        {dialog === 'ACCEPTED' && <Input name="dueDate" type="date" label="Плановая дата готовности" defaultValue={data.suggestedDueDate} required />}
        <Textarea name="comment" label="Комментарий к статусу" maxLength={600} issue={mutation.issues.comment} />
        <ErrorNotice message={mutation.error} />
        <div className="form-actions"><Button kind="secondary" disabled={mutation.busy} onClick={() => setDialog(null)}>Назад</Button>
          <Button type="submit" kind={dialog === 'CANCELLED' ? 'danger' : 'primary'} loading={mutation.busy}>{transitions[dialog]}</Button></div>
      </form>
    </Modal>}
  </>
}
