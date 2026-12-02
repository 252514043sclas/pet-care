<?php

declare(strict_types=1);

namespace App\Controllers;

use App\Services\PetHealthScoringService;
use App\Utils\Database;
use App\Utils\Response;
use App\Utils\Validator;
use PDO;

class ReminderNotificationController {
    private function getOwnedPet(PDO $pdo, int $userId, int $petId): ?array {
        $stmt = $pdo->prepare('SELECT id, name, species FROM pets WHERE id = :id AND user_id = :user_id LIMIT 1');
        $stmt->execute([':id' => $petId, ':user_id' => $userId]);
        $pet = $stmt->fetch(PDO::FETCH_ASSOC);
        return $pet ?: null;
    }

    private function getUserPrefs(PDO $pdo, int $userId): array {
        $stmt = $pdo->prepare('SELECT notif_vaccination, notif_medication, notif_appointments FROM user_preferences WHERE user_id = :user_id LIMIT 1');
        $stmt->execute([':user_id' => $userId]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$row) {
            return [
                'notif_vaccination' => true,
                'notif_medication' => true,
                'notif_appointments' => true,
            ];
        }
        return [
            'notif_vaccination' => (bool)$row['notif_vaccination'],
            'notif_medication' => (bool)$row['notif_medication'],
            'notif_appointments' => (bool)$row['notif_appointments'],
        ];
    }

    private function fetchVaccinationsQuery(PDO $pdo, int $userId, ?int $petId = null, bool $onlyNotificationEnabled = false): array {
        $sql = '
            SELECT
                v.id AS vaccine_id,
                v.user_id,
                v.pet_id,
                p.name AS pet_name,
                p.species AS pet_species,
                v.vaccine_name,
                v.vaccination_date,
                v.next_due_date,
                v.reminder_date,
                v.reminder_time,
                v.batch_number,
                v.clinic_name,
                v.notes,
                v.notification_enabled
            FROM pet_vaccinations v
            INNER JOIN pets p ON v.pet_id = p.id AND p.user_id = :pet_user_id
            WHERE v.user_id = :user_id
              AND v.next_due_date IS NOT NULL
              AND TRIM(v.next_due_date) != ""
        ';
        if ($onlyNotificationEnabled) {
            $sql .= ' AND COALESCE(v.notification_enabled, 1) = 1';
        }
        $params = [':pet_user_id' => $userId, ':user_id' => $userId];
        if ($petId !== null && $petId > 0) {
            $sql .= ' AND v.pet_id = :pet_id';
            $params[':pet_id'] = $petId;
        }
        $sql .= ' ORDER BY v.next_due_date ASC, v.id DESC';

        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        $todayTs = strtotime(date('Y-m-d'));
        $items = [];
        foreach ($rows as $row) {
            $annotated = PetHealthScoringService::annotateVaccine($row);
            $dueTs = strtotime((string)$row['next_due_date']);
            if ($dueTs === false) {
                continue;
            }
            $daysUntil = (int)round(($dueTs - $todayTs) / 86400);
            $remStatus = $annotated['reminder_status'] ?? ($daysUntil < 0 ? 'Overdue' : ($daysUntil <= 30 ? 'Due Soon' : 'Upcoming'));
            $items[] = [
                'vaccine_id' => (int)$row['vaccine_id'],
                'user_id' => (int)$row['user_id'],
                'pet_id' => (int)$row['pet_id'],
                'pet_name' => (string)$row['pet_name'],
                'pet_species' => (string)$row['pet_species'],
                'vaccine_name' => (string)$row['vaccine_name'],
                'vaccination_date' => (string)$row['vaccination_date'],
                'next_due_date' => (string)$row['next_due_date'],
                'reminder_date' => $row['reminder_date'] ?: (string)$row['next_due_date'],
                'reminder_time' => $row['reminder_time'] ?: '09:00 AM',
                'batch_number' => $row['batch_number'],
                'clinic_name' => $row['clinic_name'],
                'notes' => $row['notes'],
                'notification_enabled' => isset($row['notification_enabled']) ? (bool)$row['notification_enabled'] : true,
                'days_until_due' => $daysUntil,
                'status' => (string)$annotated['status'],
                'reminder_status' => (string)$remStatus,
                'due_description' => (string)($annotated['due_description'] ?? ''),
            ];
        }
        return $items;
    }

    private function fetchEligibleVaccinations(PDO $pdo, int $userId, ?int $petId = null): array {
        return $this->fetchVaccinationsQuery($pdo, $userId, $petId, true);
    }

    private function formatMedicationRow(array $row): array {
        $statusRaw = trim((string)($row['status'] ?? ''));
        $isActiveBool = (bool)$row['is_active'];
        $status = $statusRaw !== '' ? $statusRaw : ($isActiveBool ? 'Active' : 'Completed');
        return [
            'id' => (int)$row['id'],
            'pet_id' => (int)$row['pet_id'],
            'user_id' => (int)$row['user_id'],
            'health_record_id' => $row['health_record_id'] !== null ? (int)$row['health_record_id'] : null,
            'pet_name' => (string)$row['pet_name'],
            'pet_species' => (string)$row['pet_species'],
            'medicine_name' => (string)$row['medicine_name'],
            'dosage' => (string)$row['dosage'],
            'frequency' => (string)$row['frequency'],
            'scheduled_time' => (string)$row['scheduled_time'],
            'additional_times' => $row['additional_times'] ?? null,
            'start_date' => (string)$row['start_date'],
            'end_date' => $row['end_date'],
            'notes' => $row['notes'],
            'status' => $status,
            'is_active' => $isActiveBool && strcasecmp($status, 'Active') === 0,
            'notification_enabled' => isset($row['notification_enabled']) ? (bool)$row['notification_enabled'] : true,
        ];
    }

    private function fetchMedicationsQuery(PDO $pdo, int $userId, ?int $petId = null, bool $onlyEligible = false): array {
        $sql = '
            SELECT
                m.id,
                m.pet_id,
                m.user_id,
                m.health_record_id,
                p.name AS pet_name,
                p.species AS pet_species,
                m.medicine_name,
                m.dosage,
                m.frequency,
                m.scheduled_time,
                m.additional_times,
                m.start_date,
                m.end_date,
                m.notes,
                m.status,
                m.is_active,
                m.notification_enabled
            FROM pet_medications m
            INNER JOIN pets p ON m.pet_id = p.id AND p.user_id = :pet_user_id
            WHERE m.user_id = :user_id
        ';
        if ($onlyEligible) {
            $sql .= ' AND m.is_active = 1 AND LOWER(COALESCE(m.status, "Active")) = "active" AND COALESCE(m.notification_enabled, 1) = 1';
        }
        $params = [':pet_user_id' => $userId, ':user_id' => $userId];
        if ($petId !== null && $petId > 0) {
            $sql .= ' AND m.pet_id = :pet_id';
            $params[':pet_id'] = $petId;
        }
        $sql .= ' ORDER BY CASE WHEN LOWER(COALESCE(m.status, "Active")) = "active" THEN 0 ELSE 1 END, m.scheduled_time ASC, m.id DESC';

        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        $today = date('Y-m-d');
        $items = [];
        foreach ($rows as $row) {
            if ($onlyEligible) {
                $endDate = trim((string)($row['end_date'] ?? ''));
                if ($endDate !== '' && strtotime($endDate) !== false && strtotime($endDate) < strtotime($today)) {
                    continue;
                }
            }
            $items[] = $this->formatMedicationRow($row);
        }
        return $items;
    }

    private function fetchEligibleMedications(PDO $pdo, int $userId, ?int $petId = null): array {
        return $this->fetchMedicationsQuery($pdo, $userId, $petId, true);
    }

    private function fetchEligibleAppointments(PDO $pdo, int $userId, ?int $petId = null): array {
        $items = [];

        // 1. Vet & clinic appointments (Scheduled only, never Cancelled/Completed)
        $sqlAppt = '
            SELECT
                a.id,
                a.pet_id,
                a.user_id,
                p.name AS pet_name,
                p.species AS pet_species,
                a.appointment_type,
                a.title,
                a.clinic_or_vet,
                a.clinic_address,
                a.appointment_date,
                a.appointment_time,
                a.status,
                a.notes,
                a.notification_enabled,
                a.remind_before_minutes
            FROM pet_appointments a
            INNER JOIN pets p ON a.pet_id = p.id AND p.user_id = :pet_user_id
            WHERE a.user_id = :user_id
              AND LOWER(a.status) = "scheduled"
              AND a.notification_enabled = 1
        ';
        $paramsAppt = [':pet_user_id' => $userId, ':user_id' => $userId];
        if ($petId !== null && $petId > 0) {
            $sqlAppt .= ' AND a.pet_id = :pet_id';
            $paramsAppt[':pet_id'] = $petId;
        }
        $sqlAppt .= ' ORDER BY a.appointment_date ASC, a.appointment_time ASC';

        $stmtA = $pdo->prepare($sqlAppt);
        $stmtA->execute($paramsAppt);
        foreach ($stmtA->fetchAll(PDO::FETCH_ASSOC) as $row) {
            $items[] = [
                'id' => (int)$row['id'],
                'source' => 'vet_appointment',
                'pet_id' => (int)$row['pet_id'],
                'user_id' => (int)$row['user_id'],
                'pet_name' => (string)$row['pet_name'],
                'pet_species' => (string)$row['pet_species'],
                'appointment_type' => (string)$row['appointment_type'],
                'title' => (string)$row['title'],
                'clinic_or_vet' => $row['clinic_or_vet'],
                'clinic_address' => $row['clinic_address'] ?? null,
                'appointment_date' => (string)$row['appointment_date'],
                'appointment_time' => (string)$row['appointment_time'],
                'status' => (string)$row['status'],
                'notes' => $row['notes'],
                'notification_enabled' => (bool)$row['notification_enabled'],
                'remind_before_minutes' => isset($row['remind_before_minutes']) ? (int)$row['remind_before_minutes'] : 60,
            ];
        }

        // 2. Grooming bookings (Scheduled only, never Cancelled/Completed)
        $sqlGroom = '
            SELECT
                g.id,
                g.pet_id,
                g.user_id,
                p.name AS pet_name,
                p.species AS pet_species,
                g.activity,
                g.reminder_date,
                g.reminder_time,
                g.status
            FROM grooming_reminders g
            INNER JOIN pets p ON g.pet_id = p.id AND p.user_id = :pet_user_id
            WHERE g.user_id = :user_id
              AND LOWER(g.status) = "scheduled"
              AND g.notification_enabled = 1
        ';
        $paramsGroom = [':pet_user_id' => $userId, ':user_id' => $userId];
        if ($petId !== null && $petId > 0) {
            $sqlGroom .= ' AND g.pet_id = :pet_id';
            $paramsGroom[':pet_id'] = $petId;
        }
        $sqlGroom .= ' ORDER BY g.reminder_date ASC, g.reminder_time ASC';

        $stmtG = $pdo->prepare($sqlGroom);
        $stmtG->execute($paramsGroom);
        foreach ($stmtG->fetchAll(PDO::FETCH_ASSOC) as $row) {
            $items[] = [
                'id' => (int)$row['id'],
                'source' => 'grooming',
                'pet_id' => (int)$row['pet_id'],
                'user_id' => (int)$row['user_id'],
                'pet_name' => (string)$row['pet_name'],
                'pet_species' => (string)$row['pet_species'],
                'appointment_type' => 'Grooming Appointment',
                'title' => (string)$row['activity'],
                'clinic_or_vet' => null,
                'appointment_date' => (string)$row['reminder_date'],
                'appointment_time' => (string)$row['reminder_time'],
                'status' => (string)$row['status'],
                'notes' => null,
            ];
        }

        return $items;
    }

    /**
     * GET /api/reminders/eligible/vaccinations
     */
    public function eligibleVaccinations(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $prefs = $this->getUserPrefs($pdo, $userId);
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;

        $items = $prefs['notif_vaccination'] ? $this->fetchEligibleVaccinations($pdo, $userId, $petId) : [];

        Response::success([
            'enabled' => $prefs['notif_vaccination'],
            'items' => $items,
        ]);
    }

    /**
     * GET /api/reminders/eligible/medications
     */
    public function eligibleMedications(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $prefs = $this->getUserPrefs($pdo, $userId);
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;

        $items = $prefs['notif_medication'] ? $this->fetchEligibleMedications($pdo, $userId, $petId) : [];

        Response::success([
            'enabled' => $prefs['notif_medication'],
            'items' => $items,
        ]);
    }

    /**
     * GET /api/reminders/eligible/appointments
     */
    public function eligibleAppointments(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $prefs = $this->getUserPrefs($pdo, $userId);
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;

        $items = $prefs['notif_appointments'] ? $this->fetchEligibleAppointments($pdo, $userId, $petId) : [];

        Response::success([
            'enabled' => $prefs['notif_appointments'],
            'items' => $items,
        ]);
    }

    /**
     * GET /api/reminders/eligible/all
     */
    public function eligibleAll(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $prefs = $this->getUserPrefs($pdo, $userId);

        Response::success([
            'user_id' => $userId,
            'preferences' => $prefs,
            'vaccinations' => $prefs['notif_vaccination'] ? $this->fetchEligibleVaccinations($pdo, $userId) : [],
            'medications' => $prefs['notif_medication'] ? $this->fetchEligibleMedications($pdo, $userId) : [],
            'appointments' => $prefs['notif_appointments'] ? $this->fetchEligibleAppointments($pdo, $userId) : [],
        ]);
    }

    // ------------------------------------------------------------------------
    // Multi-Pet Vaccination Reminders CRUD (/api/vaccinations)
    // ------------------------------------------------------------------------
    public function listVaccinations(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;
        if ($petId !== null && $petId > 0 && !$this->getOwnedPet($pdo, $userId, $petId)) {
            Response::notFound('Pet profile not found');
        }
        $items = $this->fetchVaccinationsQuery($pdo, $userId, $petId, false);
        Response::success($items);
    }

    public function storeVaccinationReminder(array $currentUser, array $input): void {
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : 0;
        if ($petId <= 0) {
            Response::error('Pet selection is required', 422);
        }
        (new PetHealthController())->addVaccination($currentUser, $petId, $input);
    }

    public function updateVaccinationReminder(array $currentUser, int $vaccineId, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $check = $pdo->prepare('SELECT pet_id FROM pet_vaccinations WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $vaccineId, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Vaccination record not found');
        }
        $targetPetId = !empty($input['pet_id']) ? (int)$input['pet_id'] : (int)$existing['pet_id'];
        if (!$this->getOwnedPet($pdo, $userId, $targetPetId)) {
            Response::notFound('Pet profile not found');
        }
        if ($targetPetId !== (int)$existing['pet_id']) {
            $move = $pdo->prepare('UPDATE pet_vaccinations SET pet_id = :new_pet WHERE id = :id AND user_id = :user_id');
            $move->execute([':new_pet' => $targetPetId, ':id' => $vaccineId, ':user_id' => $userId]);
        }
        (new PetHealthController())->updateVaccination($currentUser, $targetPetId, $vaccineId, $input);
    }

    public function deleteVaccinationReminder(array $currentUser, int $vaccineId): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $check = $pdo->prepare('SELECT pet_id FROM pet_vaccinations WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $vaccineId, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Vaccination record not found');
        }
        (new PetHealthController())->deleteVaccination($currentUser, (int)$existing['pet_id'], $vaccineId);
    }

    // ------------------------------------------------------------------------
    // Medication Schedules CRUD (/api/medications & /api/pets/{id}/medications)
    // ------------------------------------------------------------------------
    public function listAllMedications(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;
        if ($petId !== null && $petId > 0 && !$this->getOwnedPet($pdo, $userId, $petId)) {
            Response::notFound('Pet profile not found');
        }
        $items = $this->fetchMedicationsQuery($pdo, $userId, $petId, false);
        Response::success($items);
    }

    public function listMedications(array $currentUser, int $petId): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        if (!$this->getOwnedPet($pdo, $userId, $petId)) {
            Response::notFound('Pet profile not found');
        }
        $items = $this->fetchMedicationsQuery($pdo, $userId, $petId, false);
        Response::success($items);
    }

    public function storeMedication(array $currentUser, int $petId, array $input): void {
        $errors = Validator::validate($input, [
            'medicine_name' => 'required|max:150',
            'scheduled_time' => 'required|max:20',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed', 422, $errors);
        }

        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $pet = $this->getOwnedPet($pdo, $userId, $petId);
        if (!$pet) {
            Response::notFound('Pet profile not found');
        }

        $medicineName = trim((string)$input['medicine_name']);
        $dosage = !empty($input['dosage']) ? trim((string)$input['dosage']) : '1 dose';
        $frequency = !empty($input['frequency']) ? trim((string)$input['frequency']) : 'Once Daily';
        $scheduledTime = trim((string)$input['scheduled_time']);
        $additionalTimes = !empty($input['additional_times']) ? trim((string)$input['additional_times']) : null;
        $startDate = !empty($input['start_date']) ? trim((string)$input['start_date']) : date('Y-m-d');
        $endDate = !empty($input['end_date']) ? trim((string)$input['end_date']) : null;
        $notes = !empty($input['notes']) ? trim((string)$input['notes']) : null;
        $healthRecordId = !empty($input['health_record_id']) ? (int)$input['health_record_id'] : null;
        $status = !empty($input['status']) && strcasecmp(trim((string)$input['status']), 'Completed') === 0 ? 'Completed' : 'Active';
        $isActive = $status === 'Completed' ? 0 : (isset($input['is_active']) ? ((int)(bool)$input['is_active']) : 1);
        $notifEnabled = isset($input['notification_enabled']) ? ((int)(bool)$input['notification_enabled']) : 1;

        $stmt = $pdo->prepare('
            INSERT INTO pet_medications (
                pet_id, user_id, health_record_id, medicine_name, dosage, frequency, scheduled_time, additional_times, start_date, end_date, notes, status, is_active, notification_enabled, created_at, updated_at
            ) VALUES (
                :pet_id, :user_id, :health_record_id, :medicine_name, :dosage, :frequency, :scheduled_time, :additional_times, :start_date, :end_date, :notes, :status, :is_active, :notification_enabled, NOW(), NOW()
            )
        ');
        $stmt->execute([
            ':pet_id' => $petId,
            ':user_id' => $userId,
            ':health_record_id' => $healthRecordId,
            ':medicine_name' => $medicineName,
            ':dosage' => $dosage,
            ':frequency' => $frequency,
            ':scheduled_time' => $scheduledTime,
            ':additional_times' => $additionalTimes,
            ':start_date' => $startDate,
            ':end_date' => $endDate,
            ':notes' => $notes,
            ':status' => $status,
            ':is_active' => $isActive,
            ':notification_enabled' => $notifEnabled,
        ]);

        $newId = (int)$pdo->lastInsertId();
        $fetch = $pdo->prepare('SELECT m.*, p.name AS pet_name, p.species AS pet_species FROM pet_medications m INNER JOIN pets p ON m.pet_id = p.id WHERE m.id = :id LIMIT 1');
        $fetch->execute([':id' => $newId]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);

        Response::success($this->formatMedicationRow($row), 'Medication schedule saved successfully', 201);
    }

    public function updateMedication(array $currentUser, int $petId, int $medId, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $check = $pdo->prepare('SELECT * FROM pet_medications WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $medId, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Medication schedule not found');
        }

        $targetPetId = !empty($input['pet_id']) ? (int)$input['pet_id'] : ($petId > 0 ? $petId : (int)$existing['pet_id']);
        $pet = $this->getOwnedPet($pdo, $userId, $targetPetId);
        if (!$pet) {
            Response::notFound('Pet profile not found');
        }

        $medicineName = !empty($input['medicine_name']) ? trim((string)$input['medicine_name']) : (string)$existing['medicine_name'];
        $dosage = !empty($input['dosage']) ? trim((string)$input['dosage']) : (string)$existing['dosage'];
        $frequency = !empty($input['frequency']) ? trim((string)$input['frequency']) : (string)$existing['frequency'];
        $scheduledTime = !empty($input['scheduled_time']) ? trim((string)$input['scheduled_time']) : (string)$existing['scheduled_time'];
        $additionalTimes = array_key_exists('additional_times', $input) ? (!empty($input['additional_times']) ? trim((string)$input['additional_times']) : null) : ($existing['additional_times'] ?? null);
        $startDate = !empty($input['start_date']) ? trim((string)$input['start_date']) : (string)$existing['start_date'];
        $endDate = array_key_exists('end_date', $input) ? ($input['end_date'] ? trim((string)$input['end_date']) : null) : $existing['end_date'];
        $notes = array_key_exists('notes', $input) ? ($input['notes'] ? trim((string)$input['notes']) : null) : $existing['notes'];
        $status = !empty($input['status'])
            ? (strcasecmp(trim((string)$input['status']), 'Completed') === 0 ? 'Completed' : 'Active')
            : (string)($existing['status'] ?? ($existing['is_active'] ? 'Active' : 'Completed'));
        $isActive = $status === 'Completed' ? 0 : (isset($input['is_active']) ? ((int)(bool)$input['is_active']) : 1);
        $notifEnabled = isset($input['notification_enabled']) ? ((int)(bool)$input['notification_enabled']) : (int)($existing['notification_enabled'] ?? 1);

        $upd = $pdo->prepare('
            UPDATE pet_medications
            SET pet_id = :pet_id,
                medicine_name = :medicine_name,
                dosage = :dosage,
                frequency = :frequency,
                scheduled_time = :scheduled_time,
                additional_times = :additional_times,
                start_date = :start_date,
                end_date = :end_date,
                notes = :notes,
                status = :status,
                is_active = :is_active,
                notification_enabled = :notification_enabled,
                updated_at = NOW()
            WHERE id = :id AND user_id = :user_id
        ');
        $upd->execute([
            ':pet_id' => $targetPetId,
            ':medicine_name' => $medicineName,
            ':dosage' => $dosage,
            ':frequency' => $frequency,
            ':scheduled_time' => $scheduledTime,
            ':additional_times' => $additionalTimes,
            ':start_date' => $startDate,
            ':end_date' => $endDate,
            ':notes' => $notes,
            ':status' => $status,
            ':is_active' => $isActive,
            ':notification_enabled' => $notifEnabled,
            ':id' => $medId,
            ':user_id' => $userId,
        ]);

        $fetch = $pdo->prepare('SELECT m.*, p.name AS pet_name, p.species AS pet_species FROM pet_medications m INNER JOIN pets p ON m.pet_id = p.id WHERE m.id = :id LIMIT 1');
        $fetch->execute([':id' => $medId]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);

        Response::success($this->formatMedicationRow($row), 'Medication schedule updated successfully');
    }

    public function updateMedicationStatus(array $currentUser, int $medId, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $check = $pdo->prepare('SELECT * FROM pet_medications WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $medId, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Medication schedule not found');
        }

        $status = !empty($input['status']) && strcasecmp(trim((string)$input['status']), 'Active') === 0 ? 'Active' : 'Completed';
        $isActive = $status === 'Completed' ? 0 : 1;

        $upd = $pdo->prepare('UPDATE pet_medications SET status = :status, is_active = :is_active, updated_at = NOW() WHERE id = :id AND user_id = :user_id');
        $upd->execute([':status' => $status, ':is_active' => $isActive, ':id' => $medId, ':user_id' => $userId]);

        $fetch = $pdo->prepare('SELECT m.*, p.name AS pet_name, p.species AS pet_species FROM pet_medications m INNER JOIN pets p ON m.pet_id = p.id WHERE m.id = :id LIMIT 1');
        $fetch->execute([':id' => $medId]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);

        Response::success($this->formatMedicationRow($row), 'Medication status updated successfully');
    }

    public function deleteMedication(array $currentUser, int $petId, int $medId): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        if ($petId > 0 && !$this->getOwnedPet($pdo, $userId, $petId)) {
            Response::notFound('Pet profile not found');
        }

        if ($petId > 0) {
            $del = $pdo->prepare('DELETE FROM pet_medications WHERE id = :id AND pet_id = :pet_id AND user_id = :user_id');
            $del->execute([':id' => $medId, ':pet_id' => $petId, ':user_id' => $userId]);
        } else {
            $del = $pdo->prepare('DELETE FROM pet_medications WHERE id = :id AND user_id = :user_id');
            $del->execute([':id' => $medId, ':user_id' => $userId]);
        }
        if ($del->rowCount() === 0) {
            Response::notFound('Medication schedule not found');
        }

        Response::success(['id' => $medId], 'Medication schedule deleted successfully');
    }

    // ------------------------------------------------------------------------
    // Veterinary Appointments CRUD (/api/appointments)
    // ------------------------------------------------------------------------
    public function listAppointments(array $currentUser): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = isset($_GET['pet_id']) && is_numeric($_GET['pet_id']) ? (int)$_GET['pet_id'] : null;

        $sql = '
            SELECT a.*, p.name AS pet_name, p.species AS pet_species
            FROM pet_appointments a
            INNER JOIN pets p ON a.pet_id = p.id AND p.user_id = :pet_user_id
            WHERE a.user_id = :user_id
        ';
        $params = [':pet_user_id' => $userId, ':user_id' => $userId];
        if ($petId !== null && $petId > 0) {
            $sql .= ' AND a.pet_id = :pet_id';
            $params[':pet_id'] = $petId;
        }
        $sql .= ' ORDER BY a.appointment_date ASC, a.appointment_time ASC';

        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);
        foreach ($rows as &$r) {
            $r['id'] = (int)$r['id'];
            $r['pet_id'] = (int)$r['pet_id'];
            $r['user_id'] = (int)$r['user_id'];
            $r['clinic_address'] = $r['clinic_address'] ?? null;
            $r['notification_enabled'] = (bool)$r['notification_enabled'];
            $r['remind_before_minutes'] = isset($r['remind_before_minutes']) ? (int)$r['remind_before_minutes'] : 60;
        }
        Response::success($rows);
    }

    public function storeAppointment(array $currentUser, array $input): void {
        $errors = Validator::validate($input, [
            'title' => 'required|max:150',
            'appointment_date' => 'required|max:30',
            'appointment_time' => 'required|max:20',
        ]);
        if (!empty($errors)) {
            Response::error('Validation failed', 422, $errors);
        }

        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];
        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : 0;
        $pet = $petId > 0 ? $this->getOwnedPet($pdo, $userId, $petId) : null;
        if (!$pet) {
            Response::notFound('Pet profile not found');
        }

        $appointmentType = !empty($input['appointment_type']) ? trim((string)$input['appointment_type']) : 'Veterinary Appointment';
        $title = trim((string)$input['title']);
        $clinicOrVet = !empty($input['clinic_or_vet']) ? trim((string)$input['clinic_or_vet']) : null;
        $clinicAddress = !empty($input['clinic_address']) ? trim((string)$input['clinic_address']) : null;
        $appointmentDate = trim((string)$input['appointment_date']);
        $appointmentTime = trim((string)$input['appointment_time']);
        $status = !empty($input['status']) && in_array(ucfirst(trim((string)$input['status'])), ['Scheduled', 'Completed', 'Cancelled'], true)
            ? ucfirst(trim((string)$input['status']))
            : 'Scheduled';
        $notes = !empty($input['notes']) ? trim((string)$input['notes']) : null;
        $notifEnabled = isset($input['notification_enabled']) ? ((int)(bool)$input['notification_enabled']) : 1;
        $remindBeforeMinutes = isset($input['remind_before_minutes']) && is_numeric($input['remind_before_minutes'])
            ? max(0, (int)$input['remind_before_minutes'])
            : 60;

        $stmt = $pdo->prepare('
            INSERT INTO pet_appointments (
                pet_id, user_id, appointment_type, title, clinic_or_vet, clinic_address, appointment_date, appointment_time, status, notes, notification_enabled, remind_before_minutes, created_at, updated_at
            ) VALUES (
                :pet_id, :user_id, :appointment_type, :title, :clinic_or_vet, :clinic_address, :appointment_date, :appointment_time, :status, :notes, :notification_enabled, :remind_before_minutes, NOW(), NOW()
            )
        ');
        $stmt->execute([
            ':pet_id' => $petId,
            ':user_id' => $userId,
            ':appointment_type' => $appointmentType,
            ':title' => $title,
            ':clinic_or_vet' => $clinicOrVet,
            ':clinic_address' => $clinicAddress,
            ':appointment_date' => $appointmentDate,
            ':appointment_time' => $appointmentTime,
            ':status' => $status,
            ':notes' => $notes,
            ':notification_enabled' => $notifEnabled,
            ':remind_before_minutes' => $remindBeforeMinutes,
        ]);

        $newId = (int)$pdo->lastInsertId();
        $fetch = $pdo->prepare('SELECT * FROM pet_appointments WHERE id = :id LIMIT 1');
        $fetch->execute([':id' => $newId]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);
        $row['id'] = (int)$row['id'];
        $row['pet_id'] = (int)$row['pet_id'];
        $row['user_id'] = (int)$row['user_id'];
        $row['pet_name'] = (string)$pet['name'];
        $row['pet_species'] = (string)$pet['species'];
        $row['clinic_address'] = $row['clinic_address'] ?? null;
        $row['notification_enabled'] = (bool)$row['notification_enabled'];
        $row['remind_before_minutes'] = isset($row['remind_before_minutes']) ? (int)$row['remind_before_minutes'] : 60;

        Response::success($row, 'Appointment scheduled successfully', 201);
    }

    public function updateAppointment(array $currentUser, int $id, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $check = $pdo->prepare('SELECT * FROM pet_appointments WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $id, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Appointment not found');
        }

        $petId = !empty($input['pet_id']) ? (int)$input['pet_id'] : (int)$existing['pet_id'];
        $pet = $this->getOwnedPet($pdo, $userId, $petId);
        if (!$pet) {
            Response::notFound('Pet profile not found');
        }

        $appointmentType = !empty($input['appointment_type']) ? trim((string)$input['appointment_type']) : (string)$existing['appointment_type'];
        $title = !empty($input['title']) ? trim((string)$input['title']) : (string)$existing['title'];
        $clinicOrVet = array_key_exists('clinic_or_vet', $input) ? ($input['clinic_or_vet'] ? trim((string)$input['clinic_or_vet']) : null) : $existing['clinic_or_vet'];
        $clinicAddress = array_key_exists('clinic_address', $input) ? ($input['clinic_address'] ? trim((string)$input['clinic_address']) : null) : ($existing['clinic_address'] ?? null);
        $appointmentDate = !empty($input['appointment_date']) ? trim((string)$input['appointment_date']) : (string)$existing['appointment_date'];
        $appointmentTime = !empty($input['appointment_time']) ? trim((string)$input['appointment_time']) : (string)$existing['appointment_time'];
        $status = !empty($input['status']) && in_array(ucfirst(trim((string)$input['status'])), ['Scheduled', 'Completed', 'Cancelled'], true)
            ? ucfirst(trim((string)$input['status']))
            : (string)$existing['status'];
        $notes = array_key_exists('notes', $input) ? ($input['notes'] ? trim((string)$input['notes']) : null) : $existing['notes'];
        $notifEnabled = isset($input['notification_enabled']) ? ((int)(bool)$input['notification_enabled']) : (int)$existing['notification_enabled'];
        $remindBeforeMinutes = isset($input['remind_before_minutes']) && is_numeric($input['remind_before_minutes'])
            ? max(0, (int)$input['remind_before_minutes'])
            : (int)($existing['remind_before_minutes'] ?? 60);

        $upd = $pdo->prepare('
            UPDATE pet_appointments
            SET pet_id = :pet_id,
                appointment_type = :appointment_type,
                title = :title,
                clinic_or_vet = :clinic_or_vet,
                clinic_address = :clinic_address,
                appointment_date = :appointment_date,
                appointment_time = :appointment_time,
                status = :status,
                notes = :notes,
                notification_enabled = :notification_enabled,
                remind_before_minutes = :remind_before_minutes,
                updated_at = NOW()
            WHERE id = :id AND user_id = :user_id
        ');
        $upd->execute([
            ':pet_id' => $petId,
            ':appointment_type' => $appointmentType,
            ':title' => $title,
            ':clinic_or_vet' => $clinicOrVet,
            ':clinic_address' => $clinicAddress,
            ':appointment_date' => $appointmentDate,
            ':appointment_time' => $appointmentTime,
            ':status' => $status,
            ':notes' => $notes,
            ':notification_enabled' => $notifEnabled,
            ':remind_before_minutes' => $remindBeforeMinutes,
            ':id' => $id,
            ':user_id' => $userId,
        ]);

        $fetch = $pdo->prepare('SELECT * FROM pet_appointments WHERE id = :id LIMIT 1');
        $fetch->execute([':id' => $id]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);
        $row['id'] = (int)$row['id'];
        $row['pet_id'] = (int)$row['pet_id'];
        $row['user_id'] = (int)$row['user_id'];
        $row['pet_name'] = (string)$pet['name'];
        $row['pet_species'] = (string)$pet['species'];
        $row['clinic_address'] = $row['clinic_address'] ?? null;
        $row['notification_enabled'] = (bool)$row['notification_enabled'];
        $row['remind_before_minutes'] = isset($row['remind_before_minutes']) ? (int)$row['remind_before_minutes'] : 60;

        Response::success($row, 'Appointment updated successfully');
    }

    public function updateAppointmentStatus(array $currentUser, int $id, array $input): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $check = $pdo->prepare('SELECT id, pet_id FROM pet_appointments WHERE id = :id AND user_id = :user_id LIMIT 1');
        $check->execute([':id' => $id, ':user_id' => $userId]);
        $existing = $check->fetch(PDO::FETCH_ASSOC);
        if (!$existing) {
            Response::notFound('Appointment not found');
        }

        $status = !empty($input['status']) ? ucfirst(trim((string)$input['status'])) : 'Completed';
        if (!in_array($status, ['Scheduled', 'Completed', 'Cancelled'], true)) {
            Response::error('Invalid appointment status. Use Scheduled, Completed, or Cancelled.', 422);
        }

        $upd = $pdo->prepare('UPDATE pet_appointments SET status = :status, updated_at = NOW() WHERE id = :id AND user_id = :user_id');
        $upd->execute([':status' => $status, ':id' => $id, ':user_id' => $userId]);

        $fetch = $pdo->prepare('SELECT * FROM pet_appointments WHERE id = :id LIMIT 1');
        $fetch->execute([':id' => $id]);
        $row = $fetch->fetch(PDO::FETCH_ASSOC);
        $row['id'] = (int)$row['id'];
        $row['pet_id'] = (int)$row['pet_id'];
        $row['user_id'] = (int)$row['user_id'];
        $row['notification_enabled'] = (bool)$row['notification_enabled'];

        Response::success($row, 'Appointment status updated successfully');
    }

    public function deleteAppointment(array $currentUser, int $id): void {
        $pdo = Database::getConnection();
        $userId = (int)$currentUser['id'];

        $del = $pdo->prepare('DELETE FROM pet_appointments WHERE id = :id AND user_id = :user_id');
        $del->execute([':id' => $id, ':user_id' => $userId]);
        if ($del->rowCount() === 0) {
            Response::notFound('Appointment not found');
        }

        Response::success(['id' => $id], 'Appointment deleted successfully');
    }
}
