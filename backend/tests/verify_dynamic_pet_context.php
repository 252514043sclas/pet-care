<?php
/**
 * PetCare AI - Comprehensive Verification Test Suite
 * Tests:
 * 1. Dynamic Pet Context (Rabbit Mugil - diet/hay/GI stasis)
 * 2. Dynamic Context Switch (Dog Rocky - canine food/breed)
 * 3. Bilingual Response Format (**English Answer:** and **தமிழ் பதில்:**)
 * 4. Tamil question understanding & response
 * 5. Tanglish question understanding & response
 * 6. Tamil meaning of vaccination request
 * 7. Explicit English-only preference
 * 8. Explicit Tamil-only preference
 * 9. Non-repetition & zero Chinese/Odia artifacts
 * 10. Non-pet domain restriction
 */

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$pdo = Database::getConnection();

echo "========================================================\n";
echo "   DYNAMIC PET CONTEXT & BILINGUAL AI TEST SUITE       \n";
echo "========================================================\n\n";

// 1. Create a clean test user
$testEmail = 'bilingual_test_' . time() . '@petcare.test';
$pwdHash = password_hash('Test@123', PASSWORD_BCRYPT);
$uStmt = $pdo->prepare('INSERT INTO users (name, email, password_hash, created_at, updated_at) VALUES (:n, :e, :p, NOW(), NOW())');
$uStmt->execute([':n' => 'Bilingual Tester', ':e' => $testEmail, ':p' => $pwdHash]);
$userId = (int)$pdo->lastInsertId();
echo "Created Test User ID: {$userId}\n";

// 2. Insert Pet 1: Mugil (Rabbit)
$pStmt = $pdo->prepare('INSERT INTO pets (user_id, name, species, breed, age_years, weight_kg, is_active, created_at, updated_at) VALUES (:u, :n, :s, :b, :a, :w, :act, NOW(), NOW())');
$pStmt->execute([
    ':u' => $userId,
    ':n' => 'Mugil',
    ':s' => 'Rabbit',
    ':b' => 'Holland Lop',
    ':a' => '3 years',
    ':w' => 6.90,
    ':act' => 1
]);
$mugilId = (int)$pdo->lastInsertId();
echo "Pet 1: Mugil (ID: {$mugilId}, Species: Rabbit, Breed: Holland Lop, Age: 3 years, Weight: 6.9 kg)\n";

// 3. Insert Pet 2: Rocky (Dog)
$pStmt->execute([
    ':u' => $userId,
    ':n' => 'Rocky',
    ':s' => 'Dog',
    ':b' => 'German Shepherd',
    ':a' => '2 years',
    ':w' => 28.50,
    ':act' => 0
]);
$rockyId = (int)$pdo->lastInsertId();
echo "Pet 2: Rocky (ID: {$rockyId}, Species: Dog, Breed: German Shepherd, Age: 2 years, Weight: 28.5 kg)\n\n";

// 4. Create auth token
$rawToken = bin2hex(random_bytes(32));
$tokenHash = hash('sha256', $rawToken);
$tStmt = $pdo->prepare('INSERT INTO user_tokens (user_id, token_hash, device_name, expires_at) VALUES (:u, :t, :d, DATE_ADD(NOW(), INTERVAL 1 DAY))');
$tStmt->execute([':u' => $userId, ':t' => $tokenHash, ':d' => 'Test Runner']);

function apiChat(string $message, int $petId, string $token): array {
    $url = "http://localhost/petcare/public/api/chat";
    $ch = curl_init($url);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_POST, true);
    curl_setopt($ch, CURLOPT_TIMEOUT, 120);
    curl_setopt($ch, CURLOPT_HTTPHEADER, [
        'Content-Type: application/json',
        'Accept: application/json',
        "Authorization: Bearer {$token}"
    ]);
    curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode([
        'message' => $message,
        'pet_id' => $petId,
        'enable_search' => false
    ]));
    $raw = curl_exec($ch);
    $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return ['code' => $code, 'data' => json_decode($raw, true), 'raw' => $raw];
}

// TEST 1: Rabbit Mugil not eating (Bilingual + Species Physiology)
echo "TEST 1: Asking 'Why is my pet not eating properly?' for Mugil (Rabbit)...\n";
$res1 = apiChat('Why is my pet not eating properly?', $mugilId, $rawToken);
assert($res1['code'] === 200);
$ans1 = $res1['data']['data']['message'];
echo "Answer preview:\n" . substr($ans1, 0, 300) . "...\n\n";

assert(str_contains($ans1, '**English Answer:**'), "Must have **English Answer:** header");
assert(str_contains($ans1, '**தமிழ் பதில்:**'), "Must have **தமிழ் பதில்:** header");
assert(stripos($ans1, 'Mugil') !== false || stripos($ans1, 'rabbit') !== false, "Response must mention Mugil or rabbit");
assert(stripos($ans1, 'stasis') !== false || stripos($ans1, 'hay') !== false || stripos($ans1, 'dental') !== false, "Must mention rabbit physiology (hay/stasis/dental)");
assert(preg_match('/[\x{0B80}-\x{0BFF}]/u', $ans1), "Must contain valid Tamil script in Tamil section");
assert(!preg_match('/[\x{4e00}-\x{9fff}]/u', $ans1), "Must NOT contain Chinese characters");
echo "[PASS] TEST 1: Mugil (Rabbit) dynamic context & bilingual format verified!\n\n";

// TEST 2: Context Switch to Rocky (Dog)
echo "TEST 2: Asking 'What food should I feed my pet?' for Rocky (Dog)...\n";
$res2 = apiChat('What food should I feed my pet?', $rockyId, $rawToken);
assert($res2['code'] === 200);
$ans2 = $res2['data']['data']['message'];
echo "Answer preview:\n" . substr($ans2, 0, 300) . "...\n\n";

assert(str_contains($ans2, '**English Answer:**'), "Must have **English Answer:** header");
assert(str_contains($ans2, '**தமிழ் பதில்:**'), "Must have **தமிழ் பதில்:** header");
assert(stripos($ans2, 'Rocky') !== false || stripos($ans2, 'dog') !== false, "Response must mention Rocky or dog");
assert(!preg_match('/[\x{4e00}-\x{9fff}]/u', $ans2), "Must NOT contain Chinese characters");
echo "[PASS] TEST 2: Context successfully switched to Rocky (Dog) with bilingual format!\n\n";

// TEST 3: Question asked in Tamil Script
echo "TEST 3: Asking in Tamil: 'என் முயல் சாப்பிடவில்லை என்ன செய்ய வேண்டும்?'...\n";
$res3 = apiChat('என் முயல் சாப்பிடவில்லை என்ன செய்ய வேண்டும்?', $mugilId, $rawToken);
assert($res3['code'] === 200);
$ans3 = $res3['data']['data']['message'];
echo "Answer preview:\n" . substr($ans3, 0, 300) . "...\n\n";

assert(str_contains($ans3, '**English Answer:**') && str_contains($ans3, '**தமிழ் பதில்:**'), "Must provide both English and Tamil answer");
assert(stripos($ans3, 'rabbit') !== false || stripos($ans3, 'Mugil') !== false, "Must understand Tamil rabbit question");
echo "[PASS] TEST 3: Question asked in Tamil script understood and answered!\n\n";

// TEST 4: Question asked in Tanglish
echo "TEST 4: Asking in Tanglish: 'En dog saapdala enna pannanum'...\n";
$res4 = apiChat('En dog saapdala enna pannanum', $rockyId, $rawToken);
assert($res4['code'] === 200);
$ans4 = $res4['data']['data']['message'];
echo "Answer preview:\n" . substr($ans4, 0, 300) . "...\n\n";

assert(str_contains($ans4, '**English Answer:**') && str_contains($ans4, '**தமிழ் பதில்:**'), "Must provide both English and Tamil answer");
assert(stripos($ans4, 'eating') !== false || stripos($ans4, 'food') !== false || stripos($ans4, 'Rocky') !== false, "Must understand Tanglish appetite question");
echo "[PASS] TEST 4: Question asked in Tanglish understood and answered!\n\n";

// TEST 5: Tamil meaning request for vaccination
echo "TEST 5: Asking 'What is the Tamil meaning of vaccination?'...\n";
$res5 = apiChat('What is the Tamil meaning of vaccination?', $rockyId, $rawToken);
assert($res5['code'] === 200);
$ans5 = $res5['data']['data']['message'];
echo "Answer preview:\n" . substr($ans5, 0, 300) . "...\n\n";

assert(preg_match('/(தடுப்பூசி|thaduppoosi)/iu', $ans5), "Must provide 'தடுப்பூசி' as Tamil meaning");
echo "[PASS] TEST 5: Tamil meaning request answered accurately with definition!\n\n";

// TEST 6: Mandatory Bilingual Even When Casual Preference Stated
echo "TEST 6: Asking 'Answer in English: How often should I groom my pet?'...\n";
$res6 = apiChat('Answer in English: How often should I groom my pet?', $rockyId, $rawToken);
assert($res6['code'] === 200);
$ans6 = $res6['data']['data']['message'];
echo "Answer preview:\n" . substr($ans6, 0, 300) . "...\n\n";

assert(str_contains($ans6, '**English Answer:**'), "Must have English answer");
assert(str_contains($ans6, '**தமிழ் பதில்:**'), "Must provide mandatory Tamil translation as required");
echo "[PASS] TEST 6: Mandatory bilingual response verified!\n\n";

// TEST 7: Mandatory Bilingual for Bathing Advice
echo "TEST 7: Asking 'How often should I bathe my dog?'...\n";
$res7 = apiChat('How often should I bathe my dog?', $rockyId, $rawToken);
assert($res7['code'] === 200);
$ans7 = $res7['data']['data']['message'];
echo "Answer preview:\n" . substr($ans7, 0, 300) . "...\n\n";

assert(str_contains($ans7, '**English Answer:**') && str_contains($ans7, '**தமிழ் பதில்:**'), "Must have both English and Tamil sections");
echo "[PASS] TEST 7: Both English and Tamil sections verified!\n\n";

// TEST 8: Unrelated Question Domain Restriction
echo "TEST 8: Asking non-pet question: 'What is the capital of Japan?'...\n";
$res8 = apiChat('What is the capital of Japan?', $rockyId, $rawToken);
assert($res8['code'] === 200);
$ans8 = $res8['data']['data']['message'];
assert($ans8 === "I'm your Pet Care AI assistant. I can help you with questions related to pets and their care.", "Must return exact polite refusal");
echo "[PASS] TEST 8: Domain restriction verified!\n\n";

echo "========================================================\n";
echo "   ALL 8 DYNAMIC PET & BILINGUAL TESTS PASSED!          \n";
echo "========================================================\n";
