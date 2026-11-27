import { useEffect, useId, useRef, useState } from 'react'
import { ArrowLeft, ArrowRight, ChevronDown, CircleAlert, Inbox, LoaderCircle, Search, SlidersHorizontal, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import { roles, statuses } from '../utils/format'

export function Button({ children, kind = 'primary', loading = false, disabled, className = '', ...props }) {
  return <button type="button" {...props} disabled={disabled || loading} className={`button button-${kind} ${className}`}>
    {loading && <LoaderCircle className="spin" size={16} />}{children}
  </button>
}

export function LinkButton({ children, kind = 'primary', className = '', ...props }) {
  return <Link {...props} className={`button button-${kind} ${className}`}>{children}</Link>
}

export function Field({ label, issue, id, children }) {
  return <div className="field"><label htmlFor={id}>{label}</label>{children}
    {issue && <small id={id + '-error'} className="field-error">{issue}</small>}</div>
}

export function Input({ label, issue, ...props }) {
  const id = useId()
  return <Field label={label} issue={issue} id={id}>
    <input id={id} className="control" aria-invalid={Boolean(issue)} aria-describedby={issue ? id + '-error' : undefined} {...props} />
  </Field>
}

export function Textarea({ label, issue, ...props }) {
  const id = useId()
  return <Field label={label} issue={issue} id={id}>
    <textarea id={id} className="control" aria-invalid={Boolean(issue)} aria-describedby={issue ? id + '-error' : undefined} rows={3} {...props} />
  </Field>
}

export function Select({ label, options, empty, issue, ...props }) {
  const id = useId()
  return <Field label={label} issue={issue} id={id}>
    <select id={id} className="control" aria-invalid={Boolean(issue)} aria-describedby={issue ? id + '-error' : undefined} {...props}>
      {empty !== undefined && <option value="">{empty}</option>}
      {options.map(({ value, label: text }) => <option key={value} value={value}>{text}</option>)}
    </select>
  </Field>
}

export function PageHeader({ title, description, actions }) {
  return <div className="page-header">
    <div><h1>{title}</h1>{description && <p>{description}</p>}</div>
    {actions && <div className="actions">{actions}</div>}
  </div>
}

export function StatusBadge({ value }) {
  return <span className={`badge status-${value}`}>{statuses[value]}</span>
}

export function RoleBadge({ value }) {
  return <span className={`badge role-${value}`}>{roles[value]}</span>
}

export function EmptyState({ title = 'Записи не найдены', children }) {
  return <div className="empty-state"><Inbox size={26} /><strong>{title}</strong>{children}</div>
}

export function LoadingSpinner({ label = 'Загрузка…' }) {
  return <div className="loading" role="status"><LoaderCircle size={20} className="spin" />{label}</div>
}

export function ErrorNotice({ message, retry }) {
  if (!message) return null
  return <div className="error-notice" role="alert"><CircleAlert size={18} /><span>{message}</span>
    {retry && <Button kind="secondary" onClick={retry}>Повторить</Button>}
  </div>
}

export function DataTable({ columns, rows, empty = 'Записи не найдены' }) {
  if (!rows?.length) return <EmptyState title={empty} />
  return <div className="table-scroll" tabIndex={0} aria-label="Таблица записей"><table className="record-table" role="table">
    <thead role="rowgroup"><tr role="row">{columns.map(({ key, label, className }) => <th key={key} role="columnheader" scope="col" className={className}>{label}</th>)}</tr></thead>
    <tbody role="rowgroup">{rows.map((row) => <tr role="row" key={row.id ?? row.account?.id} className={row.overdue ? 'row-overdue' : undefined}>
      {columns.map(({ key, label, render, className }) => <td key={key} role="cell" className={className} data-column={key}>
        <span className="mobile-cell-label" aria-hidden="true">{label}</span>
        <div className="cell-value">{render ? render(row) : (row[key] || '—')}</div>
      </td>)}
    </tr>)}</tbody>
  </table></div>
}

export function Pagination({ list }) {
  const { data, params, change, lastPage, totalPages, totalElements } = list
  if (!data) return null
  const first = params.page + 1
  const range = first === lastPage + 1 ? first : `${first}–${lastPage + 1}`
  return <div className="pagination">
    <span className="pagination-total" aria-live="polite">
      Показано <strong>{list.rows.length} из {totalElements}</strong>
    </span>
    {list.canLoadMore && <Button kind="secondary" className="show-more" loading={list.loadingMore}
      disabled={list.loading || list.searchPending} onClick={list.loadMore}>
      Показать ещё {!list.loadingMore && <ChevronDown size={15} />}
    </Button>}
    <div className="pagination-controls">
      <Select label="На странице" options={[10, 20, 50].map((value) => ({ value, label: value }))}
        value={params.size} onChange={(event) => change('size', Number(event.target.value))} />
      <div className="page-buttons">
        <Button kind="secondary" aria-label="Предыдущая страница" disabled={list.loading || params.page === 0}
          onClick={() => change('page', params.page - 1)}><ArrowLeft size={15} /></Button>
        <span>{totalPages ? range : 0} / {totalPages}</span>
        <Button kind="secondary" aria-label="Следующая страница" disabled={list.loading || lastPage + 1 >= totalPages}
          onClick={() => change('page', lastPage + 1)}><ArrowRight size={15} /></Button>
      </div>
    </div>
  </div>
}

export function SearchInput({ value, onChange, placeholder }) {
  return <label className="search"><Search size={17} /><input type="search" aria-label="Поиск"
    value={value} onChange={(event) => onChange(event.target.value)} placeholder={placeholder} /></label>
}

export function FilterPanel({ list, placeholder, sorts, children }) {
  const [open, setOpen] = useState(false)
  const panelId = useId()
  return <div className="filters">
    <div className="filter-toolbar">
      <SearchInput value={list.q} onChange={list.search} placeholder={placeholder} />
      <Button kind="secondary" className={`filter-toggle${open || list.filterCount ? ' filter-toggle-active' : ''}`}
        aria-expanded={open} aria-controls={panelId} onClick={() => setOpen(!open)}>
        <SlidersHorizontal size={16} />Фильтры
        {list.filterCount > 0 && <span className="filter-count" aria-label={`Активных настроек: ${list.filterCount}`}>{list.filterCount}</span>}
        <ChevronDown className="filter-chevron" size={15} />
      </Button>
    </div>
    <div id={panelId} className="filter-details" hidden={!open}>
      <div className="filter-grid">
        {children}
        <Select label="Сортировка" options={sorts} value={list.params.sort ?? ''}
          onChange={(event) => list.change('sort', event.target.value)} />
        <Select label="Порядок" options={[{ value: 'asc', label: 'По возрастанию' }, { value: 'desc', label: 'По убыванию' }]}
          value={list.params.direction ?? 'asc'} onChange={(event) => list.change('direction', event.target.value)} />
      </div>
      <div className="filter-actions">
        <Button kind="quiet" disabled={!list.filterCount && !list.q} onClick={list.reset}>Сбросить</Button>
      </div>
    </div>
  </div>
}

export function ListTable({ list, columns, empty }) {
  return <div className="list-results" aria-busy={list.loading || list.loadingMore}>
    {!list.loading && list.error ? <ErrorNotice message={list.error} retry={list.reload} /> :
      list.loading && !list.data ? <LoadingSpinner /> : <>
        <DataTable columns={columns} rows={list.rows} empty={empty} />
        <ErrorNotice message={list.moreError} />
        <Pagination list={list} />
      </>}
  </div>
}

export function StatCard({ label, value, icon: Icon, color = 'teal' }) {
  return <div className="stat-card"><div className={`stat-icon stat-${color}`}>{Icon && <Icon size={19} />}</div>
    <span>{label}</span><strong>{value}</strong></div>
}

export function Modal({ title, children, close, busy }) {
  const dialog = useRef(null)
  useEffect(() => {
    const element = dialog.current
    const previous = document.activeElement
    // Нативный диалог удерживает фокус внутри, а при закрытии возвращаем фокус на исходный элемент.
    element.showModal()
    return () => {
      if (element.open) element.close()
      if (previous instanceof HTMLElement && previous.isConnected) previous.focus()
    }
  }, [])
  return <dialog ref={dialog} className="modal" aria-labelledby="modal-title" onCancel={(event) => {
    event.preventDefault()
    if (!busy) close()
  }}>
    <div className="modal-header"><h2 id="modal-title">{title}</h2>
      <button type="button" className="icon-button" onClick={close} disabled={busy} aria-label="Закрыть окно"><X size={20} /></button>
    </div>
    {children}
  </dialog>
}

export function ConfirmDialog({ title, message, confirm, close, busy, error, label = 'Подтвердить', danger = true }) {
  return <Modal title={title} close={close} busy={busy}>
    <p className="modal-copy">{message}</p><ErrorNotice message={error} />
    <div className="modal-actions"><Button kind="secondary" disabled={busy} onClick={close}>Назад</Button>
      <Button kind={danger ? 'danger' : 'primary'} loading={busy} onClick={confirm}>{label}</Button></div>
  </Modal>
}
