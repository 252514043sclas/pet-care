# PetCare AI — Web Application (`web-app`)

React + Vite + TypeScript web frontend for the **PetCare** companion application, connected directly to the existing PHP REST API (`http://localhost/petcare/public/api`), shared MySQL database (`pet_care_db`), and local multimodal Ollama engine (`qwen3-vl:2b`).

---

## 1. Project Overview

The web application brings every feature of the native Android PetCare application to desktop, tablet, and mobile browsers with zero modifications to the existing Android app (`app/`), PHP backend (`backend/`), or database schema (`database/`). Existing Android user accounts log directly into the web app and share live pet profiles, feeding plans, health scores, medical records, reminders, and AI conversation threads.

---

## 2. Technology Stack

| Layer | Technology |
| :--- | :--- |
| Frontend Framework | React `^19.3.1`, TypeScript `~7.0.2` |
| Build & Dev Server | Vite `^8.4.0` (`@vitejs/plugin-react`) |
| Styling & Icons | Tailwind CSS v4 (`@tailwindcss/vite`), Lucide React `^1.87.0` |
| Routing & State | React Router DOM `^7.18.7`, Context API (`AuthContext`, `PetContext`, `ThemeContext`) |
| Networking | Axios `^1.22.0` + Fetch ReadableStream SSE client (`chatService.ts`) |
| Linter / Type Check | `tsc -b` + `oxlint` `^1.94.0` |
| Backend & DB (Shared) | PHP 8+ REST API (`backend/`), MySQL `pet_care_db` (XAMPP Apache + MySQL) |
| AI / SLM Engine | Local Ollama `qwen3-vl:2b` (English + bilingual Tamil support, image & video storyboard vision triage, trusted veterinary search) |

---

## 3. System Architecture

```text
React + Vite SPA (localhost:5173)
  ├── /api/*  ──▶ Vite Dev Proxy ──▶ XAMPP Apache (http://localhost/petcare/public/api/*)
  └── /uploads/* ──────────────────▶ XAMPP Apache (http://localhost/petcare/public/uploads/*)
                                          │
                                          ├──▶ MySQL (pet_care_db)
                                          └──▶ Ollama Local Runtime (qwen3-vl:2b)
```

---

## 4. Folder Structure

```text
web-app/
├── .env.example
├── index.html
├── package.json
├── vite.config.ts
└── src/
    ├── components/ui/     # Badge, Button, Card, StatCard, DataTable, Dialog, Input, Skeleton, Toast
    ├── hooks/             # useDashboardData, useDebounce
    ├── layouts/           # AppShell (responsive sidebar + header + mobile tabs), AuthLayout
    ├── pages/             # Welcome, Login, SignUp, Home, AddPet, PetProfile, Health,
    │                      # Diet, SafeFoods, WeightTracker, GroomingCare,
    │                      # Vaccinations, Medications, Appointments, AIChat, Settings
    ├── routes/            # AppRouter (React.lazy code splitting + ProtectedRoute), navConfig
    ├── services/          # apiClient, authService, petService, dashboardService, dietService,
    │                      # healthService, groomingService, reminderService, chatService,
    │                      # preferenceService, supportService
    ├── store/             # AuthContext, PetContext, ThemeContext, storageKeys
    ├── types/             # api.ts domain interfaces
    └── utils/             # env.ts, media.ts (asset URL + resize), videoFrames.ts (2x2 canvas extractor)
```

---

## 5. Android vs. Web Feature Parity

| Android Feature | Web Route | Implementation Notes |
| :--- | :--- | :--- |
| Welcome Onboarding | `/welcome` | Responsive split layout highlighting core capabilities |
| Auth & Password Reset | `/login`, `/signup` | Bearer token login, registration, forgot-password flow |
| Pet Onboarding & Switcher | `/pets/new`, `/profile` | Species wizard, microchip/breed edit, photo upload, switch & delete |
| Dynamic Home Dashboard | `/` | 12 live modules from `/dashboard`, score, meals, reminders, quick actions |
| Health Score & Records | `/health` | Dynamic scoring breakdown, medical records CRUD, conditions & saved snapshots |
| Diet, Calories & Meals | `/diet` | Daily calorie goal progress bar, feeding schedule + alerts, food analyzer + log |
| Safe vs. Toxic Library | `/diet/foods` | Debounced search + safe/toxic filter pills per species |
| Weight Tracker | `/diet/weight` | SVG weight trend chart, target weight goal, weight history CRUD |
| Grooming & Daily Care | `/care` | Grooming schedule CRUD + completion filter, daily task checklist, care guides |
| Reminders Hub | `/reminders/*` | Multi-pet Vaccination status alerts, Medications CRUD/toggle, Appointments CRUD |
| Multimodal AI Care Assistant | `/ai-chat` | Conversation sidebar, SSE text streaming, photo triage card, 4-frame video storyboard extraction, Meal Planner AI, Vet Web Search, English & தமிழ் |
| Settings & Support | `/settings` | Account profile/avatar, password modal, persisted notifications/theme/font scale, FAQs, Privacy Policy, Report a Problem |

---

## 6. AI / SLM (`qwen3-vl:2b`), Vision & Bilingual Features

- **Streaming Consultation (`/api/chat/stream`)**: Incremental SSE deltas rendered in real time with automatic English and Tamil (`தமிழ்`) language detection plus verified veterinary source pills.
- **Image Vision Triage (`/api/chat/image/stream`)**: Browser-resized JPEG uploads inspected by `qwen3-vl:2b`, rendering structured clinical triage cards (`pet_type`, `observations`, `possible_conditions`, `severity`, `confidence`, `recommended_care`, `vet_recommendation`).
- **Video Keyframe Storyboard (`/api/chat/video/stream`)**: Videos up to 50 MB are decoded client-side via offscreen `<video>` and `<canvas>` in [videoFrames.ts](file:///c:/Users/SCAD%20LAB/AndroidStudioProjects/PetCare/web-app/src/utils/videoFrames.ts) into a timestamped `768x576` 2x2 JPEG storyboard matching the backend prompt specification.
- **Meal Planner AI (`/api/nutrition`) & Standalone Vet Search (`/api/search`)**: Dedicated mode tabs inside `/ai-chat`.

---

## 7. Installation & Running Locally

### Prerequisites
- Node.js & npm
- XAMPP Apache (`http://localhost/petcare/public`) & MySQL (`pet_care_db`) running
- Ollama running locally with `qwen3-vl:2b` pulled (`ollama run qwen3-vl:2b`)

### Commands
```bash
cd web-app
npm install
npm run dev       # Starts Vite dev server at http://localhost:5173
```

### Environment Variables
See `.env.example`:
- `VITE_API_BASE_URL=/api` (proxied in `vite.config.ts` to `http://localhost/petcare/public`)
- `VITE_ASSET_BASE_URL=` (empty uses Vite `/uploads` proxy to Apache `http://localhost/petcare/public`)

### Production Build & Lint
```bash
npm run build     # Runs tsc -b && vite build -> dist/
npm run lint      # Runs oxlint across src/
```

---

## 8. Verification Summary

- **TypeScript & Production Bundle (`npm run build`)**: Passed (`tsc -b && vite build` transformed 2326 modules with exit code `0`, generating lazy-loaded per-route JS chunks).
- **Linter (`npm run lint`)**: Passed (`oxlint` across 58 files: `0` errors).
- **Live End-to-End Integration Check**: Verified `17/17` live workflows through `http://localhost:5173/api` against Apache, MySQL (`pet_care_db`), and Ollama (`qwen3-vl:2b`), covering health-check, auth register/login/logout, pet CRUD, dashboard, weight CRUD + target weight, diet calories/food analyzer/schedule/meals/safe-toxic foods, health score/records/conditions/saved reports, grooming/daily care/guides, multi-pet vaccinations/medications/appointments/eligible reminders, preferences & support report, web search, and both English & Tamil SSE AI chat with conversation deletion.
- **Untouched Shared Systems**: `git status --short app backend database` confirmed zero edits outside `web-app/`.

---

## 9. Known Limitations

- Push/alarm reminders on web appear via in-app notification counts (`AppShell` Bell badge synced with `/api/reminders/eligible/all`) rather than Android OS alarm wakeups.
- Browser-side video frame extraction supports HTML5-decodable formats (`MP4`, `WebM`, `MOV`, `MKV`, max `50 MB`).
