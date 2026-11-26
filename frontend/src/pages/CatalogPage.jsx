import { useState } from 'react'
import { ArrowUpRight, Plus, Pencil, Power, Trash2 } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { useList } from '../hooks/useData'
import { useOptions } from '../hooks/useOptions'
import { useMutation } from '../hooks/useMutation'
import { Button, ConfirmDialog, ErrorNotice, FilterPanel, Input, LinkButton, ListTable, Modal, PageHeader, Select, Textarea } from '../components/ui'
import { money, option } from '../utils/format'

const nameSort = [option('name', 'По названию')]
const serviceSorts = [...nameSort, option('price', 'По стоимости'), option('durationDays', 'По сроку')]

export default function CatalogPage({ categories = false }) {
  const { user } = useAuth()
  const admin = user.role === 'ADMIN'
  const path = categories ? '/categories' : '/services'
  const list = useList(path, { sort: 'name' })
  const options = useOptions(categories ? null : '/categories')
  const categoryOptions = options.data.map((item) => option(item.id, item.name))
  const [dialog, setDialog] = useState(null)
  const mutation = useMutation()

  function open(type, row = null) { mutation.clear(); setDialog({ type, row }) }
  function close() { setDialog(null) }
  function done() { close(); list.reload() }
  function save(event) {
    event.preventDefault()
    const form = Object.fromEntries(new FormData(event.currentTarget))
    const data = categories ? form : { ...form, price: Number(form.price),
      durationDays: Number(form.durationDays), categoryId: Number(form.categoryId), active: form.active === 'true' }
    const row = dialog.row
    mutation.run(row ? `${path}/${row.id}` : path, { method: row ? 'PUT' : 'POST', data },
      row ? 'Изменения сохранены' : categories ? 'Категория добавлена' : 'Услуга добавлена', done)
  }
  const columns = [
    { key: 'name', label: 'Название', render: (row) => categories ? <strong>{row.name}</strong> :
      <button className="record-link text-left" onClick={() => open('detail', row)}>{row.name}</button> },
    ...(!categories ? [{ key: 'categoryName', label: 'Категория' }] : []),
    { key: 'description', label: 'Описание', className: 'description-cell' },
    ...(categories ? [{ key: 'serviceCount', label: 'Услуг', render: (row) => row.serviceCount }] : [
      { key: 'price', label: 'Стоимость', className: 'nowrap', render: (row) => money(row.price) },
      { key: 'durationDays', label: 'Срок', className: 'nowrap', render: (row) => `${row.durationDays} дн.` },
      ...(admin ? [{ key: 'active', label: 'Доступность', render: (row) => <span className={row.active ? 'badge status-READY' : 'badge badge-muted'}>
        {row.active ? 'Доступна' : 'Скрыта'}</span> }] : []),
    ]),
    { key: 'actions', label: 'Действия', render: (row) => <div className="row-actions">
      {!categories && !admin && <button className="icon-button" aria-label={`Открыть ${row.name}`} onClick={() => open('detail', row)}><ArrowUpRight size={17} /></button>}
      {admin && <>
        <button className="icon-button" aria-label={`Редактировать ${row.name}`} onClick={() => open('edit', row)}><Pencil size={16} /></button>
        {!categories && <button className="icon-button" aria-label={row.active ? `Деактивировать ${row.name}` : `Активировать ${row.name}`}
          onClick={() => open('active', row)}><Power size={16} /></button>}
        <button className="icon-button danger-icon" aria-label={`Удалить ${row.name}`} onClick={() => open('delete', row)}><Trash2 size={16} /></button>
      </>}
    </div> },
  ]
  const row = dialog?.row
  return <>
    <PageHeader title={categories ? 'Категории услуг' : 'Каталог услуг'}
      description={categories ? 'Группы услуг и количество позиций в каждой категории' : 'Услуги химчистки, цены и нормативные сроки'}
      actions={admin && <Button onClick={() => open('edit')}><Plus size={18} />{categories ? 'Добавить категорию' : 'Добавить услугу'}</Button>} />
    <ErrorNotice message={options.error} />
    <section className="panel records-panel">
      <FilterPanel list={list} placeholder={categories ? 'Название или описание категории' : 'Название или описание услуги'}
        sorts={categories ? nameSort : serviceSorts}>
        {!categories && <>
          <Select label="Категория" empty="Все категории" options={categoryOptions} value={list.params.categoryId || ''}
            onChange={(e) => list.change('categoryId', e.target.value)} />
          <Input type="number" min="0" step="0.01" label="Цена от, ₽" value={list.params.minPrice || ''} onChange={(e) => list.change('minPrice', e.target.value)} />
          <Input type="number" min="0" step="0.01" label="Цена до, ₽" value={list.params.maxPrice || ''} onChange={(e) => list.change('maxPrice', e.target.value)} />
          <Input type="number" min="1" label="Срок до, дней" value={list.params.maxDays || ''} onChange={(e) => list.change('maxDays', e.target.value)} />
          {admin && <Select label="Доступность" empty="Все услуги" options={[option('true', 'Активные'), option('false', 'Неактивные')]}
            value={list.params.active || ''} onChange={(e) => list.change('active', e.target.value)} />}
        </>}
      </FilterPanel>
      <ListTable list={list} columns={columns} empty={categories ? 'Категории не найдены' : 'Услуги не найдены'} />
    </section>

    {dialog?.type === 'detail' && <Modal title={row.name} close={close}>
      <div className="modal-body stack"><p>{row.description || 'Описание услуги отсутствует.'}</p>
        <dl className="details-grid"><div><dt>Категория</dt><dd>{row.categoryName}</dd></div>
          <div><dt>Стоимость</dt><dd>{money(row.price)}</dd></div><div><dt>Срок</dt><dd>{row.durationDays} дн.</dd></div></dl>
      </div>
      {row.active && <div className="modal-actions"><LinkButton to={`/orders/new?service=${row.id}`}>Оформить {admin ? 'заказ' : 'заявку'}</LinkButton></div>}
    </Modal>}
    {dialog?.type === 'edit' && <Modal title={row ? (categories ? 'Редактировать категорию' : 'Редактировать услугу')
      : (categories ? 'Новая категория' : 'Новая услуга')} close={close} busy={mutation.busy}>
      <form onSubmit={save} className="modal-body stack">
        <Input label="Название" name="name" required maxLength={categories ? 100 : 120} defaultValue={row?.name} issue={mutation.issues.name} />
        <Textarea label="Описание" name="description" maxLength={categories ? 600 : 1000} defaultValue={row?.description} issue={mutation.issues.description} />
        {!categories && <>
          <Select label="Категория" name="categoryId" empty="Выберите категорию" required options={categoryOptions}
            defaultValue={row?.categoryId || ''} issue={mutation.issues.categoryId} />
          <div className="two-columns">
            <Input label="Стоимость, ₽" name="price" type="number" min="0.01" max="9999999999.99" step="0.01" required defaultValue={row?.price} issue={mutation.issues.price} />
            <Input label="Срок, дней" name="durationDays" type="number" min="1" max="365" required defaultValue={row?.durationDays} issue={mutation.issues.durationDays} />
          </div>
          <Select label="Доступность" name="active" options={[option('true', 'Активна'), option('false', 'Неактивна')]}
            defaultValue={String(row?.active ?? true)} />
        </>}
        <ErrorNotice message={mutation.error} />
        <div className="form-actions"><Button kind="secondary" onClick={close} disabled={mutation.busy}>Отмена</Button>
          <Button type="submit" loading={mutation.busy}>Сохранить</Button></div>
      </form>
    </Modal>}
    {dialog?.type === 'delete' && <ConfirmDialog title={categories ? 'Удалить категорию?' : 'Удалить услугу?'}
      message={row.name} label="Удалить" close={close} busy={mutation.busy} error={mutation.error}
      confirm={() => mutation.run(`${path}/${row.id}`, { method: 'DELETE' }, 'Запись удалена', done)} />}
    {dialog?.type === 'active' && <ConfirmDialog title={row.active ? 'Деактивировать услугу?' : 'Активировать услугу?'}
      message={row.active ? `${row.name} исчезнет из каталога для новых заявок.` : `${row.name} снова будет доступна для заказа.`}
      label={row.active ? 'Деактивировать' : 'Активировать'} danger={row.active} close={close} busy={mutation.busy} error={mutation.error}
      confirm={() => mutation.run(`${path}/${row.id}/active`, { method: 'PATCH', data: { active: !row.active } }, 'Доступность изменена', done)} />}
  </>
}
