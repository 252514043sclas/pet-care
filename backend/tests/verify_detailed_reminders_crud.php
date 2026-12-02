<?php

declare(strict_types=1);

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$baseUrl = 'http://localhost/petcare/public/api';

function callApi(string $method, string $url, ?array $data = null, ?string $token = null): array {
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

echo "=== DETAILED REMINDERS (VACCINATION, MEDICATION, APPOINTMENT) CRUD & SECURITY SUITE ===\n\n";

$pdo = Database::getConnection();
$pdo->exec("DELETE FROM users WHERE email IN ('rem_u1@petcare.com', 'rem_u2@petcare.com')");

// Register User 1 & User 2
$u1 = callApi('POST', "$baseUrl/auth/register", ['name' => 'Owner One', 'email' => 'rem_u1@petcare.com', 'password' => 'Password123']);
$u2 = callApi('POST', "$baseUrl/auth/register", ['name' => 'Owner Two', 'email' => 'rem_u2@petcare.com', 'password' => 'Password123']);
$t1 = $u1['body']['data']['token'] ?? '';
$t2 = $u2['body']['data']['token'] ?? '';
if (!$t1 || !$t2) die("FAILED registering test users\n");

$p1 = callApi('POST', "$baseUrl/pets", ['name' => 'Buddy', 'species' => 'Dog', 'breed' => 'Beagle', 'age_years' => '3', 'weight_kg' => 12.5], $t1);
$p2 = callApi('POST', "$baseUrl/pets", ['name' => 'Luna', 'species' => 'Cat', 'breed' => 'Siamese', 'age_years' => '2', 'weight_kg' => 4.2], $t2);
$petId1 = (int)$p1['body']['data']['id'];
$petId2 = (int)$p2['body']['data']['id'];
echo "[PASS 1] Registered User 1 (Pet Buddy #$petId1) & User 2 (Pet Luna #$petId2)\n";

// 2. Vaccination Reminder Full CRUD + Disabled exclusion
$nextDue = date('Y-m-d', strtotime('+10 days'));
$remDate = date('Y-m-d', strtotime('+5 days'));
$vaxCreate = callApi('POST', "$baseUrl/vaccinations", [
    'pet_id' => $petId1,
    'vaccine_name' => 'Rabies Booster',
    'vaccination_date' => date('Y-m-d'),
    'next_due_date' => $nextDue,
    'reminder_date' => $remDate,
    'reminder_time' => '10:30 AM',
    'clinic_name' => 'Green Paws Clinic',
    'notification_enabled' => true,
], $t1);
if ($vaxCreate['code'] !== 201) die("FAILED vax create: " . json_encode($vaxCreate) . "\n");
$vaxId = (int)$vaxCreate['body']['data']['vaccine']['id'];

$vaxList = callApi('GET', "$baseUrl/vaccinations", null, $t1);
$foundVax = $vaxList['body']['data'][0] ?? null;
if (!$foundVax || $foundVax['reminder_date'] !== $remDate || $foundVax['reminder_time'] !== '10:30 AM' || $foundVax['reminder_status'] !== 'Due Soon') {
    die("FAILED vax list check: " . json_encode($vaxList) . "\n");
}

// Disable vax notification -> must disappear from eligible/vaccinations
$vaxUpd = callApi('PUT', "$baseUrl/vaccinations/$vaxId", [
    'pet_id' => $petId1,
    'vaccine_name' => 'Rabies Updated',
    'vaccination_date' => date('Y-m-d'),
    'next_due_date' => $nextDue,
    'reminder_date' => $remDate,
    'reminder_time' => '11:45 AM',
    'notification_enabled' => false,
], $t1);
if ($vaxUpd['code'] !== 200 || $vaxUpd['body']['data']['vaccine']['notification_enabled'] !== false) {
    die("FAILED vax update: " . json_encode($vaxUpd) . "\n");
}
$eligVax = callApi('GET', "$baseUrl/reminders/eligible/vaccinations", null, $t1);
if (count($eligVax['body']['data']['items']) !== 0) {
    die("FAILED: disabled vaccination still returned in eligible\n");
}
echo "[PASS 2] Vaccination Reminder Create, Update, Reminder Date/Time, Due Soon Status & Notif Toggle verified\n";

// 3. Medication Reminder Full CRUD (Twice Daily + Complete + Notification Toggle)
$medCreate = callApi('POST', "$baseUrl/pets/$petId1/medications", [
    'medicine_name' => 'Cefpodoxime',
    'dosage' => '1 tablet',
    'frequency' => 'Twice Daily',
    'scheduled_time' => '08:00 AM',
    'additional_times' => '08:00 PM',
    'start_date' => date('Y-m-d'),
    'end_date' => date('Y-m-d', strtotime('+7 days')),
    'notification_enabled' => true,
], $t1);
if ($medCreate['code'] !== 201) die("FAILED med create: " . json_encode($medCreate) . "\n");
$medId = (int)$medCreate['body']['data']['id'];
if ($medCreate['body']['data']['additional_times'] !== '08:00 PM' || $medCreate['body']['data']['status'] !== 'Active') {
    die("FAILED med fields check: " . json_encode($medCreate) . "\n");
}

// Edit to Custom 3 times
$medEdit = callApi('PUT', "$baseUrl/medications/$medId", [
    'medicine_name' => 'Cefpodoxime Forte',
    'dosage' => '2 tablets',
    'frequency' => 'Custom',
    'scheduled_time' => '07:30 AM',
    'additional_times' => '01:30 PM,09:30 PM',
    'notification_enabled' => true,
], $t1);
if ($medEdit['code'] !== 200 || $medEdit['body']['data']['additional_times'] !== '01:30 PM,09:30 PM') {
    die("FAILED med edit: " . json_encode($medEdit) . "\n");
}

// Mark Completed -> excluded from eligible/medications, kept in /api/medications
$medComplete = callApi('PATCH', "$baseUrl/medications/$medId/status", ['status' => 'Completed'], $t1);
if ($medComplete['code'] !== 200 || $medComplete['body']['data']['status'] !== 'Completed') {
    die("FAILED med complete: " . json_encode($medComplete) . "\n");
}
$eligMed = callApi('GET', "$baseUrl/reminders/eligible/medications", null, $t1);
$allMeds = callApi('GET', "$baseUrl/medications", null, $t1);
if (count($eligMed['body']['data']['items']) !== 0 || count($allMeds['body']['data']) !== 1) {
    die("FAILED med status filtering: elig=" . json_encode($eligMed) . " all=" . json_encode($allMeds) . "\n");
}
echo "[PASS 3] Medication Reminder Create, Twice Daily / Custom Multi-Time Edit, Complete & Listing verified\n";

// 4. Appointment Reminder Full CRUD (clinic_address + remind_before_minutes)
$apptCreate = callApi('POST', "$baseUrl/appointments", [
    'pet_id' => $petId1,
    'title' => 'Orthopedic Checkup',
    'clinic_or_vet' => 'Dr. Meera Clinic',
    'clinic_address' => '45 Lake View Road',
    'appointment_date' => date('Y-m-d', strtotime('+2 days')),
    'appointment_time' => '03:30 PM',
    'remind_before_minutes' => 30,
    'notification_enabled' => true,
], $t1);
if ($apptCreate['code'] !== 201) die("FAILED appt create: " . json_encode($apptCreate) . "\n");
$apptId = (int)$apptCreate['body']['data']['id'];
if ($apptCreate['body']['data']['clinic_address'] !== '45 Lake View Road' || (int)$apptCreate['body']['data']['remind_before_minutes'] !== 30) {
    die("FAILED appt fields: " . json_encode($apptCreate) . "\n");
}

$apptUpd = callApi('PUT', "$baseUrl/appointments/$apptId", [
    'pet_id' => $petId1,
    'title' => 'Cardiology Follow-up',
    'clinic_or_vet' => 'City Pet Hospital',
    'clinic_address' => '99 MG Street',
    'appointment_date' => date('Y-m-d', strtotime('+3 days')),
    'appointment_time' => '11:00 AM',
    'remind_before_minutes' => 1440,
    'notification_enabled' => true,
], $t1);
if ($apptUpd['code'] !== 200 || (int)$apptUpd['body']['data']['remind_before_minutes'] !== 1440) {
    die("FAILED appt update: " . json_encode($apptUpd) . "\n");
}
echo "[PASS 4] Appointment Reminder Create, Clinic Address, Lead Time & Full Edit verified\n";

// 5. Cross-Account Security Check (User 2 cannot read, edit, or delete User 1's records)
$u2Vax = callApi('GET', "$baseUrl/vaccinations", null, $t2);
$u2Med = callApi('GET', "$baseUrl/medications", null, $t2);
$u2Appt = callApi('GET', "$baseUrl/appointments", null, $t2);
if (!empty($u2Vax['body']['data']) || !empty($u2Med['body']['data']) || !empty($u2Appt['body']['data'])) {
    die("FAILED: User 2 saw User 1's records!\n");
}
$u2SpoofDel = callApi('DELETE', "$baseUrl/appointments/$apptId", null, $t2);
$u2SpoofVax = callApi('DELETE', "$baseUrl/vaccinations/$vaxId", null, $t2);
$u2SpoofMed = callApi('DELETE', "$baseUrl/medications/$medId", null, $t2);
if ($u2SpoofDel['code'] !== 404 || $u2SpoofVax['code'] !== 404 || $u2SpoofMed['code'] !== 404) {
    die("FAILED: User 2 modified User 1's reminders!\n");
}
echo "[PASS 5] Cross-account ownership enforcement verified across all 3 reminder types\n";

// 6. Clean Deletions by Owner
$dVax = callApi('DELETE', "$baseUrl/vaccinations/$vaxId", null, $t1);
$dMed = callApi('DELETE', "$baseUrl/medications/$medId", null, $t1);
$dAppt = callApi('DELETE', "$baseUrl/appointments/$apptId", null, $t1);
if ($dVax['code'] !== 200 || $dMed['code'] !== 200 || $dAppt['code'] !== 200) {
    die("FAILED owner deletions\n");
}
echo "[PASS 6] Clean DELETE verified for Vaccination, Medication & Appointment reminders\n";

$pdo->exec("DELETE FROM users WHERE email IN ('rem_u1@petcare.com', 'rem_u2@petcare.com')");
echo "\n>>> ALL 6 DETAILED REMINDER CRUD & SECURITY CHECKS PASSED! <<<\n";
