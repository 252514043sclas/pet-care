import os
import time
import random
import pytest
import requests
from selenium import webdriver
from selenium.webdriver.chrome.options import Options
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC


WEB_URL = os.environ.get("PETCARE_WEB_URL", "http://localhost:5173").rstrip("/")
API_URL = os.environ.get("PETCARE_API_URL", "http://127.0.0.1:8000/api").rstrip("/")


@pytest.fixture
def driver():
    opts = Options()
    opts.add_argument("--headless=new")
    opts.add_argument("--no-sandbox")
    opts.add_argument("--disable-dev-shm-usage")
    opts.add_argument("--window-size=1440,900")
    opts.set_capability("goog:loggingPrefs", {"browser": "SEVERE"})
    drv = webdriver.Chrome(options=opts)
    drv.implicitly_wait(5)
    yield drv
    drv.quit()


def assert_no_severe_console_errors(drv):
    logs = drv.get_log("browser")
    severe = [l["message"] for l in logs if l.get("level") == "SEVERE" and "favicon" not in l.get("message", "") and "401" not in l.get("message", "")]
    assert not severe, f"Browser SEVERE console errors: {severe}"


def test_selenium_welcome_and_responsive_viewports(driver):
    for w, h in [(1440, 900), (390, 844)]:
        driver.set_window_size(w, h)
        driver.get(f"{WEB_URL}/welcome")
        WebDriverWait(driver, 10).until(EC.presence_of_element_located((By.TAG_NAME, "body")))
        overflow = driver.execute_script("return document.documentElement.scrollWidth > window.innerWidth + 4;")
        assert overflow is False, f"Horizontal overflow at {w}x{h}"
    assert_no_severe_console_errors(driver)


def test_selenium_protected_route_redirect_and_auth_flow(driver):
    driver.get(f"{WEB_URL}/reminders/vaccinations")
    WebDriverWait(driver, 10).until(EC.url_contains("/login"))
    email_input = WebDriverWait(driver, 10).until(EC.visibility_of_element_located((By.NAME, "email")))
    assert email_input.is_displayed()

    # Register via SignUp UI
    rand = f"{int(time.time())}_{random.randint(1000, 9999)}"
    email = f"qa_sel_{rand}@petcare.test.local"
    pwd = f"SelPass!{rand[-6:]}"

    driver.get(f"{WEB_URL}/signup")
    driver.find_element(By.NAME, "name").send_keys("Selenium QA")
    driver.find_element(By.NAME, "email").send_keys(email)
    driver.find_element(By.NAME, "password").send_keys(pwd)
    driver.find_element(By.NAME, "confirmPassword").send_keys(pwd)
    driver.find_element(By.CSS_SELECTOR, "button[type='submit']").click()

    WebDriverWait(driver, 12).until(lambda d: "/signup" not in d.current_url)
    token = driver.execute_script("return localStorage.getItem('petcare_auth_token');")
    assert token, "Expected petcare_auth_token in localStorage after signup"

    # Cleanup ephemeral user
    try:
        requests.post(f"{API_URL}/auth/logout", headers={"Authorization": f"Bearer {token}"}, timeout=10)
    except Exception:
        pass
    assert_no_severe_console_errors(driver)
