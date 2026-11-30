<?php

declare(strict_types=1);

require_once __DIR__ . '/../src/Utils/Database.php';

use App\Utils\Database;

$pdo = Database::getConnection();

// Delete existing test accounts if any
$pdo->exec("DELETE FROM users WHERE email IN ('usera_reminders@test.com', 'userb_reminders@test.com')");

$hash = password_hash('Password123', PASSWORD_BCRYPT);

// Insert User A
$stmt = $pdo->prepare("INSERT INTO users (name, email, password_hash, created_at) VALUES ('User Alpha', 'usera_reminders@test.com', :pw, NOW())");
$stmt->execute([':pw' => $hash]);
$userAId = (int)$pdo->lastInsertId();

// Insert Pet for User A
$stmt = $pdo->prepare("INSERT INTO pets (user_id, name, species, breed, age_years, weight_kg, is_active, created_at) VALUES (:uid, 'Max', 'Dog', 'Golden Retriever', '3', 25.0, 1, NOW())");
$stmt->execute([':uid' => $userAId]);
$petAId = (int)$pdo->lastInsertId();

// Insert 3 Reminders for User A
$stmt = $pdo->prepare("INSERT INTO grooming_reminders (user_id, pet_id, activity, reminder_date, reminder_time, notification_enabled, status, created_at) VALUES 
(?, ?, 'Bathing & Coat Wash', '2026-12-10', '10:00 AM', 1, 'Scheduled', NOW()),
(?, ?, 'Nail Trimming', '2026-12-15', '03:00 PM', 1, 'Scheduled', NOW()),
(?, ?, 'Ear Cleaning', '2026-12-20', '06:00 PM', 1, 'Scheduled', NOW())");
$stmt->execute([$userAId, $petAId, $userAId, $petAId, $userAId, $petAId]);

// Insert User B
$stmt = $pdo->prepare("INSERT INTO users (name, email, password_hash, created_at) VALUES ('User Beta', 'userb_reminders@test.com', :pw, NOW())");
$stmt->execute([':pw' => $hash]);
$userBId = (int)$pdo->lastInsertId();

// Insert Pet for User B (No reminders initially)
$stmt = $pdo->prepare("INSERT INTO pets (user_id, name, species, breed, age_years, weight_kg, is_active, created_at) VALUES (:uid, 'Luna', 'Cat', 'Persian', '2', 4.0, 1, NOW())");
$stmt->execute([':uid' => $userBId]);
$petBId = (int)$pdo->lastInsertId();

echo "SETUP COMPLETED:\n";
echo "User A: ID=$userAId, Email=usera_reminders@test.com, PetId=$petAId (3 reminders)\n";
echo "User B: ID=$userBId, Email=userb_reminders@test.com, PetId=$petBId (0 reminders)\n";
