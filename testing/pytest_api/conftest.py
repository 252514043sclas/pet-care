import os
import time
import random
import pytest
import requests


def get_api_base() -> str:
    return os.environ.get("PETCARE_API_URL", "http://127.0.0.1/petcare/public/api").rstrip("/")


def register_ephemeral_user(api_base: str, tag: str = "pytest") -> dict:
    rand = f"{int(time.time())}_{random.randint(1000, 9999)}"
    email = f"qa_{tag}_{rand}@petcare.test.local"
    password = f"QaPass!{rand[-6:]}"
    resp = requests.post(
        f"{api_base}/auth/register",
        json={
            "name": f"QA {tag.upper()}",
            "email": email,
            "password": password,
            "password_confirmation": password,
        },
        timeout=15,
    )
    assert resp.status_code in (200, 201), f"Register failed: {resp.status_code} {resp.text}"
    data = resp.json().get("data", {})
    return {
        "email": email,
        "password": password,
        "token": data["token"],
        "user": data.get("user", {}),
    }


def cleanup_user(api_base: str, token: str) -> None:
    if not token:
        return
    headers = {"Authorization": f"Bearer {token}"}
    try:
        pets_resp = requests.get(f"{api_base}/pets", headers=headers, timeout=10)
        if pets_resp.status_code == 200:
            pets = pets_resp.json().get("data", [])
            if isinstance(pets, dict):
                pets = pets.get("pets", [])
            for pet in pets:
                if isinstance(pet, dict) and pet.get("id"):
                    requests.delete(f"{api_base}/pets/{pet['id']}", headers=headers, timeout=10)
        requests.post(f"{api_base}/auth/logout", headers=headers, timeout=10)
    except Exception:
        pass


@pytest.fixture(scope="session")
def api_base() -> str:
    return get_api_base()


@pytest.fixture
def user_a(api_base: str):
    u = register_ephemeral_user(api_base, "a")
    yield u
    cleanup_user(api_base, u["token"])


@pytest.fixture
def user_b(api_base: str):
    u = register_ephemeral_user(api_base, "b")
    yield u
    cleanup_user(api_base, u["token"])
