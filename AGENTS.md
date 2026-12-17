# AGENTS.md — Slingslop

> Context for AI coding agents working in this repository.

## What Is This?

Slingslop is a mono-repo for **Hypermedia-Driven Applications** on [Apache Sling](https://sling.apache.org/), using HTMX for component-level GET/POST and Sling's out-of-the-box content endpoints. The name is a pun on Apache Sling's neglected Slingshot sample app.

## Repository Layout

```
sling-apps/           ← Sling applications (each = ui.apps + core bundle)
  zengarden/          ← CSS Zen Garden demo app (reference implementation)
content-packages/     ← Sample content (VLT zips) + 'complete' container package
launcher/             ← Feature-model launcher, Docker image, integration tests
devops/               ← CONGA config generator + Production Ansible deployment (single-VPS, GitOps-ready) + local docker-compose sandbox
docs/
  codebase-tour.md    ← High-level tour for new contributors
  agent-skills/       ← Executable agent skill files (invoke via VS Code Copilot)
  editing-patterns.md ← Component editing supertypes and contracts
```

## Tech Stack

| Layer | Technology |
|---|---|
| Runtime | Apache Sling 14 on Felix OSGi + Oak JCR |
| Templates | HTL (Sightly) — server-side HTML rendering |
| Hypermedia | HTMX — swaps component HTML via GET/POST |
| Inline editing | Tiptap rich-text editor (optional per app) |
| Frontend build | esbuild — TypeScript + CSS, two bundles (editor / public) |
| Build | Maven multi-module, JDK 25, `io.wcm.maven.aem-global-parent` |
| Content packages | Jackrabbit FileVault (application / content / container) |
| Launcher | Sling Feature Model aggregate |
| Tools included | Composum Node Browser, Package Manager, User Admin |

## Key Conventions

- **`sling:resourceType`** drives rendering — scripts live under `/apps/{prefix}/`
- **Page delegation:** content node → `pages/page/html.html` → delegates to `jcr:content` child (which carries the actual page resourceType)
- **Component supertypes:** `editable-component` (richtext) and `editable-component-modal` (modal-only) — see `docs/editing-patterns.md`
- **Frontend builds** are per–ui.apps module under a `frontend/` subfolder, driven by `frontend-maven-plugin`
- **Content packages** use `wcmio-content-package-maven-plugin` with upload/download shell scripts
- **The `complete` package** in `content-packages/complete/` aggregates all apps — adding new artifacts there makes them part of the launcher and integration tests automatically
- **Sample content is installed at runtime, not baked into the prod image** — a new app's `*.sample-content` package must also be added to the `stage-sample-content` execution in `launcher/pom.xml` (staged into the image, installed on every launch/deploy by `install-sample-content.sh`). Forgetting this passes `mvn install` but leaves the app's content missing in prod.

## Build & Run

```bash
# Build everything
mvn clean install -DskipITs

# Launch locally (after build)
cd launcher && ./launch.sh
# → http://localhost:8080/content/slingslop/zengarden/home.html

# Fast deploy a single module
mvn install sling:install        # OSGi bundle
mvn install wcmio-content-package:install  # content package
mvn sling:fsmount                # filesystem mount (live reload)
```

## Agent Skills

Skills are detailed instruction sets for specific tasks. In VS Code Copilot, reference the file path to invoke the skill.

| Skill | File | Purpose |
|---|---|---|
| **New Sling App with Agent Smith** | `docs/agent-skills/create-Sling-app-with-Agent_Smith.md` | Scaffold a complete new Sling application from scratch via guided conversation |

## Per-Module Agent Context

Some modules have their own `AGENTS.md` with module-specific context:

- `sling-apps/zengarden/zengarden.ui.apps/AGENTS.md` — Inline editing flow (HTMX + Tiptap lifecycle)

## Documentation

| Document | Description |
|---|---|
| `docs/codebase-tour.md` | High-level tour for new contributors: structure, request/edit flows, conventions, where to start |
| `docs/editing-patterns.md` | Editing supertypes, component contract, new-component checklist |
| `docs/members-only.md` | Matrix members-only access, operations and payment-provider integration |
| `docs/composite-nodestore.md` | Composite NodeStore: immutable `/apps`+`/libs` from image, mutable content in volume |
| `devops/webcache.md` | Webcache config: three cache engines (apache/nginx/varnish) + per-app cache & security knobs |
| `devops/conga-handlebars-101.md` | How to promote a hard-coded template value to a CONGA tenant parameter; Handlebars idioms |
| `devops/README.md` | **Production Ansible deployment** — full single-VPS setup with Traefik+ACME, Grafana, Loki, hardening |
| `ReadMe.md` | Project overview, prerequisites, build & run instructions |
