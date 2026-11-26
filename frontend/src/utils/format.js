export const roles = { CLIENT: 'Клиент', EMPLOYEE: 'Сотрудник', ADMIN: 'Администратор' }
export const statuses = {
  NEW: 'Новая заявка', ACCEPTED: 'Принят', IN_PROGRESS: 'В обработке',
  READY: 'Готов к выдаче', COMPLETED: 'Выдан', CANCELLED: 'Отменён',
}
export const statusColors = {
  NEW: '#477cbc', ACCEPTED: '#7159ad', IN_PROGRESS: '#cb8b1e',
  READY: '#0f8b81', COMPLETED: '#4a8a5a', CANCELLED: '#af5861',
}
export const transitions = {
  ACCEPTED: 'Принять заявку', IN_PROGRESS: 'Начать обработку', READY: 'Отметить готовым',
  COMPLETED: 'Выдать заказ', CANCELLED: 'Отменить заявку',
}
export const roleOptions = Object.entries(roles).map(([value, label]) => ({ value, label }))
export const statusOptions = Object.entries(statuses).map(([value, label]) => ({ value, label }))
export const money = (value) => value == null ? '—' : new Intl.NumberFormat('ru-RU', {
  style: 'currency', currency: 'RUB', maximumFractionDigits: 2, minimumFractionDigits: 0,
}).format(value)
const dateFormat = new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'Europe/Moscow' })
const dateTimeFormat = new Intl.DateTimeFormat('ru-RU', {
  day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Moscow',
})
export const date = (value) => value ? dateFormat.format(new Date(value)) : '—'
export const dateTime = (value) => value ? dateTimeFormat.format(new Date(value)) : '—'
export const shortDate = (value) => value?.split('-').slice(1).reverse().join('.')
export const option = (value, label) => ({ value, label })
export const number = (value) => value == null ? '—' : new Intl.NumberFormat('ru-RU').format(value)
export const onlyDates = (value) => value ? value.slice(0, 10) : ''
