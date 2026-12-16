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
