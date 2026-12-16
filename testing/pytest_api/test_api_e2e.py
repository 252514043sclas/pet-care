from datetime import datetime, timedelta, timezone
import requests


IST = timezone(timedelta(hours=5, minutes=30))


def kolkata_dates():
    now = datetime.now(IST)
    return {
        "today": now.strftime("%Y-%m-%d"),
        "tomorrow": (now + timedelta(days=1)).strftime("%Y-%m-%d"),
        "yesterday": (now - timedelta(days=1)).strftime("%Y-%m-%d"),
    }


def test_health_check_and_ai_fallback(api_base):
    r = requests.get(f"{api_base}/health-check", timeout=15)
    assert r.status_code == 200
    body = r.json()
    assert body["success"] is True
    assert body["data"]["database"] == "connected"
    assert "ai_service" in body["data"]


def test_auth_lifecycle_and_negative_cases(api_base, user_a):
    # Duplicate registration rejected
    dup = requests.post(
        f"{api_base}/auth/register",
        json={
            "name": "Dup",
            "email": user_a["email"],
            "password": user_a["password"],
            "password_confirmation": user_a["password"],
        },
        timeout=10,
    )
    assert dup.status_code in (400, 409, 422)

    # Invalid password rejected
    bad_login = requests.post(
        f"{api_base}/auth/login",
        json={"email": user_a["email"], "password": "WrongPassword!999"},
        timeout=10,
    )
    assert bad_login.status_code == 401

    # Authenticated /auth/me
    headers = {"Authorization": f"Bearer {user_a['token']}"}
    me = requests.get(f"{api_base}/auth/me", headers=headers, timeout=10)
    assert me.status_code == 200
    assert me.json()["data"]["user"]["email"] == user_a["email"]

    # Logout revokes token
    out = requests.post(f"{api_base}/auth/logout", headers=headers, timeout=10)
    assert out.status_code == 200
    after = requests.get(f"{api_base}/auth/me", headers=headers, timeout=10)
    assert after.status_code == 401


def test_pet_crud_and_idor_isolation(api_base, user_a, user_b):
    h_a = {"Authorization": f"Bearer {user_a['token']}"}
    h_b = {"Authorization": f"Bearer {user_b['token']}"}

    # Create pet
    create_r = requests.post(
        f"{api_base}/pets",
        headers=h_a,
        json={
            "name": "PyPetA",
            "species": "Dog",
            "breed": "Beagle",
            "age_years": 2,
            "weight_kg": 11.5,
            "health_score": 95,
        },
        timeout=10,
    )
    assert create_r.status_code in (200, 201)
    pet_id = create_r.json()["data"]["id"]

    # User B cannot read/update/delete User A's pet
    assert requests.get(f"{api_base}/pets/{pet_id}", headers=h_b, timeout=10).status_code in (403, 404)
    assert requests.put(f"{api_base}/pets/{pet_id}", headers=h_b, json={"name": "Hack"}, timeout=10).status_code in (403, 404)
    assert requests.delete(f"{api_base}/pets/{pet_id}", headers=h_b, timeout=10).status_code in (403, 404)

    # User A can update and delete
    upd = requests.put(f"{api_base}/pets/{pet_id}", headers=h_a, json={"name": "PyPetA_Upd"}, timeout=10)
    assert upd.status_code == 200
    assert requests.delete(f"{api_base}/pets/{pet_id}", headers=h_a, timeout=10).status_code == 200


def test_weight_tracker_ordering_and_validation(api_base, user_a):
    h_a = {"Authorization": f"Bearer {user_a['token']}"}
    dates = kolkata_dates()
    pet = requests.post(
        f"{api_base}/pets",
        headers=h_a,
        json={"name": "WeightDog", "species": "Dog", "breed": "Pug", "age_years": 3, "weight_kg": 8.0, "health_score": 95},
        timeout=10,
    ).json()["data"]
    pet_id = pet["id"]

    # Future date rejected
    fut = requests.post(
        f"{api_base}/pets/{pet_id}/weights",
        headers=h_a,
        json={"weight_kg": 8.5, "recorded_date": dates["tomorrow"], "notes": "Future"},
        timeout=10,
    )
    assert fut.status_code == 422

    # Today & yesterday entries ordered DESC
    assert requests.post(f"{api_base}/pets/{pet_id}/weights", headers=h_a, json={"weight_kg": 8.4, "recorded_date": dates["today"]}, timeout=10).status_code in (200, 201)
    assert requests.post(f"{api_base}/pets/{pet_id}/weights", headers=h_a, json={"weight_kg": 8.1, "recorded_date": dates["yesterday"]}, timeout=10).status_code in (200, 201)

    hist = requests.get(f"{api_base}/pets/{pet_id}/weights", headers=h_a, timeout=10).json()["data"]
    entries = hist.get("weights") or hist.get("entries") or hist.get("history") or []
    assert len(entries) >= 2
    assert entries[0]["recorded_date"] >= entries[1]["recorded_date"]


def test_diet_meals_and_grooming_validation(api_base, user_a):
    h_a = {"Authorization": f"Bearer {user_a['token']}"}
    dates = kolkata_dates()
    pet_id = requests.post(
        f"{api_base}/pets",
        headers=h_a,
        json={"name": "DietDog", "species": "Dog", "breed": "Lab", "age_years": 2, "weight_kg": 14.0, "health_score": 95},
        timeout=10,
    ).json()["data"]["id"]

    # Log toxic meal
    meal = requests.post(
        f"{api_base}/diet/meals",
        headers=h_a,
        json={
            "pet_id": pet_id,
            "food_item": "Chocolate",
            "portion_quantity": 50,
            "portion_unit": "g",
            "meal_date": dates["today"],
            "meal_time": "10:00 AM",
        },
        timeout=10,
    )
    assert meal.status_code in (200, 201)

    # Past grooming date rejected
    bad_groom = requests.post(
        f"{api_base}/grooming/reminders",
        headers=h_a,
        json={"pet_id": pet_id, "activity": "Bathing", "reminder_date": dates["yesterday"], "reminder_time": "09:00 AM"},
        timeout=10,
    )
    assert bad_groom.status_code == 422

    # Future grooming date accepted
    good_groom = requests.post(
        f"{api_base}/grooming/reminders",
        headers=h_a,
        json={"pet_id": pet_id, "activity": "Bathing", "reminder_date": dates["tomorrow"], "reminder_time": "09:00 AM"},
        timeout=10,
    )
    assert good_groom.status_code in (200, 201)
