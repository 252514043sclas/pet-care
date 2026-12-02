-- ========================================================
-- Pet Care Database Migration 003: Dynamic Reminder Settings
-- Adds reminder_preferences (user/pet/category), pet_medications, and pet_appointments
-- ========================================================

USE `pet_care_db`;

-- 1. Granular Account & Pet Reminder Preferences
CREATE TABLE IF NOT EXISTS `reminder_preferences` (
    `id` INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `user_id` INT UNSIGNED NOT NULL,
    `pet_id` INT UNSIGNED NULL DEFAULT NULL,
    `category` VARCHAR(40) NOT NULL, -- 'vaccination', 'medication', 'appointments'
    `is_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (`user_id`) REFERENCES `users`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`pet_id`) REFERENCES `pets`(`id`) ON DELETE CASCADE,
    INDEX `idx_rem_pref_user_cat` (`user_id`, `category`, `pet_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Pet Medication Schedules (Daily / Scheduled Prescription Alerts)
CREATE TABLE IF NOT EXISTS `pet_medications` (
    `id` INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `pet_id` INT UNSIGNED NOT NULL,
    `user_id` INT UNSIGNED NOT NULL,
    `health_record_id` INT UNSIGNED NULL DEFAULT NULL,
    `medicine_name` VARCHAR(150) NOT NULL,
    `dosage` VARCHAR(100) NOT NULL DEFAULT '1 dose',
    `frequency` VARCHAR(50) NOT NULL DEFAULT 'Daily', -- 'Daily', 'Once'
    `scheduled_time` VARCHAR(20) NOT NULL DEFAULT '09:00 AM',
    `start_date` VARCHAR(30) NOT NULL,
    `end_date` VARCHAR(30) NULL DEFAULT NULL,
    `notes` TEXT NULL,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (`pet_id`) REFERENCES `pets`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`user_id`) REFERENCES `users`(`id`) ON DELETE CASCADE,
    INDEX `idx_medications_user_pet` (`user_id`, `pet_id`),
    INDEX `idx_medications_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Pet Veterinary & Clinic Appointments
CREATE TABLE IF NOT EXISTS `pet_appointments` (
    `id` INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `pet_id` INT UNSIGNED NOT NULL,
    `user_id` INT UNSIGNED NOT NULL,
    `appointment_type` VARCHAR(80) NOT NULL DEFAULT 'Veterinary Appointment',
    `title` VARCHAR(150) NOT NULL,
    `clinic_or_vet` VARCHAR(150) NULL DEFAULT NULL,
    `appointment_date` VARCHAR(30) NOT NULL,
    `appointment_time` VARCHAR(20) NOT NULL,
    `status` VARCHAR(20) NOT NULL DEFAULT 'Scheduled', -- 'Scheduled', 'Completed', 'Cancelled'
    `notes` TEXT NULL,
    `notification_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (`pet_id`) REFERENCES `pets`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`user_id`) REFERENCES `users`(`id`) ON DELETE CASCADE,
    INDEX `idx_appointments_user_pet` (`user_id`, `pet_id`),
    INDEX `idx_appointments_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
