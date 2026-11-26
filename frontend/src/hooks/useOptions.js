import { useEffect, useState } from 'react'
import { allPages, errorMessage } from '../api/client'

/** Загружает справочник для поля выбора и отменяет запросы, если форма закрыта или фильтры изменились. */
export function useOptions(path, params = {}) {
  const [state, setState] = useState({ data: [], loading: Boolean(path), error: '' })
  const serialized = JSON.stringify(params)
  useEffect(() => {
    if (!path) return
    const control = new AbortController()
    setState({ data: [], loading: true, error: '' })
    allPages(path, JSON.parse(serialized), control.signal)
      .then((data) => { if (!control.signal.aborted) setState({ data, loading: false, error: '' }) })
      .catch((error) => { if (!control.signal.aborted) setState({ data: [], loading: false, error: errorMessage(error) }) })
    return () => control.abort()
  }, [path, serialized])
  return state
}
