<?php

declare(strict_types=1);

namespace App\Controllers;

use App\Utils\Database;
use App\Utils\Response;
use PDO;

class PreferenceController {
    private function parseBool($value, bool $default = true): bool {
        if (is_bool($value)) {
            return $value;
        }
        if (is_int($value) || is_float($value)) {
            return ((int)$value) !== 0;
        }
        $filtered = filter_var($value, FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE);
        return $filtered ?? $default;
    }

    private function upsertCategoryPref(PDO $pdo, int $userId, ?int $petId, string $category, bool $isEnabled): void {
        if ($petId !== null && $petId > 0) {
            $stmt = $pdo->prepare('SELECT id FROM reminder_preferences WHERE user_id = :user_id AND pet_id = :pet_id AND category = :category LIMIT 1');
            $stmt->execute([':user_id' => $userId, ':pet_id' => $petId, ':category' => $category]);
        } else {
            $stmt = $pdo->prepare('SELECT id FROM reminder_preferences WHERE user_id = :user_id AND pet_id IS NULL AND category = :category LIMIT 1');
            $stmt->execute([':user_id' => $userId, ':category' => $category]);
        }

        $existing = $stmt->fetch(PDO::FETCH_ASSOC);
        $val = $isEnabled ? 1 : 0;

        if ($existing) {
            $upd = $pdo->prepare('UPDATE reminder_preferences SET is_enabled = :val, updated_at = NOW() WHERE id = :id');
            $upd->execute([':val' => $val, ':id' => $existing['id']]);
        } else {
            $ins = $pdo->prepare(
                'INSERT INTO reminder_preferences (user_id, pet_id, category, is_enabled, created_at, updated_at)
                 VALUES (:user_id, :pet_id, :category, :is_enabled, NOW(), NOW())'
            );
            $ins->execute([
                ':user_id' => $userId,
                ':pet_id' => ($petId !== null && $petId > 0) ? $petId : null,
                ':category' => $category,
                ':is_enabled' => $val,
            ]);
        }
    }

    public function getPreferences(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $stmt = $pdo->prepare('SELECT * FROM user_preferences WHERE user_id = :user_id LIMIT 1');
        $stmt->execute([':user_id' => $userId]);
        $prefs = $stmt->fetch(PDO::FETCH_ASSOC);

        if (!$prefs) {
            $ins = $pdo->prepare(
                'INSERT INTO user_preferences (user_id, notif_vaccination, notif_medication, notif_appointments, theme_mode, font_size)
                 VALUES (:user_id, 1, 1, 1, "system", "normal")'
            );
            $ins->execute([':user_id' => $userId]);

            $stmt->execute([':user_id' => $userId]);
            $prefs = $stmt->fetch(PDO::FETCH_ASSOC);
        }

        // Ensure normalized reminder_preferences rows stay synchronized
        $this->upsertCategoryPref($pdo, $userId, null, 'vaccination', (bool)$prefs['notif_vaccination']);
        $this->upsertCategoryPref($pdo, $userId, null, 'medication', (bool)$prefs['notif_medication']);
        $this->upsertCategoryPref($pdo, $userId, null, 'appointments', (bool)$prefs['notif_appointments']);

        Response::success([
            'user_id' => $userId,
            'notif_vaccination' => (bool)$prefs['notif_vaccination'],
            'notif_medication' => (bool)$prefs['notif_medication'],
            'notif_appointments' => (bool)$prefs['notif_appointments'],
            'theme_mode' => $prefs['theme_mode'],
            'font_size' => $prefs['font_size'],
        ]);
    }

    public function updatePreferences(array $currentUser, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        // Optional pet_id ownership verification
        $petId = null;
        if (isset($input['pet_id']) && is_numeric($input['pet_id']) && (int)$input['pet_id'] > 0) {
            $reqPetId = (int)$input['pet_id'];
            $petCheck = $pdo->prepare('SELECT id FROM pets WHERE id = :id AND user_id = :user_id LIMIT 1');
            $petCheck->execute([':id' => $reqPetId, ':user_id' => $userId]);
            if (!$petCheck->fetch()) {
                Response::notFound('Pet profile not found or unauthorized');
            }
            $petId = $reqPetId;
        }

        // Ensure user_preferences row exists
        $stmt = $pdo->prepare('SELECT id FROM user_preferences WHERE user_id = :user_id LIMIT 1');
        $stmt->execute([':user_id' => $userId]);
        if (!$stmt->fetch()) {
            $ins = $pdo->prepare(
                'INSERT INTO user_preferences (user_id, notif_vaccination, notif_medication, notif_appointments, theme_mode, font_size)
                 VALUES (:user_id, 1, 1, 1, "system", "normal")'
            );
            $ins->execute([':user_id' => $userId]);
        }

        $fields = [];
        $params = [':user_id' => $userId];

        if (array_key_exists('notif_vaccination', $input) && $input['notif_vaccination'] !== null) {
            $enabled = $this->parseBool($input['notif_vaccination']);
            $fields[] = 'notif_vaccination = :nv';
            $params[':nv'] = $enabled ? 1 : 0;
            $this->upsertCategoryPref($pdo, $userId, null, 'vaccination', $enabled);
            if ($petId !== null) {
                $this->upsertCategoryPref($pdo, $userId, $petId, 'vaccination', $enabled);
            }
        }
        if (array_key_exists('notif_medication', $input) && $input['notif_medication'] !== null) {
            $enabled = $this->parseBool($input['notif_medication']);
            $fields[] = 'notif_medication = :nm';
            $params[':nm'] = $enabled ? 1 : 0;
            $this->upsertCategoryPref($pdo, $userId, null, 'medication', $enabled);
            if ($petId !== null) {
                $this->upsertCategoryPref($pdo, $userId, $petId, 'medication', $enabled);
            }
        }
        if (array_key_exists('notif_appointments', $input) && $input['notif_appointments'] !== null) {
            $enabled = $this->parseBool($input['notif_appointments']);
            $fields[] = 'notif_appointments = :na';
            $params[':na'] = $enabled ? 1 : 0;
            $this->upsertCategoryPref($pdo, $userId, null, 'appointments', $enabled);
            if ($petId !== null) {
                $this->upsertCategoryPref($pdo, $userId, $petId, 'appointments', $enabled);
            }
        }
        if (isset($input['theme_mode'])) {
            $fields[] = 'theme_mode = :tm';
            $params[':tm'] = in_array($input['theme_mode'], ['light', 'dark', 'system'], true) ? $input['theme_mode'] : 'system';
        }
        if (isset($input['font_size'])) {
            $fields[] = 'font_size = :fs';
            $params[':fs'] = in_array($input['font_size'], ['small', 'normal', 'large'], true) ? $input['font_size'] : 'normal';
        }

        if (!empty($fields)) {
            $sql = 'UPDATE user_preferences SET ' . implode(', ', $fields) . ', updated_at = NOW() WHERE user_id = :user_id';
            $updateStmt = $pdo->prepare($sql);
            $updateStmt->execute($params);
        }

        $fetchStmt = $pdo->prepare('SELECT * FROM user_preferences WHERE user_id = :user_id LIMIT 1');
        $fetchStmt->execute([':user_id' => $userId]);
        $prefs = $fetchStmt->fetch(PDO::FETCH_ASSOC);

        Response::success([
            'user_id' => $userId,
            'notif_vaccination' => (bool)$prefs['notif_vaccination'],
            'notif_medication' => (bool)$prefs['notif_medication'],
            'notif_appointments' => (bool)$prefs['notif_appointments'],
            'theme_mode' => $prefs['theme_mode'],
            'font_size' => $prefs['font_size'],
        ], 'Preferences updated successfully');
    }
}
