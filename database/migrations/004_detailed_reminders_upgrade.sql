-- ========================================================
-- Pet Care Database Migration 004: Detailed Reminders Upgrade
-- Adds reminder date/time/toggle to pet_vaccinations,
-- multi-time/status/toggle to pet_medications,
-- clinic_address and remind_before_minutes to pet_appointments
-- ========================================================

USE `pet_care_db`;

-- 1. Pet Vaccinations: add reminder_date, reminder_time, notification_enabled
ALTER TABLE `pet_vaccinations`
    ADD COLUMN IF NOT EXISTS `reminder_date` VARCHAR(30) NULL DEFAULT NULL AFTER `next_due_date`,
    ADD COLUMN IF NOT EXISTS `reminder_time` VARCHAR(20) NULL DEFAULT '09:00 AM' AFTER `reminder_date`,
    ADD COLUMN IF NOT EXISTS `notification_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `notes`;

-- 2. Pet Medications: add additional_times (for Twice Daily / Custom), status, notification_enabled
ALTER TABLE `pet_medications`
    ADD COLUMN IF NOT EXISTS `additional_times` TEXT NULL DEFAULT NULL AFTER `scheduled_time`,
    ADD COLUMN IF NOT EXISTS `status` VARCHAR(20) NOT NULL DEFAULT 'Active' AFTER `notes`,
    ADD COLUMN IF NOT EXISTS `notification_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `is_active`;

-- 3. Pet Appointments: add clinic_address and remind_before_minutes
ALTER TABLE `pet_appointments`
    ADD COLUMN IF NOT EXISTS `clinic_address` VARCHAR(255) NULL DEFAULT NULL AFTER `clinic_or_vet`,
    ADD COLUMN IF NOT EXISTS `remind_before_minutes` INT NOT NULL DEFAULT 60 AFTER `notification_enabled`;
