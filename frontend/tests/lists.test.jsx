import '@testing-library/jest-dom/vitest'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useList } from '../src/hooks/useData'
import { FilterPanel, ListTable, Select } from '../src/components/ui'
import { request } from '../src/api/client'

vi.mock('../src/api/client', () => ({
  request: vi.fn(),
  errorMessage: (error) => error.message,
}))

const allRows = [1, 2, 3].map((id) => ({ id, name: 'Запись ' + id }))
const singleSort = [{ value: 'name', label: 'По названию' }]

function Records() {
  const list = useList('/records', { sort: 'name' })
  return <>
    <FilterPanel list={list} placeholder="Найти" sorts={singleSort}>
      <Select label="Состояние" options={[{ value: 'active', label: 'Активные' }]} empty="Все"
        value={list.params.state ?? ''} onChange={(event) => list.change('state', event.target.value)} />
    </FilterPanel>
    <ListTable list={list} columns={[{ key: 'name', label: 'Название' }]} />
  </>
}

function page(content, number, totalPages = 3, totalElements = 3) {
  return { content, page: number, totalPages, totalElements }
}

describe('Списки и фильтры', () => {
  beforeEach(() => {
    request.mockReset()
    request.mockImplementation(async (_, { params }) => {
      if (params.q || params.state) return page([allRows[0]], 0, 1, 1)
      return page([allRows[params.page]], params.page)
    })
  })
  afterEach(cleanup)

  it('добавляет следующую страницу без дублей и продолжает обычную пагинацию', async () => {
    const user = userEvent.setup()
    request.mockResolvedValueOnce(page([allRows[0]], 0))
      .mockResolvedValueOnce(page([allRows[0], allRows[1]], 1))
    render(<Records />)
    await screen.findByText('Запись 1')
    await user.click(screen.getByRole('button', { name: 'Показать ещё' }))
    expect(await screen.findByText('Запись 2')).toBeVisible()
    expect(screen.getAllByText('Запись 1')).toHaveLength(1)
    expect(screen.getByText('1–2 / 3')).toBeVisible()
    await user.click(screen.getByRole('button', { name: 'Следующая страница' }))
    expect(await screen.findByText('Запись 3')).toBeVisible()
    expect(screen.queryByText('Запись 1')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Показать ещё' })).not.toBeInTheDocument()
  })

  it('сохраняет записи при неудачной догрузке и позволяет повторить', async () => {
    const user = userEvent.setup()
    request.mockResolvedValueOnce(page([allRows[0]], 0)).mockRejectedValueOnce(new Error('Нет связи'))
    render(<Records />)
    await screen.findByText('Запись 1')
    await user.click(screen.getByRole('button', { name: 'Показать ещё' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Нет связи')
    expect(screen.getByText('Запись 1')).toBeVisible()
    await user.click(screen.getByRole('button', { name: 'Показать ещё' }))
    expect(await screen.findByText('Запись 2')).toBeVisible()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('сворачивает фильтры, сбрасывает страницу при изменении и сохраняет выбранное условие', async () => {
    const user = userEvent.setup()
    render(<Records />)
    await screen.findByText('Запись 1')
    const toggle = screen.getByRole('button', { name: 'Фильтры' })
    const filter = screen.getByLabelText('Состояние')
    expect(filter).not.toBeVisible()
    await user.click(screen.getByRole('button', { name: 'Следующая страница' }))
    await screen.findByText('Запись 2')
    await user.click(toggle)
    await user.selectOptions(filter, 'active')
    await screen.findByText('Запись 1')
    expect(request).toHaveBeenLastCalledWith('/records', expect.objectContaining({
      params: expect.objectContaining({ state: 'active', page: 0 }),
    }))
    await user.click(toggle)
    expect(filter).not.toBeVisible()
    expect(within(toggle).getByText('1')).toBeVisible()
    await user.click(toggle)
    await user.click(screen.getByRole('button', { name: 'Сбросить' }))
    await waitFor(() => expect(request.mock.lastCall[1].params).not.toHaveProperty('state'))
    expect(filter).toHaveValue('')
  })

  it('отменяет догрузку при новом поиске и не примешивает старые записи', async () => {
    const user = userEvent.setup()
    let finish
    request.mockResolvedValueOnce(page([allRows[0]], 0))
      .mockImplementationOnce(() => new Promise((resolve) => { finish = resolve }))
    render(<Records />)
    await screen.findByText('Запись 1')
    await user.click(screen.getByRole('button', { name: 'Показать ещё' }))
    const { signal } = request.mock.lastCall[1]
    await user.type(screen.getByRole('searchbox'), '  новая заявка  ')
    await waitFor(() => expect(request.mock.lastCall[1].params.q).toBe('новая заявка'))
    expect(signal.aborted).toBe(true)
    await act(async () => finish(page([allRows[1]], 1)))
    expect(screen.queryByText('Запись 2')).not.toBeInTheDocument()
  })
})
