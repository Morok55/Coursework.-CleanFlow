import { createContext, useContext, useEffect, useRef, useState } from 'react'
import { CheckCircle2, CircleAlert, X } from 'lucide-react'

const ToastContext = createContext(null)

export function ToastProvider({ children }) {
  const [toast, setToast] = useState(null)
  const timer = useRef()
  useEffect(() => () => clearTimeout(timer.current), [])
  function show(message, error = false) {
    clearTimeout(timer.current)
    setToast({ message, error })
    timer.current = setTimeout(() => setToast(null), 5000)
  }
  return <ToastContext.Provider value={show}>
    {children}
    {toast && <div className={'toast ' + (toast.error ? 'toast-error' : '')} role={toast.error ? 'alert' : 'status'}>
      {toast.error ? <CircleAlert size={19} /> : <CheckCircle2 size={19} />}
      <span>{toast.message}</span><button className="icon-button" aria-label="Закрыть уведомление" onClick={() => setToast(null)}><X size={16} /></button>
    </div>}
  </ToastContext.Provider>
}
export function useToast() { return useContext(ToastContext) }
