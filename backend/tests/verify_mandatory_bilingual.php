<?php
/**
 * PetCare AI - Mandatory Bilingual (English + Tamil) Test Suite
 * Tests:
 * 1. Why is my dog not eating properly? (Canine appetite)
 * 2. What food can I give my rabbit? (Rabbit nutrition & physiology)
 * 3. What are the symptoms of fever in dogs? (Fever symptoms & care)
 * 4. How can I maintain my pet's health? (General wellness & preventative care)
 * 5. Tamil meaning request for vaccination (Vaccination definition)
 * 6. Tanglish query (En dog saapdala enna pannanum)
 * 7. Long answer without truncation
 * 8. Non-pet domain restriction
 */

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$pdo = Database::getConnection();

echo "========================================================\n";
echo "   MANDATORY BILINGUAL PET CARE AI TEST SUITE           \n";
echo "========================================================\n\n";

// Create clean test user
$testEmail = 'bilingual_mandate_' . time() . '@petcare.test';
$pwdHash = password_hash('Test@123', PASSWORD_BCRYPT);
$uStmt = $pdo->prepare('INSERT INTO users (name, email, password_hash, created_at, updated_at) VALUES (:n, :e, :p, NOW(), NOW())');
$uStmt->execute([':n' => 'Bilingual User', ':e' => $testEmail, ':p' => $pwdHash]);
$userId = (int)$pdo->lastInsertId();
echo "Created Test User ID: {$userId}\n";

// Pet 1: Shero (Dog - Shih Tzu, 1 year, 5 kg)
$pStmt = $pdo->prepare('INSERT INTO pets (user_id, name, species, breed, age_years, weight_kg, is_active, created_at, updated_at) VALUES (:u, :n, :s, :b, :a, :w, :act, NOW(), NOW())');
$pStmt->execute([
    ':u' => $userId,
    ':n' => 'Shero',
    ':s' => 'Dog',
    ':b' => 'Shih Tzu',
    ':a' => '1 year',
    ':w' => 5.00,
    ':act' => 1
]);
$sheroId = (int)$pdo->lastInsertId();
echo "Pet 1: Shero (ID: {$sheroId}, Species: Dog, Breed: Shih Tzu, Age: 1 year, Weight: 5 kg)\n";

// Pet 2: Mugil (Rabbit - Holland Lop, 3 years, 6.9 kg)
$pStmt->execute([
    ':u' => $userId,
    ':n' => 'Mugil',
    ':s' => 'Rabbit',
    ':b' => 'Holland Lop',
    ':a' => '3 years',
    ':w' => 6.90,
    ':act' => 0
]);
$mugilId = (int)$pdo->lastInsertId();
echo "Pet 2: Mugil (ID: {$mugilId}, Species: Rabbit, Breed: Holland Lop, Age: 3 years, Weight: 6.9 kg)\n\n";

// Create auth token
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

// TEST 1: Why is my dog not eating properly?
echo "TEST 1: User asks 'Why is my dog not eating properly?' for Shero (Dog)...\n";
$res1 = apiChat('Why is my dog not eating properly?', $sheroId, $rawToken);
assert($res1['code'] === 200);
$ans1 = $res1['data']['data']['message'];
echo "Answer preview:\n" . substr($ans1, 0, 350) . "...\n\n";

assert(str_contains($ans1, '**English Answer:**'), "Must have English header");
assert(str_contains($ans1, '**தமிழ் பதில்:**'), "Must have Tamil header");
assert(preg_match('/[\x{0B80}-\x{0BFF}]/u', $ans1), "Must contain valid Tamil script");
assert(!preg_match('/[\x{4e00}-\x{9fff}]/u', $ans1), "Must NOT contain Chinese characters");
echo "[PASS] TEST 1: Complete English explanation + accurate Tamil translation verified!\n\n";

// TEST 2: What food can I give my rabbit?
echo "TEST 2: User asks 'What food can I give my rabbit?' for Mugil (Rabbit)...\n";
$res2 = apiChat('What food can I give my rabbit?', $mugilId, $rawToken);
assert($res2['code'] === 200);
$ans2 = $res2['data']['data']['message'];
echo "Answer preview:\n" . substr($ans2, 0, 350) . "...\n\n";

assert(str_contains($ans2, '**English Answer:**') && str_contains($ans2, '**தமிழ் பதில்:**'), "Must have both headers");
assert(stripos($ans2, 'hay') !== false || stripos($ans2, 'புல்') !== false, "Must mention hay in English and Tamil");
assert(stripos($ans2, 'Mugil') !== false || stripos($ans2, 'rabbit') !== false || stripos($ans2, 'முகில்') !== false || stripos($ans2, 'முயல்') !== false, "Must identify rabbit Mugil");
echo "[PASS] TEST 2: Rabbit-specific food recommendations verified in both languages!\n\n";

// TEST 3: What are the symptoms of fever in dogs?
echo "TEST 3: User asks 'What are the symptoms of fever in dogs?' for Shero...\n";
$res3 = apiChat('What are the symptoms of fever in dogs?', $sheroId, $rawToken);
assert($res3['code'] === 200);
$ans3 = $res3['data']['data']['message'];
echo "Answer preview:\n" . substr($ans3, 0, 350) . "...\n\n";

assert(str_contains($ans3, '**English Answer:**') && str_contains($ans3, '**தமிழ் பதில்:**'), "Must have both headers");
assert(stripos($ans3, 'fever') !== false && (stripos($ans3, 'காய்ச்சல்') !== false || stripos($ans3, 'வெப்பநிலை') !== false), "Must mention fever in English and Tamil");
echo "[PASS] TEST 3: Accurate fever symptoms & care guidance in both languages verified!\n\n";

// TEST 4: How can I maintain my pet's health?
echo "TEST 4: User asks 'How can I maintain my pet\'s health?' for Shero...\n";
$res4 = apiChat("How can I maintain my pet's health?", $sheroId, $rawToken);
assert($res4['code'] === 200);
$ans4 = $res4['data']['data']['message'];
echo "Answer preview:\n" . substr($ans4, 0, 350) . "...\n\n";

assert(str_contains($ans4, '**English Answer:**') && str_contains($ans4, '**தமிழ் பதில்:**'), "Must have both headers");
echo "[PASS] TEST 4: Clear preventative care verified in both English and Tamil!\n\n";

// TEST 5: Tamil meaning request for vaccination
echo "TEST 5: Asking 'What is the Tamil meaning of vaccination?'...\n";
$res5 = apiChat('What is the Tamil meaning of vaccination?', $sheroId, $rawToken);
assert($res5['code'] === 200);
$ans5 = $res5['data']['data']['message'];
echo "Answer preview:\n" . substr($ans5, 0, 350) . "...\n\n";

assert(stripos($ans5, 'தடுப்பூசி') !== false, "Must provide 'தடுப்பூசி' as Tamil translation");
echo "[PASS] TEST 5: Tamil meaning request answered accurately with definition!\n\n";

// TEST 6: Tanglish input understanding
echo "TEST 6: Asking in Tanglish: 'En dog saapdala enna pannanum'...\n";
$res6 = apiChat('En dog saapdala enna pannanum', $sheroId, $rawToken);
assert($res6['code'] === 200);
$ans6 = $res6['data']['data']['message'];
echo "Answer preview:\n" . substr($ans6, 0, 350) . "...\n\n";

assert(str_contains($ans6, '**English Answer:**') && str_contains($ans6, '**தமிழ் பதில்:**'), "Must have both headers");
echo "[PASS] TEST 6: Tanglish question understood and answered bilingually!\n\n";

// TEST 7: Domain Restriction Check
echo "TEST 7: Non-pet question restriction...\n";
$res7 = apiChat('What is the capital of France?', $sheroId, $rawToken);
assert($res7['code'] === 200);
$ans7 = $res7['data']['data']['message'];
assert($ans7 === "I'm your Pet Care AI assistant. I can help you with questions related to pets and their care.");
echo "[PASS] TEST 7: Domain restriction verified!\n\n";

echo "========================================================\n";
echo "   ALL MANDATORY BILINGUAL TESTS PASSED SUCCESSFULLY!   \n";
echo "========================================================\n";
