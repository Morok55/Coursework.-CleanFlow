import axios from 'axios'

const http = axios.create({ baseURL: '/api', timeout: 15000 })
let token
let pendingToken

// Одновременные операции используют один запрос за CSRF-токеном.
async function csrf() {
  if (!pendingToken) {
    pendingToken = http.get('/auth/csrf').then(({ data }) => data).finally(() => { pendingToken = null })
  }
  return pendingToken
}

/**
 * Отправляет запрос к REST API и добавляет CSRF-заголовок к операциям записи.
 * При отказе CSRF обновляет токен и повторяет операцию один раз.
 * @param {string} path путь относительно /api
 * @param {object} [options] метод, параметры, тело и сигнал отмены
 * @returns {Promise<*>} тело ответа сервера
 */
export async function request(path, { method = 'GET', params, data, signal } = {}) {
  const write = method !== 'GET'
  const call = () => http({ url: path, method, params, data, signal,
    headers: write ? { [token.headerName]: token.token } : undefined })
  try {
    if (write) token ||= await csrf()
    let result
    try {
      result = await call()
    } catch (error) {
      if (!write || error.response?.data?.code !== 'CSRF') throw error
      token = await csrf()
      result = await call()
    }
    return result.data
  } catch (error) {
    // Ошибку входа и проверку сессии при загрузке обрабатывает вызывающий компонент.
    if (error.response?.status === 401 && path !== '/auth/login' && path !== '/auth/me') {
      window.dispatchEvent(new Event('cleanflow-session-ended'))
    }
    throw error
  } finally {
    // После смены состояния сессии следующий запрос записи получает новый токен.
    if (path === '/auth/login' || path === '/auth/logout') token = null
  }
}

export function errorMessage(error) {
  if (error?.response?.data?.message) return error.response.data.message
  if (error?.response?.status === 502 || error?.response?.status === 503 || !error?.response) {
    return 'Сервер недоступен. Проверьте, запущено ли приложение, и повторите запрос.'
  }
  return 'Не удалось выполнить запрос. Попробуйте ещё раз.'
}

/**
 * Загружает все страницы справочника для полей выбора в формах.
 * @param {string} path путь списка относительно /api
 * @param {object} [params] фильтры списка
 * @param {AbortSignal} [signal] сигнал отмены для всей загрузки
 * @returns {Promise<Array>} записи справочника
 */
export async function allPages(path, params = {}, signal) {
  const first = await request(path, { params: { ...params, size: 50 }, signal })
  const items = [...first.content]
  for (let page = 1; page < first.totalPages; page++) {
    const next = await request(path, { params: { ...params, size: 50, page }, signal })
    items.push(...next.content)
  }
  return items
}
