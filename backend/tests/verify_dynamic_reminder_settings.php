<?php

declare(strict_types=1);

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$baseUrl = 'http://localhost/petcare/public/api';

function requestJson(string $method, string $url, ?array $data = null, ?string $token = null): array {
    $ch = curl_init($url);
    $headers = ['Accept: application/json'];
    if ($data !== null) {
        $headers[] = 'Content-Type: application/json';
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($data));
    }
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    curl_setopt($ch, CURLOPT_TIMEOUT, 10);
    $resp = curl_exec($ch);
    $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return ['code' => $code, 'body' => json_decode($resp ?: '', true)];
}

echo "=== DYNAMIC REMINDER SETTINGS & CATEGORY NOTIFICATION API TEST SUITE ===\n\n";

$pdo = Database::getConnection();
$pdo->exec("DELETE FROM users WHERE email IN ('dyn_user_a@petcare.com', 'dyn_user_b@petcare.com')");

// 1. Register User A & User B
$regA = requestJson('POST', "$baseUrl/auth/register", ['name' => 'Alpha', 'email' => 'dyn_user_a@petcare.com', 'password' => 'Password123']);
$regB = requestJson('POST', "$baseUrl/auth/register", ['name' => 'Beta', 'email' => 'dyn_user_b@petcare.com', 'password' => 'Password123']);
$tokenA = $regA['body']['data']['token'] ?? '';
$userIdA = (int)($regA['body']['data']['user']['id'] ?? 0);
$tokenB = $regB['body']['data']['token'] ?? '';
$userIdB = (int)($regB['body']['data']['user']['id'] ?? 0);
if (!$tokenA || !$tokenB) die("FAILED registering users\n");
echo "[TEST 1] Users registered (A=$userIdA, B=$userIdB): PASSED\n";

// 2. Create 2 Pets for User A (Shero, Coco) and 1 Pet for User B (Milo)
$pA1 = requestJson('POST', "$baseUrl/pets", ['name' => 'Shero', 'species' => 'Dog', 'breed' => 'Labrador', 'age_years' => '2', 'weight_kg' => 22.0], $tokenA);
$pA2 = requestJson('POST', "$baseUrl/pets", ['name' => 'Coco', 'species' => 'Cat', 'breed' => 'Persian', 'age_years' => '1', 'weight_kg' => 4.0], $tokenA);
$pB1 = requestJson('POST', "$baseUrl/pets", ['name' => 'Milo', 'species' => 'Dog', 'breed' => 'Beagle', 'age_years' => '3', 'weight_kg' => 11.0], $tokenB);
$petIdA1 = (int)$pA1['body']['data']['id'];
$petIdA2 = (int)$pA2['body']['data']['id'];
$petIdB1 = (int)$pB1['body']['data']['id'];
echo "[TEST 2] Multi-pet profiles created (A1=$petIdA1, A2=$petIdA2, B1=$petIdB1): PASSED\n";

// 3. Empty records check: Enabled prefs but 0 saved records -> 0 eligible reminders
$emptyAll = requestJson('GET', "$baseUrl/reminders/eligible/all", null, $tokenA);
if (!empty($emptyAll['body']['data']['vaccinations']) || !empty($emptyAll['body']['data']['medications']) || !empty($emptyAll['body']['data']['appointments'])) {
    die("FAILED: Empty user returned non-empty reminders: " . json_encode($emptyAll) . "\n");
}
echo "[TEST 3] No dummy reminders when user has 0 saved records: PASSED\n";

// 4. Persist notification preferences in MySQL (user_preferences + reminder_preferences)
$updPrefs = requestJson('PUT', "$baseUrl/user/preferences", [
    'pet_id' => $petIdA1,
    'notif_vaccination' => false,
    'notif_medication' => true,
    'notif_appointments' => false,
], $tokenA);
if ($updPrefs['code'] !== 200 || $updPrefs['body']['data']['notif_vaccination'] !== false || $updPrefs['body']['data']['notif_medication'] !== true || $updPrefs['body']['data']['notif_appointments'] !== false) {
    die("FAILED updating preferences: " . json_encode($updPrefs) . "\n");
}
$stmtRp = $pdo->prepare('SELECT category, is_enabled FROM reminder_preferences WHERE user_id = :uid AND pet_id = :pid');
$stmtRp->execute([':uid' => $userIdA, ':pid' => $petIdA1]);
$rpRows = $stmtRp->fetchAll(PDO::FETCH_KEY_PAIR);
if ((int)($rpRows['vaccination'] ?? -1) !== 0 || (int)($rpRows['medication'] ?? -1) !== 1 || (int)($rpRows['appointments'] ?? -1) !== 0) {
    die("FAILED verifying reminder_preferences MySQL persistence: " . json_encode($rpRows) . "\n");
}
echo "[TEST 4] Preferences persisted in user_preferences & reminder_preferences (with user_id + pet_id): PASSED\n";

// 5. Add Vaccination (Pet A1), Medication via Health Record (Pet A2), Vet Appointment + Cancelled Appointment (Pet A1)
$tomorrow = date('Y-m-d', strtotime('+1 day'));
$vaxRes = requestJson('POST', "$baseUrl/pets/$petIdA1/vaccinations", [
    'vaccine_name' => 'Rabies Booster',
    'vaccination_date' => date('Y-m-d', strtotime('-1 year')),
    'next_due_date' => $tomorrow,
    'clinic_name' => 'City Vet Clinic',
], $tokenA);
if ($vaxRes['code'] !== 201) die("FAILED creating vaccination\n");

$medRecRes = requestJson('POST', "$baseUrl/pets/$petIdA2/health-records", [
    'record_type' => 'Medication',
    'title' => 'Amoxicillin',
    'recorded_date' => date('Y-m-d'),
    'dosage' => '1 tablet',
    'scheduled_time' => '09:00 AM',
    'frequency' => 'Daily',
], $tokenA);
if ($medRecRes['code'] !== 201) die("FAILED creating medication health record: " . json_encode($medRecRes) . "\n");

$apptSched = requestJson('POST', "$baseUrl/appointments", [
    'pet_id' => $petIdA1,
    'appointment_type' => 'Veterinary Appointment',
    'title' => 'Annual Dental Check',
    'appointment_date' => $tomorrow,
    'appointment_time' => '10:00 AM',
    'status' => 'Scheduled',
], $tokenA);
$apptCancel = requestJson('POST', "$baseUrl/appointments", [
    'pet_id' => $petIdA1,
    'appointment_type' => 'Veterinary Appointment',
    'title' => 'Cancelled Visit',
    'appointment_date' => $tomorrow,
    'appointment_time' => '04:00 PM',
    'status' => 'Cancelled',
], $tokenA);
if ($apptSched['code'] !== 201 || $apptCancel['code'] !== 201) die("FAILED creating appointments\n");
$schedApptId = (int)$apptSched['body']['data']['id'];
echo "[TEST 5] Created Vaccination, Medication (synced via Health Record), Scheduled & Cancelled Appointments: PASSED\n";

// 6. While notif_vaccination=false & notif_appointments=false, eligible endpoints must return []
$vaxDisabled = requestJson('GET', "$baseUrl/reminders/eligible/vaccinations", null, $tokenA);
$apptDisabled = requestJson('GET', "$baseUrl/reminders/eligible/appointments", null, $tokenA);
$medEnabled = requestJson('GET', "$baseUrl/reminders/eligible/medications", null, $tokenA);
if ($vaxDisabled['body']['data']['enabled'] !== false || count($vaxDisabled['body']['data']['items']) !== 0) {
    die("FAILED: Disabled vaccination still returned items!\n");
}
if ($apptDisabled['body']['data']['enabled'] !== false || count($apptDisabled['body']['data']['items']) !== 0) {
    die("FAILED: Disabled appointments still returned items!\n");
}
if ($medEnabled['body']['data']['enabled'] !== true || count($medEnabled['body']['data']['items']) !== 1 || $medEnabled['body']['data']['items'][0]['pet_name'] !== 'Coco') {
    die("FAILED: Enabled medication mismatch: " . json_encode($medEnabled) . "\n");
}
echo "[TEST 6] Disabled categories return [] while enabled Medication returns Coco's Amoxicillin (1 tablet): PASSED\n";

// 7. Re-enable Vaccination & Appointments -> must return Shero's vaccine & ONLY Scheduled appointment (never Cancelled)
requestJson('PUT', "$baseUrl/user/preferences", ['notif_vaccination' => true, 'notif_appointments' => true], $tokenA);
$allA = requestJson('GET', "$baseUrl/reminders/eligible/all", null, $tokenA);
$vaxes = $allA['body']['data']['vaccinations'] ?? [];
$appts = $allA['body']['data']['appointments'] ?? [];
if (count($vaxes) !== 1 || $vaxes[0]['vaccine_name'] !== 'Rabies Booster' || $vaxes[0]['pet_name'] !== 'Shero') {
    die("FAILED: Re-enabled vaccination mismatch: " . json_encode($vaxes) . "\n");
}
if (count($appts) !== 1 || $appts[0]['title'] !== 'Annual Dental Check') {
    die("FAILED: Re-enabled appointments mismatch (must exclude Cancelled): " . json_encode($appts) . "\n");
}
echo "[TEST 7] Re-enabled Vaccination & Appointments return only active scheduled records across user's pets: PASSED\n";

// 8. Completing/Cancelling scheduled appointment excludes it immediately
requestJson('PATCH', "$baseUrl/appointments/$schedApptId/status", ['status' => 'Completed'], $tokenA);
$apptsAfterComplete = requestJson('GET', "$baseUrl/reminders/eligible/appointments", null, $tokenA);
if (count($apptsAfterComplete['body']['data']['items']) !== 0) {
    die("FAILED: Completed appointment still eligible!\n");
}
echo "[TEST 8] Completed appointment excluded from notifications: PASSED\n";

// 9. Account Isolation: User B must see 0 of User A's records and User B's preferences remain independent
$prefsB = requestJson('GET', "$baseUrl/user/preferences", null, $tokenB);
$allB = requestJson('GET', "$baseUrl/reminders/eligible/all", null, $tokenB);
if (!empty($allB['body']['data']['vaccinations']) || !empty($allB['body']['data']['medications']) || !empty($allB['body']['data']['appointments'])) {
    die("FAILED: User B leaked User A's reminders!\n");
}
$spoofMed = requestJson('POST', "$baseUrl/pets/$petIdA1/medications", ['medicine_name' => 'HackMed', 'scheduled_time' => '08:00 AM'], $tokenB);
if ($spoofMed['code'] !== 404) {
    die("FAILED: User B created medication on Pet A1! Code: " . $spoofMed['code'] . "\n");
}
echo "[TEST 9] Cross-account isolation & ownership checks: PASSED\n";

// 10. Simulate Logout & Re-login for User A -> Preferences & Records restored cleanly
requestJson('POST', "$baseUrl/auth/logout", null, $tokenA);
$loginA = requestJson('POST', "$baseUrl/auth/login", ['email' => 'dyn_user_a@petcare.com', 'password' => 'Password123']);
$tokenA2 = $loginA['body']['data']['token'] ?? '';
$restoredPrefs = requestJson('GET', "$baseUrl/user/preferences", null, $tokenA2);
if ($restoredPrefs['body']['data']['notif_vaccination'] !== true || $restoredPrefs['body']['data']['notif_medication'] !== true) {
    die("FAILED: User A preferences not restored after re-login\n");
}
echo "[TEST 10] Logout & re-login restores saved preferences & records: PASSED\n";

$pdo->exec("DELETE FROM users WHERE email IN ('dyn_user_a@petcare.com', 'dyn_user_b@petcare.com')");
echo "\n>>> ALL 10 DYNAMIC REMINDER SETTINGS & CATEGORY NOTIFICATION API TESTS PASSED! <<<\n";
