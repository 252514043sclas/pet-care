# Detected PetCare Architecture & QA Mapping

## 1. Repository & Application Layers
- **Git Remotes Inspected**:
  - Local repo remote `origin`: `https://github.com/252514043sclas/pet-care.git` (branch `main`)
  - Secondary web repo URL referenced: `https://github.com/252514043sclas/petcareweb.git`
- **Android Application (`app/`)**:
  - Language/UI: Kotlin + Jetpack Compose (`compileSdk 35`, `minSdk 24`, `targetSdk 35`), MVVM (`PetViewModel`, `AIChatViewModel`), Retrofit 2 + OkHttp + Gson (`PetCareApiService`, `PetCareRepository`), local caching (`SessionManager`, `GroomingCacheStore`, `WeightMealCacheStore`, `CategoryReminderCacheStore`), exact notification scheduling (`AlarmManager` + `GroomingReminderReceiver`, `CategoryReminderReceiver`, `MealReminderReceiver`, `MealBootReceiver`).
  - 25 Activities covering onboarding carousel, auth, multi-pet onboarding/profile, 5-tab Home dashboard, diet/meals/safe-foods/weight tracker, grooming/care/guides, vaccinations/medications/appointments, health score/conditions, AI multimodal chat, and settings.
- **Website Application (`web-app/`)**:
  - React 19 + TypeScript + Vite 8 + Tailwind CSS v4 + Axios + React Router v7 (`lazy` code-split routes) + Lucide icons.
  - Providers: `AuthProvider`, `PetProvider`, `ThemeProvider`, `ToastProvider`, `GroomingNotificationSync`, Service Worker (`public/sw.js`) for VAPID Web Push + in-app fallback.
  - 16 routed pages mirroring Android modules.
- **PHP Backend (`backend/`) & MySQL (`pet_care_db`)**:
  - REST router (`backend/public/index.php`) dispatching 14 Controllers (`Auth`, `Pet`, `Dashboard`, `Diet`, `Health`, `PetHealth`, `Grooming`, `Reminder`, `ReminderNotification`, `VaccinationReminder`, `Preference`, `Push`, `Chat`, `Support`).
  - Authentication via cryptographically random Bearer tokens hashed (`SHA-256`) in `user_tokens`, `CorsMiddleware`, PDO prepared statements, and Web Push VAPID dispatching (`backend/cron/dispatch_grooming_push.php`).
  - No separate RBAC role hierarchy exists (`pet_care_db` authenticates standard pet-owner user accounts, isolated per `user_id`).
