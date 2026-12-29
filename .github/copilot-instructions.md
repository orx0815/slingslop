# GitHub Copilot Agent Instructions — Slingslop

This file provides context for the GitHub Copilot **cloud coding agent** working on this repository.

## Repo Overview

See [AGENTS.md](../AGENTS.md) at the repo root for a full description of the project layout, tech stack, and key conventions.

## Agent Smith — New Sling App Skill

When an issue is assigned to Copilot and its title or body references **"Agent Smith"** or **"new Sling app"**, the agent MUST follow the full workflow defined in:

```
docs/agent-skills/create-Sling-app-with-Agent_Smith.md
```

Read that file **before doing anything else**. It is the authoritative specification for scaffolding a new Sling application.

### Key points for cloud (non-interactive) execution

The issue template at `.github/ISSUE_TEMPLATE/agent-smith-new-app.yml` replaces the interview. Treat blank fields and `_No response_` as omitted, not literal input.

The agent should:

1. Read `docs/agent-skills/create-Sling-app-with-Agent_Smith.md` in full.
2. Map every issue-template field to the corresponding Agent Smith variable (see table below).
3. Skip interactive prompts and confirmation. Apply §1.2 to the creative brief and §1.3 to derive all missing technical values, preserving explicit overrides.
4. Execute all 14 tasks from §2.0 in order, tracking them as a todo list. Task 13 (register the app for deployment via CONGA — see §2.9) applies to public-facing apps only.
5. Open a pull request when the build passes. Summarise the scaffold, registration and validation results.

### Field mapping: issue → Agent Smith variables

| Issue field | Agent Smith variable |
|---|---|
| Project name | `DISPLAY_NAME` (human-readable) |
| Maven groupId | `GROUP_ID` |
| Maven artifactId prefix | `PROJECT_NAME` (lower-case-hyphenated) |
| Java package | `JAVA_PACKAGE` |
| `sling:resourceType` prefix | `RT_PREFIX` |
| Sample content JCR path | `CONTENT_ROOT` |
| Apps path | `APPS_ROOT` |
| Project kind | Design intent |
| What it does | Functional purpose / dummy text tone |
| Tone & feel | Copy tone |
| Favourite colours | CSS OKLCH base hues |
| Navigation style | Layout structure |
| Zen-editable | Whether to include HTMX + Tiptap editing stack |
| Visual mood | CSS direction |
| Inspiration URLs | Design references (optional) |

## Build & Validation

After scaffolding, validate with:

```bash
mvn clean install -DskipITs
```

Fix any errors before opening the PR. The PR should not be marked ready for review until the build is green.
