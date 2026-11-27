import '@testing-library/jest-dom/vitest'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterAll, afterEach, beforeAll, beforeEach, expect, it, vi } from 'vitest'
import { AuthProvider } from '../src/context/AuthContext'
import { ToastProvider } from '../src/context/ToastContext'
import { ProtectedRoute, RoleGuard } from '../src/components/RouteGuards'
import AuthPage from '../src/pages/AuthPage'
import OrderFormPage from '../src/pages/OrderFormPage'
import OrderDetailPage from '../src/pages/OrderDetailPage'
import CatalogPage from '../src/pages/CatalogPage'
import AppLayout from '../src/layouts/AppLayout'
import AboutPage from '../src/pages/AboutPage'
import DashboardPage from '../src/pages/DashboardPage'
import ErrorPage from '../src/pages/ErrorPage'
import OrdersPage from '../src/pages/OrdersPage'
import PeoplePage, { ClientDetailPage } from '../src/pages/PeoplePage'
import ProfilePage from '../src/pages/ProfilePage'
import StatisticsPage from '../src/pages/StatisticsPage'
import { allPages, request } from '../src/api/client'

vi.mock('../src/api/client', () => ({
  request: vi.fn(), allPages: vi.fn(), errorMessage: (error) => error.message,
}))

const client = { id: 1, role: 'CLIENT', fullName: 'Анна Иванова', email: 'anna@example.test',
  phone: '+79001234567', createdAt: '2026-01-02T10:00:00Z' }
const services = [
  { id: 4, name: 'Пальто', price: 120.25, durationDays: 3 },
  { id: 5, name: 'Плед', price: 50.5, durationDays: 5 },
]

function app(path, detail = false) {
  return render(<MemoryRouter initialEntries={[path]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
    <ToastProvider><AuthProvider><Routes>
      <Route path="/login" element={<AuthPage />} />
      <Route path="/register" element={<AuthPage register />} />
      <Route path="/403" element={<h1>Доступ запрещён</h1>} />
      <Route path="/404" element={<h1>Заказ отсутствует</h1>} />
      <Route element={<ProtectedRoute />}>
        <Route path="/dashboard" element={<h1>Панель заказов</h1>} />
        <Route path="/orders/new" element={<OrderFormPage />} />
        <Route path="/orders/:id/edit" element={<OrderFormPage edit />} />
        <Route path="/orders/:id" element={detail ? <OrderDetailPage /> : <h1>Карточка заказа</h1>} />
        <Route path="/services" element={<CatalogPage />} />
        <Route path="/statistics" element={<StatisticsPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route element={<RoleGuard roles={['ADMIN']} />}>
          <Route path="/users" element={<h1>Пользователи</h1>} />
        </Route>
      </Route>
    </Routes></AuthProvider></ToastProvider>
  </MemoryRouter>)
}

function workspace(path) {
  return render(<MemoryRouter initialEntries={[path]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
    <ToastProvider><AuthProvider><Routes>
      <Route path="/login" element={<AuthPage />} />
      <Route element={<ProtectedRoute />}>
        <Route element={<AppLayout />}>
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/orders" element={<OrdersPage />} />
          <Route path="/users" element={<PeoplePage users />} />
          <Route path="/clients" element={<PeoplePage />} />
          <Route path="/clients/:id" element={<ClientDetailPage />} />
          <Route path="/about" element={<AboutPage />} />
          <Route path="*" element={<ErrorPage />} />
        </Route>
      </Route>
    </Routes></AuthProvider></ToastProvider>
  </MemoryRouter>)
}

const dialogMethods = {
  showModal() { this.open = true },
  close() { this.open = false },
}
const dialogDescriptors = new Map()
beforeAll(() => {
  // jsdom не реализует модальность. Диалог остаётся доступен для проверки его формы.
  for (const [name, value] of Object.entries(dialogMethods)) {
    dialogDescriptors.set(name, Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, name))
    Object.defineProperty(HTMLDialogElement.prototype, name, { configurable: true, value })
  }
})
afterAll(() => {
  for (const [name, original] of dialogDescriptors) {
    if (original) Object.defineProperty(HTMLDialogElement.prototype, name, original)
    else delete HTMLDialogElement.prototype[name]
  }
})
beforeEach(() => {
  request.mockReset()
  allPages.mockReset().mockResolvedValue(services)
})
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

it('отправляет гостя на вход, показывает ошибку входа и восстанавливает доступ после успеха', async () => {
  const user = userEvent.setup()
  request.mockRejectedValueOnce({ response: { status: 401 } })
    .mockRejectedValueOnce(new Error('Неверные учётные данные')).mockResolvedValueOnce(client)
  app('/dashboard')
  await screen.findByRole('heading', { name: 'Войти в CleanFlow' })
  await user.type(screen.getByLabelText('Электронная почта'), client.email)
  const password = screen.getByLabelText('Пароль', { exact: true })
  await user.type(password, 'demo1234')
  await user.click(screen.getByRole('button', { name: 'Показать пароль' }))
  expect(password).toHaveAttribute('type', 'text')
  await user.click(screen.getByRole('button', { name: 'Войти' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Неверные учётные данные')
  await user.click(screen.getByRole('button', { name: 'Войти' }))
  expect(await screen.findByRole('heading', { name: 'Панель заказов' })).toBeVisible()
  expect(request).toHaveBeenLastCalledWith('/auth/login', { method: 'POST', data: { email: client.email, password: 'demo1234' } })
  act(() => window.dispatchEvent(new Event('cleanflow-session-ended')))
  expect(await screen.findByRole('alert')).toHaveTextContent('Сессия завершилась')
})

it('отклоняет разные пароли при регистрации и не передаёт подтверждение на сервер', async () => {
  const user = userEvent.setup()
  request.mockRejectedValueOnce({ response: { status: 401 } }).mockResolvedValueOnce(client)
  app('/register')
  await user.type(await screen.findByLabelText('ФИО'), client.fullName)
  await user.type(screen.getByLabelText('Электронная почта'), client.email)
  await user.type(screen.getByLabelText('Телефон'), client.phone)
  await user.type(screen.getByLabelText('Пароль', { exact: true }), 'demo1234')
  const confirmation = screen.getByLabelText('Повторите пароль')
  await user.type(confirmation, 'wrong1234')
  await user.click(screen.getByRole('button', { name: 'Зарегистрироваться' }))
  expect(screen.getByText('Пароли должны совпадать')).toBeVisible()
  expect(request).toHaveBeenCalledTimes(1)
  await user.clear(confirmation)
  await user.type(confirmation, 'demo1234')
  await user.click(screen.getByRole('button', { name: 'Зарегистрироваться' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Учётная запись создана')
  expect(request).toHaveBeenLastCalledWith('/auth/register', { method: 'POST',
    data: { fullName: client.fullName, email: client.email, phone: client.phone, password: 'demo1234' } })
})

it('не открывает административный маршрут клиенту и открывает его администратору', async () => {
  request.mockResolvedValueOnce(client).mockResolvedValueOnce({ ...client, role: 'ADMIN' })
  const first = app('/users')
  expect(await screen.findByRole('heading', { name: 'Доступ запрещён' })).toBeVisible()
  first.unmount()
  app('/users')
  expect(await screen.findByRole('heading', { name: 'Пользователи' })).toBeVisible()
})

it('предвыбирает услугу, обновляет предварительный срок и отправляет позицию без цены', async () => {
  const user = userEvent.setup()
  request.mockResolvedValueOnce(client).mockResolvedValueOnce({ summary: { id: 9 } })
  const { container } = app('/orders/new?service=4')
  const selected = await screen.findByLabelText('Услуга')
  expect(selected).toHaveValue('4')
  expect(screen.getByRole('button', { name: 'Удалить позицию 1' })).toBeDisabled()
  await user.click(screen.getByRole('button', { name: 'Добавить позицию' }))
  await user.selectOptions(screen.getAllByLabelText('Услуга')[1], '5')
  expect(container.querySelector('.summary-total dd')).toHaveTextContent(/170,75/)
  expect(screen.getByText('5 дн.')).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Удалить позицию 1' }))
  await user.type(screen.getByLabelText('Описание изделия'), 'Шерсть')
  await user.click(screen.getByRole('button', { name: 'Оформить заявку' }))
  expect(await screen.findByRole('heading', { name: 'Карточка заказа' })).toBeVisible()
  expect(request).toHaveBeenLastCalledWith('/orders', { method: 'POST',
    data: { clientId: null, comment: '', dueDate: null, items: [{ id: undefined, serviceId: 5, quantity: 1, itemDescription: 'Шерсть' }] } })
})

it('при редактировании сохраняет идентификатор и использует историческую цену', async () => {
  const user = userEvent.setup()
  request.mockResolvedValueOnce({ ...client, role: 'EMPLOYEE' })
    .mockResolvedValueOnce({ editable: true,
      summary: { id: 9, orderNumber: 'CF-9', client, status: 'ACCEPTED', dueDate: '2026-12-05' },
      items: [{ id: 6, serviceId: 4, serviceName: 'Пальто', quantity: 2, unitPrice: 99.99, durationDays: 8 }],
    }).mockResolvedValueOnce({ summary: { id: 9 } })
  const { container } = app('/orders/9/edit')
  await screen.findByRole('heading', { name: 'Редактирование CF-9' })
  expect(container.querySelector('.summary-total dd')).toHaveTextContent(/199,98/)
  expect(screen.getByText('8 дн.')).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Сохранить изменения' }))
  expect(await screen.findByRole('heading', { name: 'Карточка заказа' })).toBeVisible()
  expect(request).toHaveBeenLastCalledWith('/orders/9', { method: 'PUT',
    data: { clientId: null, comment: '', dueDate: '2026-12-05', items: [{ id: 6, serviceId: 4, quantity: 2, itemDescription: '' }] } })
})

it('показывает ошибки поля профиля и обновляет имя после исправления', async () => {
  const user = userEvent.setup()
  request.mockResolvedValueOnce(client).mockRejectedValueOnce({
    message: 'Проверьте данные', response: { data: { fieldErrors: { fullName: 'Имя слишком короткое' } } },
  }).mockResolvedValueOnce({ ...client, fullName: 'Анна Петрова' })
  app('/profile')
  const name = await screen.findByLabelText('ФИО')
  await user.clear(name)
  await user.type(name, 'А')
  await user.click(screen.getByRole('button', { name: 'Сохранить профиль' }))
  expect(await screen.findByText('Имя слишком короткое')).toBeVisible()
  await user.clear(name)
  await user.type(name, 'Анна Петрова')
  await user.click(screen.getByRole('button', { name: 'Сохранить профиль' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Данные профиля сохранены')
  expect(screen.getByLabelText('ФИО')).toHaveValue('Анна Петрова')
})

it('открывает сведения об услуге и подставляет выбранную услугу в ссылку заказа', async () => {
  const user = userEvent.setup()
  const entry = { ...services[0], active: true, categoryId: 7, categoryName: 'Одежда', description: 'Сухая чистка' }
  request.mockResolvedValueOnce(client).mockResolvedValueOnce({ content: [entry], totalPages: 1, totalElements: 1 })
  allPages.mockResolvedValue([{ id: 7, name: 'Одежда' }])
  app('/services')
  expect(await screen.findByRole('button', { name: 'Пальто' })).toBeVisible()
  expect(screen.queryByRole('button', { name: 'Добавить услугу' })).not.toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Открыть Пальто' }))
  const dialog = screen.getByRole('dialog')
  expect(within(dialog).getByText('Сухая чистка')).toBeVisible()
  expect(within(dialog).getByRole('link', { name: 'Оформить заявку' })).toHaveAttribute('href', '/orders/new?service=4')
})

it('даёт администратору сохранить услугу с числовыми параметрами и перезагружает таблицу', async () => {
  const user = userEvent.setup()
  const empty = { content: [], totalPages: 0, totalElements: 0 }
  request.mockResolvedValueOnce({ ...client, role: 'ADMIN' }).mockResolvedValueOnce(empty)
    .mockResolvedValueOnce({ id: 8 }).mockResolvedValueOnce(empty)
  allPages.mockResolvedValue([{ id: 7, name: 'Одежда' }])
  app('/services')
  await screen.findByText('Услуги не найдены')
  await user.click(screen.getByRole('button', { name: 'Добавить услугу' }))
  const form = within(screen.getByRole('dialog'))
  await user.type(form.getByLabelText('Название'), 'Пятна')
  await user.selectOptions(form.getByLabelText('Категория'), '7')
  await user.type(form.getByLabelText('Стоимость, ₽', { exact: true }), '99.99')
  await user.type(form.getByLabelText('Срок, дней', { exact: true }), '3')
  await user.selectOptions(form.getByLabelText('Доступность'), 'false')
  await user.click(form.getByRole('button', { name: 'Сохранить' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(request).toHaveBeenCalledWith('/services', { method: 'POST',
    data: { name: 'Пятна', description: '', categoryId: 7, price: 99.99, durationDays: 3, active: false } })
  expect(request.mock.calls.filter(([path, options]) => path === '/services' && options.params)).toHaveLength(2)
})

it('передаёт дату принятия заказа и обновляет историю после смены статуса', async () => {
  const user = userEvent.setup()
  const summary = { orderNumber: 'CF-9', status: 'NEW', client, totalAmount: 50.5, itemCount: 1 }
  const order = { summary, editable: true, deletable: true, estimatedDays: 4, suggestedDueDate: '2026-12-05',
    availableStatuses: ['ACCEPTED', 'CANCELLED'], items: [], history: [] }
  request.mockResolvedValueOnce({ ...client, role: 'EMPLOYEE' }).mockResolvedValueOnce(order)
    .mockResolvedValueOnce({}).mockResolvedValueOnce({ ...order, summary: { ...summary, status: 'ACCEPTED' },
      availableStatuses: ['IN_PROGRESS'], history: [{ id: 1, newStatus: 'ACCEPTED', changedBy: client, comment: 'Готово' }] })
  app('/orders/9', true)
  await user.click(await screen.findByRole('button', { name: 'Принять заявку' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(dialog.getByLabelText('Плановая дата готовности')).toHaveValue('2026-12-05')
  await user.type(dialog.getByLabelText('Комментарий к статусу'), 'Готово')
  await user.click(dialog.getByRole('button', { name: 'Принять заявку' }))
  expect(await screen.findByText('Готово')).toBeVisible()
  expect(request).toHaveBeenCalledWith('/orders/9/status',
    { method: 'PATCH', data: { status: 'ACCEPTED', dueDate: '2026-12-05', comment: 'Готово' } })
})

it('ждёт обе даты отчёта и обновляет данные для выбранного периода', async () => {
  const user = userEvent.setup()
  const report = { from: '2026-11-01', to: '2026-11-05', users: 8, clients: 5,
    totals: { totalOrders: 3, overdue: 0, averageHours: null }, statuses: [], daily: [], popular: [] }
  request.mockResolvedValueOnce({ ...client, role: 'EMPLOYEE' }).mockResolvedValue(report)
  app('/statistics')
  expect(await screen.findByText('Всего заказов')).toBeVisible()
  await user.selectOptions(screen.getByLabelText('Период отчёта'), 'CUSTOM')
  expect(screen.getByRole('alert')).toHaveTextContent('Укажите обе даты')
  fireEvent.change(screen.getByLabelText('Начало периода'), { target: { value: '2026-11-01' } })
  expect(screen.getByRole('button', { name: 'Обновить' })).toBeDisabled()
  fireEvent.change(screen.getByLabelText('Конец периода'), { target: { value: '2026-11-05' } })
  await waitFor(() => expect(request.mock.lastCall[1].params).toEqual({ period: 'CUSTOM', from: '2026-11-01', to: '2026-11-05' }))
  const calls = request.mock.calls.length
  await user.click(screen.getByRole('button', { name: 'Обновить' }))
  await waitFor(() => expect(request).toHaveBeenCalledTimes(calls + 1))
})

it('показывает сводку и меню клиента, открывает сведения о проекте и завершает сессию', async () => {
  vi.stubGlobal('matchMedia', () => new EventTarget())
  const user = userEvent.setup()
  request.mockResolvedValueOnce(client).mockResolvedValueOnce({
    totals: { totalOrders: 3 }, statuses: [{ status: 'NEW', value: 1 }, { status: 'READY', value: 1 }],
    upcoming: [{ id: 9, orderNumber: 'CF-9', dueDate: '2026-12-05', status: 'READY' }], recent: [],
  }).mockResolvedValueOnce({})
  workspace('/dashboard')
  expect(await screen.findByRole('link', { name: /CF-9/ })).toHaveAttribute('href', '/orders/9')
  expect(screen.queryByRole('link', { name: 'Пользователи' })).not.toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Открыть меню' }))
  const menu = screen.getByRole('dialog', { name: 'Меню CleanFlow' })
  await user.click(within(menu).getByRole('link', { name: 'Об авторе' }))
  expect(menu).not.toBeVisible()
  expect(await screen.findByRole('heading', { name: 'Об авторе' })).toBeVisible()
  expect(screen.getByText('Руководитель')).toBeVisible()
  expect(screen.queryByRole('button', { name: 'Закрыть навигацию' })).not.toBeInTheDocument()
  const profile = screen.getByRole('button', { name: 'Меню профиля' })
  await user.click(profile)
  await user.keyboard('{Escape}')
  expect(profile).toHaveAttribute('aria-expanded', 'false')
  await user.click(profile)
  await user.click(screen.getByRole('button', { name: 'Выйти' }))
  expect(await screen.findByRole('heading', { name: 'Войти в CleanFlow' })).toBeVisible()
  expect(request).toHaveBeenLastCalledWith('/auth/logout', { method: 'POST' })
})

it('разрешает клиенту отменять новые заявки через подтверждение', async () => {
  const user = userEvent.setup()
  const entry = { id: 9, orderNumber: 'CF-9', status: 'NEW', client, totalAmount: 500, itemCount: 1 }
  const rows = (row) => ({ content: [row], totalPages: 1, totalElements: 1 })
  request.mockResolvedValueOnce(client).mockResolvedValueOnce(rows(entry))
    .mockResolvedValueOnce({}).mockResolvedValueOnce(rows({ ...entry, status: 'CANCELLED' }))
  workspace('/orders')
  await user.click(await screen.findByRole('button', { name: 'Отменить заявку CF-9' }))
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Отменить заявку' }))
  expect(await screen.findByRole('cell', { name: 'Отменён' })).toBeVisible()
  expect(screen.queryByRole('button', { name: 'Отменить заявку CF-9' })).not.toBeInTheDocument()
  expect(request).toHaveBeenCalledWith('/orders/9/status', { method: 'PATCH', data: { status: 'CANCELLED' } })
})

it('показывает персоналу историю заказов только выбранного клиента', async () => {
  const user = userEvent.setup()
  const account = { account: client, orderCount: 1 }
  request.mockImplementation(async (path) => ({
    '/auth/me': { ...client, id: 2, role: 'EMPLOYEE', fullName: 'Сотрудник' },
    '/clients': { content: [account], totalPages: 1, totalElements: 1 },
    '/clients/1': account,
    '/employees': [{ id: 2, fullName: 'Сотрудник' }],
    '/clients/1/orders': { content: [{ id: 9, orderNumber: 'CF-9', status: 'ACCEPTED',
      client, totalAmount: 500, itemCount: 1 }], totalPages: 1, totalElements: 1 },
  })[path])
  workspace('/clients')
  await user.click(await screen.findByRole('link', { name: client.fullName }))
  expect(await screen.findByRole('heading', { name: 'История заказов' })).toBeVisible()
  expect(await screen.findByRole('link', { name: 'CF-9' })).toHaveAttribute('href', '/orders/9')
  expect(request).toHaveBeenCalledWith('/clients/1/orders', expect.objectContaining({
    params: expect.objectContaining({ page: 0 }),
  }))
})

it('просит подтверждение смены роли и показывает обновлённую роль в таблице', async () => {
  const user = userEvent.setup()
  const administrator = { ...client, id: 2, role: 'ADMIN', fullName: 'Администратор', enabled: true }
  const target = { ...client, enabled: true }
  const rows = (row) => ({ content: [administrator, row], totalPages: 1, totalElements: 2 })
  request.mockResolvedValueOnce(administrator).mockResolvedValueOnce(rows(target)).mockResolvedValueOnce({})
    .mockResolvedValueOnce(rows({ ...target, role: 'EMPLOYEE' }))
  workspace('/users')
  expect(await screen.findByText('Ваш профиль')).toBeVisible()
  await user.click(screen.getByRole('button', { name: 'Изменить роль Анна Иванова' }))
  const dialog = within(screen.getByRole('dialog'))
  await user.selectOptions(dialog.getByLabelText('Новая роль'), 'EMPLOYEE')
  expect(request).toHaveBeenCalledTimes(2)
  await user.click(dialog.getByRole('button', { name: 'Подтвердить смену роли' }))
  expect(await screen.findByRole('cell', { name: 'Сотрудник' })).toBeVisible()
  expect(request).toHaveBeenCalledWith('/users/1/role', { method: 'PATCH', data: { role: 'EMPLOYEE' } })
})

it('оставляет введённые данные после ошибки смены пароля и очищает форму после успеха', async () => {
  const user = userEvent.setup()
  request.mockResolvedValueOnce(client).mockRejectedValueOnce(new Error('Текущий пароль неверен'))
    .mockResolvedValueOnce(undefined)
  app('/profile')
  const current = await screen.findByLabelText('Текущий пароль')
  const next = screen.getByLabelText('Новый пароль', { exact: true })
  const confirmation = screen.getByLabelText('Повторите новый пароль')
  const submit = screen.getByRole('button', { name: 'Изменить пароль' })
  await user.type(current, 'wrong123')
  await user.type(next, 'strong123')
  await user.type(confirmation, 'different123')
  await user.click(submit)
  expect(screen.getByText('Пароли должны совпадать')).toBeVisible()
  expect(request).toHaveBeenCalledTimes(1)
  await user.clear(confirmation)
  await user.type(confirmation, 'strong123')
  await user.click(submit)
  expect(await screen.findByRole('alert')).toHaveTextContent('Текущий пароль неверен')
  expect(next).toHaveValue('strong123')
  await user.clear(current)
  await user.type(current, 'correct123')
  await user.click(submit)
  expect(await screen.findByRole('status')).toHaveTextContent('Пароль изменён')
  expect(current).toHaveValue('')
  expect(confirmation).toHaveValue('')
  expect(request).toHaveBeenLastCalledWith('/profile/password', {
    method: 'PUT', data: { currentPassword: 'correct123', newPassword: 'strong123' },
  })
})

it('показывает страницу ошибки и ссылку на главную для вошедшего клиента', async () => {
  request.mockResolvedValueOnce(client)
  workspace('/address-not-found')
  expect(await screen.findByRole('heading', { name: /404/ })).toBeVisible()
  expect(screen.getByRole('link', { name: 'На главную' })).toHaveAttribute('href', '/dashboard')
})

it('повторяет проверку сессии после временного сбоя API', async () => {
  const user = userEvent.setup()
  request.mockRejectedValueOnce(new Error('Сервер недоступен')).mockResolvedValueOnce(client)
  app('/dashboard')
  expect(await screen.findByRole('alert')).toHaveTextContent('Сервер недоступен')
  await user.click(screen.getByRole('button', { name: 'Проверить подключение' }))
  expect(await screen.findByRole('heading', { name: 'Панель заказов' })).toBeVisible()
  expect(request.mock.calls).toEqual([['/auth/me'], ['/auth/me']])
})
