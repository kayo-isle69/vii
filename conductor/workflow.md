# Project Workflow: vii

## Guiding Principles

1. **The Plan is the Source of Truth:** All work is tracked in the active track's `plan.md`.
2. **The Tech Stack is Deliberate:** Any tech stack change is recorded in `conductor/tech-stack.md` before implementation.
3. **Ponytail Lean Engineering:** Write the smallest complete, readable implementation that fulfills every requirement — no speculative abstractions, no bloat, fast on low-end Android TVs.
4. **Live Docs First (Context7):** Verify AndroidX Compose, Compose for TV, Media3, Ktor, Room, and Hono APIs against Context7 before writing code.
5. **Security by Default (Sharp Edges + CodeRabbit):** Validate all trust boundaries (URL schemes, embedded/cloud proxy SSRF guards, pairing tokens, PIN hashing, zero secrets in repo or frontend).
6. **Test-Driven & Verifiable:** Write unit tests for all non-trivial domain, parser, failover, security, and cloud logic; run local tests (`vitest` / JVM tests) where toolchain permits and validate Android builds via GitHub Actions CI.
7. **Non-Interactive & CI-Aware:** Use `CI=true` for test runners and automated tools.

## Task Workflow

1. **Select Task:** Pick the next pending `[ ]` task from `plan.md`.
2. **Mark In Progress:** Change `[ ]` to `[~]` in `plan.md`.
3. **Write Tests First (Red Phase):** Define expected behavior and edge cases in unit tests (especially parsers, failover ranking, proxy SSRF guards, subtitle parser, cross-ID mapper, Hono routes).
4. **Implement (Green Phase):** Write the leanest clean code to satisfy tests and specification requirements.
5. **Security & Style Check:** Verify against `conductor/code_styleguides/`, `conductor/product-guidelines.md`, and Sharp Edges checklist.
6. **Commit Code Changes:** Use Conventional Commits (`feat(scope): ...`, `fix(scope): ...`, `test(scope): ...`, `docs(scope): ...`).
7. **Attach Git Note Summary:** Record task summary, modified files, and rationale via `git notes add -m "..." <commit_hash>`.
8. **Update Plan:** Mark `[x]` with the 7-char commit SHA and commit the plan update.

## Phase Completion & Checkpointing Protocol

At the end of each Phase in `plan.md`:
1. Verify every newly introduced non-trivial logic module has corresponding tests.
2. Run all locally executable automated tests (`CI=true npm test` for `cloud/` & `web/`, plus static Kotlin/XML/Gradle sanity checks locally and GitHub Actions CI workflow validation for `app/`).
3. Run a **CodeRabbit / Sharp Edges** security & quality review pass on the phase diff.
4. Present an actionable verification summary to the user and attach a verification report via `git notes` on the last functional commit.
5. Record `[checkpoint: <sha>]` in `plan.md` and commit.

## Development Commands

### Optional Cloud & Provider SDK (`cloud/`)
```bash
cd cloud && npm install
CI=true npm test
npm run typecheck
```

### Android App (`app/`) — CI & Local SDK Environments
```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

### Showcase Landing Page (`web/` — Phase 5)
```bash
cd web && npm install
npm run build
CI=true npm test
```

## Quality Gates

Before marking any task complete:
- [ ] Meets all functional & design-token requirements (`#16131F`, `#4A3F4B`, `#F0D9E4`, `#C1A0AC`, `#806C79`, Fraunces + Manrope, 8dp grid)
- [ ] No hardcoded secrets, API keys, or piracy scrapers
- [ ] Trust boundaries validated (proxy loopback-only / SSRF guard, URL validation, safe header filtering)
- [ ] Unit tests written and passing (or CI-verified for Android targets)
- [ ] Zero unused code or over-engineered wrappers (Ponytail check)
- [ ] Clean commit + Git note attached + `plan.md` updated
