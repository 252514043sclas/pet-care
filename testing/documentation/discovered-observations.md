# Observations Discovered During Inspection & Automated Audits

No application source code was silently modified while building `testing/`. The following real architectural and security observations were identified with exact codebase evidence:

1. **[Low Severity] Wildcard CORS Policy on PHP REST API**
   - **Evidence**: `backend/src/Middleware/CorsMiddleware.php` line 9 sets `header('Access-Control-Allow-Origin: *')`.
   - **Recommendation**: Restrict `Access-Control-Allow-Origin` via an environment allowlist of trusted production frontend origins.

2. **[Medium Severity] Cleartext HTTP Permitted on Android Debug/Default Manifest**
   - **Evidence**: `app/src/main/AndroidManifest.xml` line 27 sets `android:usesCleartextTraffic="true"` alongside `networkSecurityConfig` to support local emulator/LAN XAMPP HTTP endpoints (`10.0.2.2` / LAN IP).
   - **Recommendation**: Disable `usesCleartextTraffic` on release flavors and enforce TLS (`https://`) in production deployment.

3. **[Low Severity] Recommended Browser Hardening Headers Not Set Globally on PHP API Responses**
   - **Evidence**: Dynamic GET `/api/health-check` checks revealed `X-Content-Type-Options` and `X-Frame-Options` headers were not emitted by default PHP responses.
   - **Recommendation**: Configure Apache `.htaccess` or PHP middleware to emit `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`.

4. **[Low Severity] Exported Components & Auto-Backup Review in AndroidManifest.xml**
   - **Evidence**: `HomeDashboardActivity`, `AIChatActivity`, and `MealBootReceiver` declare `android:exported="true"`, and `android:allowBackup="true"` is enabled cleanly with `data_extraction_rules.xml`.
   - **Recommendation**: Ensure auth shared preferences (`SessionManager`) are excluded inside `data_extraction_rules.xml` and `backup_rules.xml` and verify `exported="true"` activities require session verification cleanly.

5. **[Informational] Dual GitHub Remotes Mentioned (`pet-care` & `petcareweb`)**
   - **Evidence**: Local git workspace `PetCare` is linked to `origin` = `https://github.com/252514043sclas/pet-care.git`, while `web-app/` is tracked inside the same repository (not as a nested git repository).

6. **[High Severity — Strict SQL Mode Defect] `POST /api/pets` Fails Under MySQL 8 Strict Mode When `health_score` Is Omitted**
   - **Evidence**: `database/schema.sql` line 73 defines `pets.health_score INT NOT NULL DEFAULT 95`, whereas `PetController::store()` explicitly binds `':health_score' => isset($input['health_score']) ? (int)$input['health_score'] : null`. On strict MySQL 8 (`STRICT_TRANS_TABLES`), omitting `health_score` triggers HTTP `500` (`SQLSTATE[23000]: 1048 Column 'health_score' cannot be null`).
   - **Recommendation**: Default `':health_score'` in `PetController::store()` to `95` (or omit when unset so MySQL uses `DEFAULT 95`), or alter `pets.health_score` to allow `NULL` or apply `DEFAULT 95`.

