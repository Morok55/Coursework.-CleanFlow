import { useState } from 'react'
import { errorMessage, request } from '../api/client'
import { useToast } from '../context/ToastContext'

/** Управляет отправкой формы и разделяет общую ошибку и ошибки конкретных полей из REST API. */
export function useMutation() {
  const toast = useToast()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [issues, setIssues] = useState({})
  function clear() { setError(''); setIssues({}) }

  async function run(path, options, message, onSuccess) {
    clear()
    setBusy(true)
    try {
      const result = await request(path, options)
      if (message) toast(message)
      // Вызывающая форма решает, закрывать ли диалог, обновлять таблицу или переходить к карточке.
      onSuccess?.(result)
      return true
    } catch (failure) {
      setError(errorMessage(failure))
      setIssues(failure.response?.data?.fieldErrors || {})
      return false
    } finally { setBusy(false) }
  }
  return { busy, error, issues, clear, run, setError, setIssues }
}
