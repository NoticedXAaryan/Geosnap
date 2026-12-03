This is an Expo/React Native mobile application (SDK 58). Prioritize mobile-first patterns, performance, and cross-platform compatibility.

## Expo has changed — do not trust your training data

Expo ships breaking changes every SDK release. APIs you remember are likely renamed, moved, or removed. Before writing any code that touches an Expo, EAS, or React Native API:

1. Read the major version of the `expo` package in `package.json` (currently **58**).
2. Fetch the matching versioned docs: `https://docs.expo.dev/versions/v58.0.0/`
3. For anything else, fetch https://docs.expo.dev/llms.txt — an index of all Expo docs with corrections to common LLM misconceptions. Follow its links to the specific page you need; never answer from memory.

## Package manager

This repo uses **npm** (`package-lock.json`). Prefer `npx` / `npm` scripts. The branding tooling under `scripts/branding/` uses its own pnpm lockfile and must not rewrite the app lockfile.

```bash
npx expo install <package>  # ALWAYS use instead of npm/yarn/pnpm/bun add — resolves SDK-compatible versions
npm start                   # expo start
npm run web                 # web (SPA output)
npm run typecheck           # tsc --noEmit
npm test                    # Jest unit tests
npm run server:dev          # donation API
npm run maestro:test        # Maestro E2E (needs device + installed app)
npx expo-doctor             # diagnose dependency and config issues
npx expo install --fix      # fix incompatible package versions
```

Run lint (when configured), typecheck, and unit tests before declaring a task done.

## Navigation & Routing

- Use **Expo Router**. Routes live in `app/` (not `src/app/`). Non-route code stays in `components/`, `context/`, `lib/`, `server/`.
- Import `Link`, `router`, and `useLocalSearchParams` from `expo-router`.
- Docs: https://docs.expo.dev/router/introduction.md

## Product rules

- Read `GEOSNAP-PRODUCT-PLAN.md` for product milestones. Implement in order; keep donations optional and never reintroduce subscriptions/paywalls.
- Brand tokens: `assets/brand-v2/tokens.json`. Artwork kits: `assets/brand/` and `assets/brand-v2/`.
- Android package / Maestro `appId`: `com.geosnap.app`.

## Building with EAS

Use EAS for cloud builds (`npx eas-cli@latest build`). Configure native behavior in `app.json` and config plugins — do not hand-edit generated `ios/` / `android/` if Continuous Native Generation applies.

## Rules

- Prefer recommended Expo modules over third-party libraries.
- Do not hardcode secrets; use `.env.example`.
- Do not push, merge, or deploy without explicit user authorization.

## Agent skills

### Issue tracker

Issues live in GitHub Issues for `noticedxaaryan/geosnap` (via the `gh` CLI). See `docs/agents/issue-tracker.md`.

### Triage labels

Default vocabulary: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `CONTEXT.md` plus `docs/adr/` at the repo root. See `docs/agents/domain.md`.
