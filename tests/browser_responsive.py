"""Проверяет адаптивную вёрстку CleanFlow на демонстрационных данных."""
import os
from pathlib import Path

from playwright.sync_api import expect, sync_playwright

from browser_smoke import BASE, login


VIEWPORTS = [(320, 568), (375, 667), (390, 844), (430, 932), (768, 1024),
             (820, 1180), (1024, 768), (1280, 720), (1920, 1080), (667, 375), (1180, 820)]
ACCOUNTS = {"client": "Client123!", "employee": "Employee123!", "admin": "Admin123!"}
COMMON = ["dashboard", "orders", "services", "orders/new", "profile", "about"]
SCREENSHOTS = Path(os.getenv("CLEANFLOW_SCREENSHOTS", "test-results/responsive"))


def no_overflow(page, label):
    width, content = page.evaluate("[document.documentElement.clientWidth, document.documentElement.scrollWidth]")
    assert content <= width + 1, f"{label}: содержимое {content}px при доступных {width}px"


def screenshot(page, name, full_page=False):
    page.screenshot(path=SCREENSHOTS / f"{name}.png", animations="disabled", full_page=full_page)


def device_page(browser, width, height):
    return browser.new_page(viewport={"width": width, "height": height},
                            is_mobile=width < 768, has_touch=width < 1024 or (width, height) == (1180, 820))


def visit(page, path):
    page.goto(f"{BASE}/{path}")
    expect(page.get_by_role("heading", level=1)).to_be_visible()
    expect(page.get_by_role("status").filter(has_text="Загрузка")).to_have_count(0)
    assert page.url == f"{BASE}/{path}", page.url


def check_navigation(page, width, name):
    toggle = page.get_by_role("button", name="Открыть меню")
    if width >= 1024:
        expect(toggle).to_be_hidden()
        expect(page.get_by_role("navigation", name="Основное меню")).to_be_visible()
        return
    drawer = page.get_by_role("dialog", name="Меню CleanFlow")
    toggle.tap()
    expect(drawer).to_be_visible()
    expect(toggle).to_have_attribute("aria-expanded", "true")
    if width in (390, 768):
        screenshot(page, name + "-menu")
    page.keyboard.press("Escape")
    expect(drawer).to_be_hidden()
    expect(toggle).to_be_focused()
    toggle.click()
    page.mouse.click(width - 2, 10)
    expect(drawer).to_be_hidden()
    toggle.click()
    drawer.get_by_role("link", name="Каталог услуг").click()
    expect(drawer).to_be_hidden()
    expect(page).to_have_url(f"{BASE}/services")


def check_role(browser, role, password):
    errors = []
    details = []
    pages = COMMON + ([] if role == "client" else ["clients", "statistics"])
    if role == "admin":
        pages += ["categories", "users"]

    for width, height in VIEWPORTS:
        name = f"{role}-{width}x{height}"
        page = device_page(browser, width, height)
        page.on("pageerror", lambda error: errors.append(str(error)))
        login(page, f"{role}@cleanflow.test", password)
        check_navigation(page, width, name)

        if not details:
            visit(page, "orders")
            table = page.get_by_role("table")
            details.append(table.locator('a.record-link').first.get_attribute("href").lstrip("/"))
            if role != "client":
                page.get_by_role("button", name="Фильтры").click()
                page.get_by_label("Статус", exact=True).select_option("NEW")
                edit = table.locator('a[href$="/edit"]').first
                details.append(edit.get_attribute("href").lstrip("/"))
                visit(page, "clients")
                details.append(page.get_by_role("table").locator('a.record-link').first.get_attribute("href").lstrip("/"))

        for path in pages + details:
            visit(page, path)
            if path == "statistics":
                page.get_by_label("Период отчёта").select_option("ALL")
                expect(page.get_by_role("button", name="Обновить")).to_be_enabled()
                expect(page.locator(".recharts-surface")).to_have_count(3)
                assert page.locator(".chart-panel").evaluate_all(
                    "(panels) => panels.every(panel => panel.scrollWidth <= panel.clientWidth + 1)")
                if width == 390:
                    chart = page.locator(".chart-panel").first
                    frame = chart.locator(".recharts-wrapper")
                    frame.scroll_into_view_if_needed()
                    bounds = frame.bounding_box()
                    page.touchscreen.tap(bounds["x"] + bounds["width"] * .64, bounds["y"] + 60)
                    expect(chart.locator(".recharts-default-tooltip")).to_be_visible()
                    chart.screenshot(path=SCREENSHOTS / f"{name}-chart-touch.png")
                    page.touchscreen.tap(8, 8)
                    page.evaluate("window.scrollTo(0, 0)")
            if path == "orders":
                expect(page.get_by_role("table")).to_be_visible()
                assert page.locator("tbody tr").first.evaluate("row => getComputedStyle(row).display") == (
                    "grid" if width < 768 else "table-row")
                page.get_by_role("button", name="Фильтры").click()
                expect(page.get_by_label("Сортировка")).to_be_visible()
                expect(page.get_by_label("На странице")).to_be_visible()
                expect(page.get_by_role("button", name="Следующая страница")).to_be_visible()
                no_overflow(page, name + "/order-filters")
                if width == 390:
                    screenshot(page, name + "-order-filters")
                page.get_by_role("button", name="Фильтры").click()
            if path == "profile":
                page.get_by_role("button", name="Меню профиля").click()
                expect(page.get_by_role("link", name="Мой профиль")).to_be_visible()
                no_overflow(page, name + "/profile-menu")
                page.keyboard.press("Escape")
                expect(page.get_by_role("link", name="Мой профиль")).to_be_hidden()
            no_overflow(page, f"{name}/{path}")
            if width in (390, 768, 1920) or path in ("orders", "statistics"):
                screenshot(page, f"{name}-{path.replace('/', '-')}", full_page=path == "statistics")

        if role == "admin" and width < 1024:
            visit(page, "services")
            page.get_by_role("button", name="Добавить услугу").click()
            dialog = page.get_by_role("dialog")
            expect(dialog.get_by_label("Название")).to_be_visible()
            expect(dialog.get_by_role("button", name="Сохранить")).to_be_enabled()
            no_overflow(page, name + "/service-dialog")
            if width in (320, 390, 667):
                screenshot(page, name + "-service-dialog")
            if width == 390:
                page.set_viewport_size({"width": width, "height": 360})
                save = dialog.get_by_role("button", name="Сохранить")
                save.scroll_into_view_if_needed()
                bounds = save.bounding_box()
                assert bounds["y"] >= 0 and bounds["y"] + bounds["height"] <= 361
            page.keyboard.press("Escape")
            expect(dialog).to_be_hidden()
        assert not errors, errors
        page.close()
        print(name, "— проверено страниц:", len(pages + details), flush=True)


def main():
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        for width, height in VIEWPORTS:
            page = device_page(browser, width, height)
            for path in ("login", "register", "403", "404"):
                visit(page, path)
                no_overflow(page, f"{width}x{height}/{path}")
                if path in ("login", "register") and width in (320, 390, 667, 768, 1920):
                    screenshot(page, f"{width}x{height}-{path}", full_page=True)
            page.close()
        for role, password in ACCOUNTS.items():
            check_role(browser, role, password)
        browser.close()


if __name__ == "__main__":
    main()
