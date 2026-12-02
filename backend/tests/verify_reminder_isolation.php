<?php

declare(strict_types=1);

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$baseUrl = 'http://localhost/petcare/public/api';

function postJson(string $url, array $data, ?string $token = null): array {
    $ch = curl_init($url);
    $payload = json_encode($data);
    $headers = [
        'Content-Type: application/json',
        'Accept: application/json',
    ];
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_POSTFIELDS, $payload);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    curl_setopt($ch, CURLOPT_TIMEOUT, 10);
    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    $decoded = json_decode($response ?: '', true);
    return ['code' => $httpCode, 'body' => $decoded];
}

function getJson(string $url, ?string $token = null): array {
    $ch = curl_init($url);
    $headers = ['Accept: application/json'];
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    curl_setopt($ch, CURLOPT_TIMEOUT, 10);
    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    $decoded = json_decode($response ?: '', true);
    return ['code' => $httpCode, 'body' => $decoded];
}

function deleteJson(string $url, ?string $token = null): array {
    $ch = curl_init($url);
    $headers = ['Accept: application/json'];
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, 'DELETE');
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    curl_setopt($ch, CURLOPT_TIMEOUT, 10);
    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    $decoded = json_decode($response ?: '', true);
    return ['code' => $httpCode, 'body' => $decoded];
}

echo "=== PET CARE REMINDER & NOTIFICATION ISOLATION TEST SUITE ===\n\n";

$pdo = Database::getConnection();

// Clean test users if exist
$pdo->exec("DELETE FROM users WHERE email IN ('test_user_a@petcare.com', 'test_user_b@petcare.com')");

// 1. Register User A
echo "[TEST 1] Register User A (test_user_a@petcare.com)... ";
$regA = postJson("$baseUrl/auth/register", [
    'name' => 'User Alpha',
    'email' => 'test_user_a@petcare.com',
    'password' => 'Password123!',
]);
if ($regA['code'] !== 201 && $regA['code'] !== 200) {
    die("FAILED: " . json_encode($regA) . "\n");
}
$tokenA = $regA['body']['data']['token'];
$userIdA = $regA['body']['data']['user']['id'];
echo "PASSED (User ID: $userIdA)\n";

// 2. Register User B
echo "[TEST 2] Register User B (test_user_b@petcare.com)... ";
$regB = postJson("$baseUrl/auth/register", [
    'name' => 'User Beta',
    'email' => 'test_user_b@petcare.com',
    'password' => 'Password123!',
]);
if ($regB['code'] !== 201 && $regB['code'] !== 200) {
    die("FAILED: " . json_encode($regB) . "\n");
}
$tokenB = $regB['body']['data']['token'];
$userIdB = $regB['body']['data']['user']['id'];
echo "PASSED (User ID: $userIdB)\n";

// 3. User B initially has NO reminders
echo "[TEST 3] Verify New User B has 0 reminders... ";
$remindersB = getJson("$baseUrl/grooming/reminders", $tokenB);
if ($remindersB['code'] !== 200 || count($remindersB['body']['data']) !== 0) {
    die("FAILED: Expected 0 reminders for User B, got: " . json_encode($remindersB) . "\n");
}
echo "PASSED (0 reminders)\n";

// 4. Create Pet for User A and User B
echo "[TEST 4] Create Pets for User A & User B... ";
$petA = postJson("$baseUrl/pets", [
    'name' => 'AlphaDog',
    'species' => 'Dog',
    'breed' => 'Golden Retriever',
    'age_years' => '3',
    'weight_kg' => 25.5,
], $tokenA);
$petIdA = $petA['body']['data']['id'];

$petB = postJson("$baseUrl/pets", [
    'name' => 'BetaCat',
    'species' => 'Cat',
    'breed' => 'Siamese',
    'age_years' => '2',
    'weight_kg' => 4.2,
], $tokenB);
$petIdB = $petB['body']['data']['id'];
echo "PASSED (Pet A: $petIdA, Pet B: $petIdB)\n";

// 5. Create 3 Reminders for User A
echo "[TEST 5] Create 3 Grooming Reminders for User A... ";
$r1 = postJson("$baseUrl/grooming/reminders", [
    'pet_id' => $petIdA,
    'activity' => 'Bathing & Coat Wash',
    'reminder_date' => '2026-12-05',
    'reminder_time' => '10:00 AM',
    'notification_enabled' => 1,
], $tokenA);

$r2 = postJson("$baseUrl/grooming/reminders", [
    'pet_id' => $petIdA,
    'activity' => 'Nail Trimming',
    'reminder_date' => '2026-12-10',
    'reminder_time' => '02:30 PM',
    'notification_enabled' => 1,
], $tokenA);

$r3 = postJson("$baseUrl/grooming/reminders", [
    'pet_id' => $petIdA,
    'activity' => 'Ear Cleaning',
    'reminder_date' => '2026-12-15',
    'reminder_time' => '05:00 PM',
    'notification_enabled' => 1,
], $tokenA);

if ($r1['code'] !== 200 || $r2['code'] !== 200 || $r3['code'] !== 200) {
    die("FAILED creating reminders for User A\n");
}
$rem1Id = $r1['body']['data']['id'];
$rem2Id = $r2['body']['data']['id'];
$rem3Id = $r3['body']['data']['id'];
echo "PASSED (Reminder IDs: $rem1Id, $rem2Id, $rem3Id)\n";

// 6. User A can retrieve all 3 reminders
echo "[TEST 6] Retrieve Reminders for User A... ";
$listA = getJson("$baseUrl/grooming/reminders", $tokenA);
if ($listA['code'] !== 200 || count($listA['body']['data']) !== 3) {
    die("FAILED: Expected 3 reminders for User A, got: " . count($listA['body']['data']) . "\n");
}
echo "PASSED (Found 3 reminders)\n";

// 7. User B STILL has 0 reminders (Strict Isolation)
echo "[TEST 7] Verify Account Isolation: User B cannot see User A's reminders... ";
$listB = getJson("$baseUrl/grooming/reminders", $tokenB);
if ($listB['code'] !== 200 || count($listB['body']['data']) !== 0) {
    die("FAILED: User B saw reminders belonging to User A!\n");
}
echo "PASSED (User B has exactly 0 reminders)\n";

// 8. User B cannot access User A's reminder by ID
echo "[TEST 8] Verify Access Control: User B cannot access User A's reminder by ID... ";
$detailB = getJson("$baseUrl/grooming/reminders/$rem1Id", $tokenB);
if ($detailB['code'] !== 404) {
    die("FAILED: User B was able to fetch User A's reminder ($rem1Id)! Status: " . $detailB['code'] . "\n");
}
echo "PASSED (404 Not Found / Unauthorized)\n";

// 9. User B cannot delete User A's reminder
echo "[TEST 9] Verify Deletion Protection: User B cannot delete User A's reminder... ";
$delB = deleteJson("$baseUrl/grooming/reminders/$rem1Id", $tokenB);
if ($delB['code'] !== 404) {
    die("FAILED: User B was able to delete User A's reminder! Status: " . $delB['code'] . "\n");
}
echo "PASSED (Access Denied)\n";

// 10. User B creates 1 reminder for Pet B
echo "[TEST 10] User B creates 1 reminder for Pet B... ";
$rB = postJson("$baseUrl/grooming/reminders", [
    'pet_id' => $petIdB,
    'activity' => 'Cat Fur Brushing',
    'reminder_date' => '2026-12-08',
    'reminder_time' => '04:00 PM',
    'notification_enabled' => 1,
], $tokenB);
if ($rB['code'] !== 200) {
    die("FAILED creating reminder for User B\n");
}
echo "PASSED (User B Reminder Created)\n";

// 11. User B sees only their 1 reminder, User A still has their 3
echo "[TEST 11] Verify Mutual Isolation... ";
$checkB = getJson("$baseUrl/grooming/reminders", $tokenB);
$checkA = getJson("$baseUrl/grooming/reminders", $tokenA);
if (count($checkB['body']['data']) !== 1 || count($checkA['body']['data']) !== 3) {
    die("FAILED: Counts mismatch! User B: " . count($checkB['body']['data']) . ", User A: " . count($checkA['body']['data']) . "\n");
}
echo "PASSED (User A has 3, User B has 1)\n";

// 12. User A deletes 1 reminder
echo "[TEST 12] User A deletes 1 reminder... ";
$delA = deleteJson("$baseUrl/grooming/reminders/$rem1Id", $tokenA);
if ($delA['code'] !== 200) {
    die("FAILED: User A could not delete their reminder: " . json_encode($delA) . "\n");
}
$afterDelA = getJson("$baseUrl/grooming/reminders", $tokenA);
if (count($afterDelA['body']['data']) !== 2) {
    die("FAILED: Expected 2 reminders after deletion, got: " . count($afterDelA['body']['data']) . "\n");
}
echo "PASSED (Reminder deleted, 2 remaining for User A)\n";

// 13. Cross-account pet_id spoofing protection (Grooming + Care + Diet)
echo "[TEST 13] Verify Pet Ownership Protection: User B cannot create reminders/meals on Pet A... ";
$spoofGrooming = postJson("$baseUrl/grooming/reminders", [
    'pet_id' => $petIdA,
    'activity' => 'Spoofed Bath',
    'reminder_date' => '2026-12-20',
    'reminder_time' => '09:00 AM',
], $tokenB);
if ($spoofGrooming['code'] === 200 || $spoofGrooming['code'] === 201) {
    die("FAILED: User B created grooming reminder on Pet A!\n");
}
$spoofCare = postJson("$baseUrl/reminders", [
    'pet_id' => $petIdA,
    'title' => 'Spoofed Care',
    'reminder_time' => '09:00 AM',
], $tokenB);
if ($spoofCare['code'] === 200 || $spoofCare['code'] === 201) {
    die("FAILED: User B created care reminder on Pet A!\n");
}
$spoofDiet = postJson("$baseUrl/diet/schedule", [
    'pet_id' => $petIdA,
    'meal_name' => 'Spoofed Meal',
    'scheduled_time' => '08:00 AM',
], $tokenB);
if ($spoofDiet['code'] === 200 || $spoofDiet['code'] === 201) {
    die("FAILED: User B created meal schedule on Pet A!\n");
}
echo "PASSED (All cross-account writes blocked)\n";

// 14. Meal Schedule & Dashboard Isolation
echo "[TEST 14] Verify Meal Schedule Isolation (User A creates meal, User B queries Pet A)... ";
$mealA = postJson("$baseUrl/diet/schedule", [
    'pet_id' => $petIdA,
    'meal_name' => 'Breakfast',
    'scheduled_time' => '08:00 AM',
    'food_name' => 'Kibble',
    'food_quantity' => '1 cup',
    'calories' => 300,
    'is_reminder_enabled' => 1,
], $tokenA);
if ($mealA['code'] !== 201 && $mealA['code'] !== 200) {
    die("FAILED creating meal schedule for User A: " . json_encode($mealA) . "\n");
}
$spoofGetMeal = getJson("$baseUrl/diet/schedule?pet_id=$petIdA", $tokenB);
if ($spoofGetMeal['code'] !== 200 || count($spoofGetMeal['body']['data']) !== 0) {
    die("FAILED: User B retrieved meal schedules for Pet A: " . json_encode($spoofGetMeal) . "\n");
}
$listMealB = getJson("$baseUrl/diet/schedule", $tokenB);
if ($listMealB['code'] !== 200 || count($listMealB['body']['data']) !== 0) {
    die("FAILED: User B has unexpected meal schedules: " . json_encode($listMealB) . "\n");
}
echo "PASSED (Meal schedules strictly isolated)\n";

// Cleanup test data
$pdo->exec("DELETE FROM users WHERE email IN ('test_user_a@petcare.com', 'test_user_b@petcare.com')");

echo "\n>>> ALL 14 BACKEND ISOLATION AND ACCESS CONTROL TESTS PASSED SUCCESSFULLY! <<<\n";
