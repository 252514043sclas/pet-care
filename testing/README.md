# PetCare Complete Software Testing, Security & Performance Framework

This directory houses an isolated, production-grade testing framework for the **PetCare** ecosystem, shared across the **Android Mobile App** (`app/`), **React + TypeScript Web App** (`web-app/`), **PHP REST API** (`backend/`), and **MySQL** database (`database/schema.sql`).

## 1. Architecture Overview

| Layer | Technology | Test Stack in `testing/` |
|---|---|---|
| Mobile App | Kotlin + Jetpack Compose (`minSdk 24`, `targetSdk 35`, Retrofit) | Gradle JUnit (`testDebugUnitTest`), Static Manifest/Artifact Audit, Retrofit API Contract Suite, Appium + WebdriverIO UiAutomator2 (`mobile/`) |
| Website | React 19 + TypeScript + Vite 8 + Tailwind CSS + Axios | Playwright (`chrome`/`msedge`/`chromium`), Page Object Model, Viewport/A11y/Console Audit (`website/`) |
| Backend Security | PHP 8.2 + PDO (`pet_care_db`) + Web Push VAPID | Custom Node SAST (`static-security-audit.mjs`), Safe DAST (`dynamic-api-security.mjs`), OWASP ZAP & Semgrep & MobSF configs (`security/`) |
| Performance | XAMPP Apache + MySQL + Vite SPA | Controlled `autocannon` HTTP runner (`run-performance-tests.mjs`), k6 script (`k6-petcare-load.js`), JMeter `.jmx` (`performance/`) |
| Test Management | Excel `.xlsx` (`exceljs`) | `Complete_Software_Testing_Suite.xlsx` — **1,200 unique cases** (300 × 4 + formula-driven Summary Dashboard) |

## 2. Directory Structure

```text
testing/
├── package.json
├── .env.example
├── README.md
├── mobile/          # Appium capabilities, Android Screen POMs, Gradle + API sync runner
├── website/         # Playwright config, Web Page Objects, E2E + responsive specs
├── security/        # SAST & safe DAST scanners, OWASP ZAP / Semgrep / MobSF configs
├── performance/     # Controlled VU load profiles, Autocannon runner, k6 & JMeter scripts
├── reporters/       # Unified HTML, JSON, JUnit XML & CSV report builder
├── test-data/       # Ephemeral non-destructive account fixtures & catalog references
├── test-cases/      # Complete_Software_Testing_Suite.xlsx + generator & uniqueness validator
└── documentation/   # Architecture notes, execution runbook, discovered observations
```

## 3. Prerequisites & Setup

- **Node.js** `>= 20` and **npm**
- **PHP** `>= 8.2` + **MySQL / MariaDB** (for local API/DB tests)
- **Java JDK 11+** & **Android SDK** (for `gradlew` mobile unit/build checks)
- **Optional Tools**:
  - `npx appium` + Android Emulator/Device for full mobile UI E2E
  - Chrome, Microsoft Edge, or `npx playwright install chromium`
  - `k6`, Apache JMeter, OWASP ZAP Docker image, Semgrep

Install isolated testing dependencies:

```powershell
cd testing
copy .env.example .env
npm install
```

> **Note:** Never commit `testing/.env` or `testing/node_modules/`. Test accounts created during automated runs use ephemeral randomized `qa_*@petcare.test.local` emails and are deleted automatically in `finally` blocks.

## 4. Running Tests

### Website Automated Tests (Playwright)
Ensure Vite (`npm run dev` on port `5173`) and local XAMPP Apache + MySQL are running:

```powershell
cd testing
npm run test:web
```

### Mobile Application Tests (Gradle + Contract + Optional Appium)
```powershell
cd testing
npm run test:mobile
# To include interactive Appium UI tests against a running Appium server + emulator:
$env:PETCARE_RUN_APPIUM="true"
npm run test:mobile
```

### Security & Vulnerability Suite (SAST + Safe DAST)
```powershell
cd testing
npm run test:security
```

### Load & Performance Suite (Controlled VUs)
```powershell
cd testing
npm run test:performance
```

### Regenerate & Validate the 1,200-Case Excel Workbook
```powershell
cd testing
npm run generate:excel
```

## 5. Reports & Interpretation

Each runner writes four synchronized artifacts into its own `reports/` folder:
- `*-report.html` — Human-readable visual summary, pass %, metrics, findings, and errors
- `*-report.json` — Machine-readable summary + security/performance telemetry
- `*-junit.xml` — CI-compatible JUnit results (`Executed`, `Failed`, `Skipped/Blocked`)
- `*-results.csv` — Spreadsheet export for audit ingestion

UI failures automatically attach screenshots under `website/reports/artifacts/` or `mobile/reports/screenshots/`.

## 6. GitHub Actions Integration

Workflows live cleanly in `.github/workflows/`:
1. `mobile-tests.yml` — Android Gradle build, JVM unit tests, manifest/contract static verification (`push`/`pull_request` + `workflow_dispatch`)
2. `website-tests.yml` — React TypeScript build, `oxlint`, Playwright E2E with MySQL + PHP built-in server + Vite (`push`/`pull_request` + `workflow_dispatch`)
3. `security-tests.yml` — Fast SAST + `npm audit` on `push`/`PR`; full safe DAST + ZAP/Semgrep scanning on `workflow_dispatch`
4. `performance-tests.yml` — Manual `workflow_dispatch` controlled VU load benchmarks with artifact uploads & job summaries

## 7. Known Limitations

- **Appium & Physical Device Notification Timing**: Interactive Android UI automation requires a live Android emulator/device and running Appium 2 server; headless CI executes Gradle unit tests, APK builds, and manifest/API contract verification unless self-hosted emulator runners are used.
- **Background AI Inference (`Ollama qwen3-vl:2b`)**: Heavy multimodal AI streaming tests depend on local Ollama availability (`check_system.py` / port `11434`).
- **Rate Limits & High-Concurrency Stress**: `run-performance-tests.mjs` intentionally caps local concurrency (`<= 10–15 VUs`) to prevent exhausting single-node XAMPP worker pools; run `k6-petcare-load.js` on isolated staging hardware for 30+ VU stress profiling.
