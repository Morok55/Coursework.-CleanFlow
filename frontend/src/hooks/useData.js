import { useEffect, useRef, useState } from 'react'
import { errorMessage, request } from '../api/client'

/**
 * Загружает данные при изменении пути, параметров или номера обновления.
 * Предыдущий запрос отменяется при смене параметров или размонтировании.
 * @param {string|null} path путь API или null, если запрос пока не нужен
 * @param {object} [params] параметры запроса
 * @param {number} [revision] номер принудительного обновления
 * @returns {{data: *, loading: boolean, error: string, status: number|undefined}} состояние запроса
 */
export function useData(path, params, revision = 0) {
  const [state, setState] = useState({ data: null, loading: Boolean(path), error: '', status: undefined })
  // Эффект зависит от значений фильтров, даже если компонент создаёт новый объект при отрисовке.
  const serialized = JSON.stringify(params ?? {})
  const key = JSON.stringify([path, serialized, revision])
  useEffect(() => {
    if (!path) return
    const control = new AbortController()
    setState((previous) => ({ ...previous, loading: true, error: '', status: undefined }))
    request(path, { params: JSON.parse(serialized), signal: control.signal })
      .then((data) => { if (!control.signal.aborted) setState({ data, loading: false, error: '', key }) })
      .catch((error) => { if (!control.signal.aborted) setState({ data: null, loading: false,
        error: errorMessage(error), status: error.response?.status, key }) })
    return () => control.abort()
  }, [path, serialized, key])
  return { ...state, loading: state.loading || Boolean(path && state.key !== key) }
}

/**
 * Связывает поиск с задержкой, серверную пагинацию и фильтры таблицы.
 * @param {string} path путь списка
 * @param {object} [defaults] начальные параметры, которые возвращает сброс
 * @param {object} [fixed] обязательные параметры для каждого запроса
 */
export function useList(path, defaults = {}, fixed = {}) {
  const [q, setQ] = useState('')
  const [delayed, setDelayed] = useState('')
  const [params, setParams] = useState({ size: 10, page: 0, ...defaults })
  const [revision, setRevision] = useState(0)
  const [extra, setExtra] = useState(null)
  const pending = useRef(null)
  useEffect(() => {
    const value = q.trim()
    if (value === delayed) return
    const timer = setTimeout(() => {
      setDelayed(value)
      setParams((previous) => ({ ...previous, page: 0 }))
    }, 320)
    return () => clearTimeout(timer)
  }, [q, delayed])
  const clean = Object.fromEntries(Object.entries({ ...params, ...fixed, q: delayed })
    .filter(([, value]) => value !== '' && value !== undefined && value !== null))
  const result = useData(path, clean, revision)
  const key = JSON.stringify([path, clean, revision])
  const currentExtra = extra?.key === key ? extra : null
  const lastPage = currentExtra?.page ?? params.page
  const totalPages = currentExtra?.totalPages ?? result.data?.totalPages ?? 0
  const canLoadMore = lastPage + 1 < totalPages
  const rows = [...(result.data?.content ?? []), ...(currentExtra?.rows ?? [])]
  const filterCount = Object.entries(params).filter(([name, value]) =>
    !['page', 'size', 'sort', 'direction'].includes(name) && value !== '' && value != null &&
    value !== defaults[name]).length +
    Number(params.sort !== defaults.sort || (params.direction ?? 'asc') !== (defaults.direction ?? 'asc'))

  useEffect(() => {
    setExtra(null)
    return () => {
      pending.current?.abort()
      pending.current = null
    }
  }, [key])

  async function loadMore() {
    if (pending.current || result.loading || q.trim() !== delayed || !canLoadMore) return
    const control = new AbortController()
    pending.current = control
    setExtra({ ...currentExtra, key, loading: true, error: '' })
    try {
      const next = await request(path, { params: { ...clean, page: lastPage + 1 }, signal: control.signal })
      if (control.signal.aborted) return
      // При обновлении списка на сервере одна запись может сдвинуться на следующую страницу.
      const ids = new Set(rows.map((row) => row.id ?? row.account?.id))
      const added = next.content.filter((row) => !ids.has(row.id ?? row.account?.id))
      setExtra({ key, rows: [...(currentExtra?.rows ?? []), ...added], page: next.page,
        totalPages: next.totalPages, totalElements: next.totalElements })
    } catch (error) {
      if (!control.signal.aborted) setExtra({ ...currentExtra, key, loading: false, error: errorMessage(error) })
    } finally {
      if (pending.current === control) pending.current = null
    }
  }

  const change = (key, value) => setParams((previous) => ({ ...previous, [key]: value,
    page: key === 'page' ? value : 0 }))
  const reset = () => { setQ(''); setDelayed(''); setParams({ size: 10, page: 0, ...defaults }) }
  function reload() { setRevision((previous) => previous + 1) }
  useEffect(() => {
    // После удаления последней строки на странице возвращаемся к последней доступной странице.
    if (!result.loading && result.data?.totalPages > 0 && params.page >= result.data.totalPages) {
      change('page', result.data.totalPages - 1)
    }
  }, [result.loading, result.data, params.page])
  return { ...result, params, q, search: setQ, change, reset, reload, rows, filterCount, lastPage, totalPages,
    totalElements: currentExtra?.totalElements ?? result.data?.totalElements, canLoadMore, loadMore,
    loadingMore: Boolean(currentExtra?.loading), moreError: currentExtra?.error, searchPending: q.trim() !== delayed }
}
