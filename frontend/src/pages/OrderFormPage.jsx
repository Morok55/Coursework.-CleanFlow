import { useState } from 'react'
import { ArrowLeft, Plus, Trash2 } from 'lucide-react'
import { Navigate, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useData } from '../hooks/useData'
import { useMutation } from '../hooks/useMutation'
import { useOptions } from '../hooks/useOptions'
import { Button, ErrorNotice, Input, LinkButton, LoadingSpinner, PageHeader, Select, Textarea } from '../components/ui'
import { date, money, option } from '../utils/format'

function newItem(serviceId = '') {
  return { key: crypto.randomUUID(), serviceId, quantity: 1, itemDescription: '' }
}

export default function OrderFormPage({ edit = false }) {
  const { id } = useParams()
  const [search] = useSearchParams()
  const staff = useAuth().user.role !== 'CLIENT'
  const order = useData(edit ? `/orders/${id}` : null)
  const services = useOptions('/services', { active: true })
  const clients = useOptions(staff && !edit ? '/clients' : null, { enabled: true })
  if (edit && (order.status === 404 || order.status === 403)) return <Navigate to={`/${order.status}`} replace />
  if (edit && order.data && !order.data.editable) return <Navigate to={`/orders/${id}`} replace />
  const error = order.error || services.error || clients.error
  if (error) return <ErrorNotice message={error} />
  if (order.loading || services.loading || clients.loading || (edit && !order.data)) return <LoadingSpinner />
  return <OrderForm detail={order.data} staff={staff} services={services.data} clients={clients.data} preselected={search.get('service')} />
}

function OrderForm({ detail, staff, services, clients, preselected }) {
  const edit = Boolean(detail)
  const id = detail?.summary.id
  const navigate = useNavigate()
  const mutation = useMutation()
  const [items, setItems] = useState(() => detail?.items.map((item) => ({
    ...item, key: crypto.randomUUID(), itemDescription: item.itemDescription || '',
  })) ?? [newItem(services.some((service) => String(service.id) === preselected) ? preselected : '')])
  const [clientId, setClient] = useState('')
  const catalog = new Map(services.map((service) => [service.id, service]))
  const choices = services.map((service) => option(service.id, `${service.name} · ${money(service.price)}`))
  // Для сохранённых позиций берём цену и срок из заказа, для новых — из каталога.
  const price = (item) => item.id ? item.unitPrice : catalog.get(Number(item.serviceId))?.price
  const duration = (item) => item.id ? item.durationDays : catalog.get(Number(item.serviceId))?.durationDays
  // Сумма в копейках используется для предпросмотра. Итог пересчитывает сервер.
  const amount = (item) => Math.round(Number(price(item) || 0) * 100) * Number(item.quantity || 0)
  const total = items.reduce((sum, item) => sum + amount(item), 0) / 100
  const days = Math.max(0, ...items.map((item) => duration(item) || 0))
  function update(index, fields) {
    setItems((previous) => previous.map((item, position) => position === index ? { ...item, ...fields } : item))
  }
  function submit(event) {
    event.preventDefault()
    if (items.length === 0) { mutation.setError('Добавьте хотя бы одну позицию.'); return }
    const input = Object.fromEntries(new FormData(event.currentTarget))
    // Идентификатор сохранённой позиции нужен серверу, чтобы оставить её прежнюю цену.
    const data = { clientId: clientId ? Number(clientId) : null, comment: input.comment,
      dueDate: input.dueDate || null, items: items.map((item) => ({
        id: item.id, serviceId: Number(item.serviceId), quantity: Number(item.quantity), itemDescription: item.itemDescription,
      })) }
    mutation.run(edit ? `/orders/${id}` : '/orders', { method: edit ? 'PUT' : 'POST', data },
      edit ? 'Заказ обновлён' : 'Заявка оформлена', (result) => navigate(`/orders/${result.summary.id}`))
  }

  return <>
    <PageHeader title={edit ? `Редактирование ${detail.summary.orderNumber}` : staff ? 'Новый заказ' : 'Новая заявка'}
      description={edit ? 'Измените состав заказа и уточните срок готовности' : 'Выберите услуги и укажите количество изделий'}
      actions={<LinkButton kind="secondary" to={edit ? `/orders/${id}` : '/orders'}><ArrowLeft size={17} />Назад</LinkButton>} />
    <form className="order-form-layout" onSubmit={submit}>
      <div className="stack">
        <section className="panel form-panel stack">
          <div className="section-head"><h2>Данные заказа</h2></div>
          {staff && (edit ? <p><strong>Клиент</strong> · {detail.summary.client.fullName}</p> :
            <Select required label="Клиент" empty="Выберите клиента" value={clientId} issue={mutation.issues.clientId}
              options={clients.map(({ account }) => option(account.id, `${account.fullName} · ${account.email}`))}
              onChange={(event) => setClient(event.target.value)} />)}
          <Textarea label="Комментарий к заказу" name="comment" maxLength={1000} defaultValue={detail?.comment} issue={mutation.issues.comment} />
          {detail?.summary.status === 'ACCEPTED' && <Input label="Плановая дата готовности" name="dueDate" type="date"
            defaultValue={detail.summary.dueDate} required issue={mutation.issues.dueDate} />}
        </section>
        <section className="panel form-panel stack">
          <div className="section-head section-spread"><h2>Позиции заказа</h2>
            <Button kind="secondary" disabled={items.length >= 100} onClick={() => setItems([...items, newItem()])}><Plus size={17} />Добавить позицию</Button></div>
          {!services.length && <ErrorNotice message="Доступных услуг для новых позиций пока нет." />}
          {items.map((item, index) => <div className="order-item" key={item.key}>
            <div className="item-fields">
              {item.id ? <div className="field"><span>Услуга</span><div className="control readonly-control">{item.serviceName} · {money(item.unitPrice)}</div></div> :
                <Select label="Услуга" options={choices} empty="Выберите услугу" required value={item.serviceId}
                  issue={mutation.issues[`items[${index}].serviceId`]} onChange={(event) => update(index, { serviceId: event.target.value })} />}
              <Input label="Количество" type="number" min="1" max="999" required value={item.quantity}
                issue={mutation.issues[`items[${index}].quantity`]} onChange={(event) => update(index, { quantity: event.target.value })} />
              <button type="button" className="icon-button danger-icon item-remove" aria-label={`Удалить позицию ${index + 1}`}
                disabled={items.length === 1} onClick={() => setItems(items.filter((_, position) => position !== index))}><Trash2 size={17} /></button>
            </div>
            <Input label="Описание изделия" maxLength={600} value={item.itemDescription} placeholder="Цвет, материал, особенности"
              issue={mutation.issues[`items[${index}].itemDescription`]} onChange={(event) => update(index, { itemDescription: event.target.value })} />
            <div className="item-amount"><span>Стоимость позиции</span><strong>{money(amount(item) / 100)}</strong></div>
          </div>)}
        </section>
      </div>
      <aside className="panel form-panel summary-panel stack">
        <div className="section-head"><h2>Итого</h2></div>
        <dl className="summary-values">
          <div><dt>Изделий</dt><dd>{items.reduce((sum, item) => sum + Number(item.quantity || 0), 0)}</dd></div>
          <div><dt>Ориентировочный срок</dt><dd>{days ? days + ' дн.' : '—'}</dd></div>
          {detail?.summary.dueDate && <div><dt>Назначенный срок</dt><dd>{date(detail.summary.dueDate)}</dd></div>}
          <div className="summary-total"><dt>Стоимость</dt><dd>{money(total)}</dd></div>
        </dl>
        <ErrorNotice message={mutation.error || mutation.issues.items} />
        <Button type="submit" loading={mutation.busy} disabled={!items.length || items.some((item) => !item.serviceId)}>
          {edit ? 'Сохранить изменения' : staff ? 'Сохранить заказ' : 'Оформить заявку'}
        </Button>
      </aside>
    </form>
  </>
}
