"""Сквозная проверка CleanFlow в браузере на отдельной демонстрационной БД."""
import os
import uuid

from playwright.sync_api import expect, sync_playwright


BASE = os.getenv("CLEANFLOW_WEB_URL", "http://127.0.0.1:5173").rstrip("/")
PASSWORD = "Browser123!"


def login(page, email, password):
    page.goto(BASE + "/login")
    page.get_by_label("Электронная почта").fill(email)
    page.get_by_label("Пароль", exact=True).fill(password)
    page.get_by_role("button", name="Войти", exact=True).click()
    expect(page).to_have_url(BASE + "/dashboard")


def advance(page, action):
    page.get_by_role("button", name=action, exact=True).click()
    dialog = page.get_by_role("dialog")
    dialog.get_by_role("button", name=action, exact=True).click()
    expect(dialog).not_to_be_visible()


def smoke(browser):
    tag = uuid.uuid4().hex[:8]
    email = f"browser-{tag}@cleanflow.test"
    service_name = f"Проверка каталога {tag}"
    client = browser.new_page(viewport={"width": 1280, "height": 720})
    errors = []
    client.on("pageerror", lambda error: errors.append(str(error)))
    client.goto(BASE + "/orders")
    expect(client).to_have_url(BASE + "/login")
    client.get_by_role("link", name="Зарегистрироваться").click()
    full_name = f"Проверка Браузера {tag}"
    client.get_by_label("ФИО").fill(full_name)
    client.get_by_label("Электронная почта").fill(email)
    client.get_by_label("Телефон").fill("+7 (900) 123-45-67")
    client.get_by_label("Пароль", exact=True).fill(PASSWORD)
    client.get_by_label("Повторите пароль").fill(PASSWORD)
    client.get_by_role("button", name="Зарегистрироваться").click()
    expect(client).to_have_url(BASE + "/login")
    login(client, email, PASSWORD)
    client.get_by_role("link", name="Каталог услуг").first.click()
    expect(client.get_by_role("table")).to_be_visible()
    first_service = client.locator("tbody").get_by_role("button", name="Химчистка пальто", exact=True)
    client.get_by_role("searchbox").fill("Химчистка пальто")
    first_service.click()
    client.get_by_role("dialog").get_by_role("link", name="Оформить заявку").click()
    first = client.get_by_label("Услуга", exact=True).first
    expect(first).not_to_have_value("")
    client.get_by_role("button", name="Добавить позицию").click()
    second = client.get_by_label("Услуга", exact=True).nth(1)
    choices = second.locator("option").evaluate_all("(options) => options.map((option) => option.value)")
    second.select_option(next(value for value in choices if value and value != first.input_value()))
    client.get_by_label("Количество").first.fill("2")
    client.get_by_label("Комментарий к заказу").fill("Браузерная проверка " + tag)
    client.get_by_role("button", name="Оформить заявку").click()
    expect(client.get_by_role("heading", name="История статусов")).to_be_visible()
    expect(client.locator(".timeline li")).to_have_count(1)
    order_url = client.url
    order_number = client.get_by_role("heading", level=1).inner_text().split()[-1]

    employee = browser.new_page(viewport={"width": 1280, "height": 720})
    employee.on("pageerror", lambda error: errors.append(str(error)))
    login(employee, "employee@cleanflow.test", "Employee123!")
    employee.get_by_role("link", name="Все заказы", exact=True).click()
    employee.get_by_role("searchbox").fill(order_number)
    employee.get_by_role("link", name=order_number, exact=True).click()
    employee.get_by_role("button", name="Принять заявку", exact=True).click()
    dialog = employee.get_by_role("dialog")
    expect(dialog.get_by_label("Плановая дата готовности")).not_to_have_value("")
    dialog.get_by_role("button", name="Принять заявку", exact=True).click()
    expect(dialog).not_to_be_visible()
    advance(employee, "Начать обработку")
    advance(employee, "Отметить готовым")
    client.reload()
    expect(client.locator(".timeline li")).to_have_count(4)
    expect(client.locator(".timeline li").last.get_by_text("Готов к выдаче")).to_be_visible()
    advance(employee, "Выдать заказ")
    expect(employee.locator(".timeline li")).to_have_count(5)

    admin = browser.new_page(viewport={"width": 1280, "height": 720})
    admin.on("pageerror", lambda error: errors.append(str(error)))
    login(admin, "admin@cleanflow.test", "Admin123!")
    admin.get_by_role("link", name="Статистика").click()
    expect(admin.get_by_role("heading", name="Динамика заказов")).to_be_visible()
    expect(admin.get_by_role("heading", name="Популярные услуги")).to_be_visible()
    if os.getenv("CLEANFLOW_SCREENSHOT"):
        admin.screenshot(path=os.environ["CLEANFLOW_SCREENSHOT"], full_page=True)
    admin.get_by_role("link", name="Каталог услуг").click()
    admin.get_by_role("button", name="Добавить услугу").click()
    dialog = admin.get_by_role("dialog")
    dialog.get_by_label("Название").fill(service_name)
    dialog.get_by_label("Категория").select_option(index=1)
    dialog.get_by_label("Стоимость, ₽").fill("123.45")
    dialog.get_by_label("Срок, дней").fill("3")
    dialog.get_by_role("button", name="Сохранить").click()
    expect(dialog).not_to_be_visible()
    admin.get_by_role("searchbox").fill(service_name)
    admin.get_by_role("button", name="Редактировать " + service_name).click()
    dialog.get_by_label("Стоимость, ₽").fill("750")
    dialog.get_by_role("button", name="Сохранить").click()
    expect(dialog).not_to_be_visible()
    expect(admin.get_by_role("cell", name="750 ₽")).to_be_visible()
    admin.get_by_role("button", name="Удалить " + service_name).click()
    dialog.get_by_role("button", name="Удалить", exact=True).click()
    expect(dialog).not_to_be_visible()
    expect(admin.get_by_text("Услуги не найдены")).to_be_visible()

    admin.get_by_role("link", name="Пользователи", exact=True).click()
    expect(admin.get_by_role("heading", name="Пользователи")).to_be_visible()
    admin.get_by_role("searchbox").fill(email)
    account = admin.get_by_role("row").filter(has_text=email)
    account.get_by_role("button", name="Изменить роль " + full_name).click()
    dialog.get_by_label("Новая роль").select_option("EMPLOYEE")
    dialog.get_by_role("button", name="Подтвердить смену роли").click()
    expect(dialog).not_to_be_visible()
    expect(account.get_by_role("cell", name="Сотрудник")).to_be_visible()
    client.goto(order_url)
    expect(client).to_have_url(BASE + "/login")

    admin.set_viewport_size({"width": 390, "height": 844})
    admin.get_by_role("button", name="Открыть меню").click()
    admin.get_by_role("link", name="Об авторе").click()
    expect(admin.get_by_role("heading", name="Об авторе")).to_be_visible()
    assert admin.locator("body").evaluate("(element) => element.scrollWidth <= window.innerWidth")
    assert not errors, errors
    print(f"Сквозной сценарий пройден. Заказ {order_number}. URL: {order_url}")


if __name__ == "__main__":
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        try:
            smoke(browser)
        finally:
            browser.close()
