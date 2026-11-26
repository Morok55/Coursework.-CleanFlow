import { useState } from 'react'
import { ArrowUpRight, Lock, Shield, Trash2, Unlock } from 'lucide-react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useData, useList } from '../hooks/useData'
import { useMutation } from '../hooks/useMutation'
import { Button, ConfirmDialog, ErrorNotice, FilterPanel, LinkButton, ListTable, LoadingSpinner, Modal, PageHeader, RoleBadge, Select } from '../components/ui'
import { OrdersList } from './OrdersPage'
import { date, option, roleOptions } from '../utils/format'

export default function PeoplePage({ users = false }) {
  const { user } = useAuth()
  const path = users ? '/users' : '/clients'
  const list = useList(path, { sort: 'fullName' })
  const [dialog, setDialog] = useState(null)
  const mutation = useMutation()
  function open(type, account) { mutation.clear(); setDialog({ type, account }) }
  function close() { setDialog(null) }
  function done() { close(); list.reload() }
  const accountOf = (row) => row.account ?? row
  const columns = [
    { key: 'fullName', label: 'ФИО', render: (row) => users ? <strong>{row.fullName}</strong> :
      <Link className="record-link" to={`/clients/${row.account.id}`}>{row.account.fullName}</Link> },
    { key: 'email', label: 'Email', render: (row) => <span className="email-cell">{accountOf(row).email}</span> },
    { key: 'phone', label: 'Телефон', className: 'nowrap', render: (row) => accountOf(row).phone },
    { key: 'createdAt', label: 'Регистрация', className: 'nowrap', render: (row) => date(accountOf(row).createdAt) },
    ...(users ? [
      { key: 'role', label: 'Роль', render: (row) => <RoleBadge value={row.role} /> },
      { key: 'enabled', label: 'Активность', render: (row) => <span className={row.enabled ? 'badge status-READY' : 'badge status-CANCELLED'}>
        {row.enabled ? 'Активен' : 'Заблокирован'}</span> },
    ] : [{ key: 'orderCount', label: 'Заказов', render: (row) => row.orderCount }]),
    { key: 'actions', label: 'Действия', render: (row) => !users ?
      <Link to={`/clients/${row.account.id}`} className="icon-button" aria-label={`Открыть профиль ${row.account.fullName}`}><ArrowUpRight size={17} /></Link> :
      row.id === user.id ? <small className="muted">Ваш профиль</small> : <div className="row-actions">
        <button className="icon-button" aria-label={`Изменить роль ${row.fullName}`} onClick={() => open('role', row)}><Shield size={17} /></button>
        <button className="icon-button" aria-label={(row.enabled ? 'Заблокировать ' : 'Разблокировать ') + row.fullName}
          onClick={() => open('enabled', row)}>{row.enabled ? <Lock size={16} /> : <Unlock size={16} />}</button>
        <button className="icon-button danger-icon" aria-label={`Удалить ${row.fullName}`} onClick={() => open('delete', row)}><Trash2 size={16} /></button>
      </div> },
  ]
  const account = dialog?.account
  return <>
    <PageHeader title={users ? 'Пользователи' : 'Клиенты'}
      description={users ? 'Учётные записи, права доступа и блокировки' : 'Контактные данные и история заказов клиентов'} />
    <section className="panel records-panel">
      <FilterPanel list={list} placeholder="ФИО, телефон или электронная почта"
        sorts={[option('fullName', 'По ФИО'), option('email', 'По email'), option('createdAt', 'По дате регистрации')]}>
        {users && <>
          <Select label="Роль" empty="Все роли" options={roleOptions} value={list.params.role || ''}
            onChange={(event) => list.change('role', event.target.value)} />
          <Select label="Активность" empty="Все записи" options={[option('true', 'Активные'), option('false', 'Заблокированные')]}
            value={list.params.enabled || ''} onChange={(event) => list.change('enabled', event.target.value)} />
        </>}
      </FilterPanel>
      <ListTable list={list} columns={columns} empty={users ? 'Пользователи не найдены' : 'Клиенты не найдены'} />
    </section>
    {dialog?.type === 'role' && <Modal title="Изменить роль" close={close} busy={mutation.busy}>
      <form className="modal-body stack" onSubmit={(event) => {
        event.preventDefault()
        const role = new FormData(event.currentTarget).get('role')
        mutation.run(`/users/${account.id}/role`, { method: 'PATCH', data: { role } }, 'Роль обновлена', done)
      }}>
        <p>{account.fullName} · {account.email}</p>
        <Select label="Новая роль" name="role" defaultValue={account.role} options={roleOptions} />
        <ErrorNotice message={mutation.error} />
        <div className="form-actions"><Button kind="secondary" disabled={mutation.busy} onClick={close}>Назад</Button>
          <Button type="submit" loading={mutation.busy}>Подтвердить смену роли</Button></div>
      </form>
    </Modal>}
    {dialog?.type === 'enabled' && <ConfirmDialog title={account.enabled ? 'Заблокировать пользователя?' : 'Разблокировать пользователя?'}
      message={account.fullName} label={account.enabled ? 'Заблокировать' : 'Разблокировать'} danger={account.enabled}
      busy={mutation.busy} error={mutation.error} close={close}
      confirm={() => mutation.run(`/users/${account.id}/enabled`, { method: 'PATCH', data: { enabled: !account.enabled } },
        account.enabled ? 'Пользователь заблокирован' : 'Пользователь разблокирован', done)} />}
    {dialog?.type === 'delete' && <ConfirmDialog title="Удалить пользователя?" message={account.fullName} label="Удалить" close={close}
      busy={mutation.busy} error={mutation.error} confirm={() => mutation.run(`/users/${account.id}`, { method: 'DELETE' }, 'Пользователь удалён', done)} />}
  </>
}

export function ClientDetailPage() {
  const { id } = useParams()
  const { data, error, loading, status } = useData(`/clients/${id}`)
  if (status === 403 || status === 404) return <Navigate to={`/${status}`} replace />
  if (error) return <ErrorNotice message={error} />
  if (loading || !data) return <LoadingSpinner />
  const { account, orderCount } = data
  return <>
    <PageHeader title={account.fullName} description="Профиль клиента"
      actions={<LinkButton to="/clients" kind="secondary">К списку клиентов</LinkButton>} />
    <section className="panel form-panel stack">
      <div className="section-head"><h2>Контактные данные</h2></div>
      <dl className="details-grid">
        <div><dt>Электронная почта</dt><dd>{account.email}</dd></div><div><dt>Телефон</dt><dd>{account.phone}</dd></div>
        <div><dt>Дата регистрации</dt><dd>{date(account.createdAt)}</dd></div><div><dt>Всего заказов</dt><dd>{orderCount}</dd></div>
      </dl>
    </section>
    <div className="section-head separate-heading"><h2>История заказов</h2></div>
    <OrdersList path={`/clients/${id}/orders`} />
  </>
}
