import { beforeEach, expect, it, vi } from 'vitest'

const transport = vi.hoisted(() => Object.assign(vi.fn(), { get: vi.fn() }))
vi.mock('axios', () => ({ default: { create: () => transport } }))

let client
beforeEach(async () => {
  vi.resetModules()
  transport.mockReset()
  transport.get.mockReset()
  client = await import('../src/api/client')
})

it('обновляет CSRF после отказа и повторяет запрос с новым заголовком', async () => {
  transport.get
    .mockResolvedValueOnce({ data: { headerName: 'X-CSRF', token: 'old' } })
    .mockResolvedValueOnce({ data: { headerName: 'X-CSRF', token: 'new' } })
  transport.mockRejectedValueOnce({ response: { data: { code: 'CSRF' } } })
    .mockResolvedValueOnce({ data: { id: 7 } })
  const data = { comment: 'Готово' }
  await expect(client.request('/orders', { method: 'POST', data })).resolves.toEqual({ id: 7 })
  expect(transport).toHaveBeenNthCalledWith(1, expect.objectContaining({ data, headers: { 'X-CSRF': 'old' } }))
  expect(transport).toHaveBeenNthCalledWith(2, expect.objectContaining({ data, headers: { 'X-CSRF': 'new' } }))
})

it('делит получение CSRF между параллельными запросами и сбрасывает токен при выходе', async () => {
  transport.get.mockResolvedValue({ data: { headerName: 'X-CSRF', token: 'value' } })
  transport.mockResolvedValue({ data: {} })
  await Promise.all([client.request('/a', { method: 'POST' }), client.request('/b', { method: 'POST' })])
  expect(transport.get).toHaveBeenCalledTimes(1)
  await client.request('/auth/logout', { method: 'POST' })
  await client.request('/auth/login', { method: 'POST' })
  expect(transport.get).toHaveBeenCalledTimes(2)
})

it('сообщает о завершении сессии только для защищённых запросов', async () => {
  const receiver = vi.fn()
  window.addEventListener('cleanflow-session-ended', receiver)
  try {
    const unauthorized = { response: { status: 401 } }
    transport.mockRejectedValue(unauthorized)
    await expect(client.request('/auth/me')).rejects.toBe(unauthorized)
    expect(receiver).not.toHaveBeenCalled()
    await expect(client.request('/orders')).rejects.toBe(unauthorized)
    expect(receiver).toHaveBeenCalledTimes(1)
  } finally {
    window.removeEventListener('cleanflow-session-ended', receiver)
  }
})

it('загружает все страницы справочника и сохраняет параметры фильтра и отмены', async () => {
  transport.mockResolvedValueOnce({ data: { content: ['first'], totalPages: 2 } })
    .mockResolvedValueOnce({ data: { content: ['second'] } })
  const signal = new AbortController().signal
  await expect(client.allPages('/services', { active: true }, signal)).resolves.toEqual(['first', 'second'])
  expect(transport).toHaveBeenLastCalledWith(expect.objectContaining({
    url: '/services', params: { active: true, page: 1, size: 50 }, signal,
  }))
})

it('использует сообщение API и различает недоступность сервера и отказ запроса', () => {
  expect(client.errorMessage({ response: { data: { message: 'Недопустимый срок' } } })).toBe('Недопустимый срок')
  expect(client.errorMessage({ response: { status: 503 } })).toMatch(/Сервер недоступен/)
  expect(client.errorMessage(new Error())).toMatch(/Сервер недоступен/)
  expect(client.errorMessage({ response: { status: 403 } })).toMatch(/Не удалось/)
})
