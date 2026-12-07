# Slingslop — Codebase Tour

> A high-level orientation for new contributors: what the project is, how the
> pieces fit together, and where to look first. For hands-on build/run steps
> see the root [ReadMe.md](../ReadMe.md); for the component editing contract
> see [editing-patterns.md](editing-patterns.md).

## The Big Picture

Slingslop is a **mono-repo of "Hypermedia-Driven Applications" (HDA) on
[Apache Sling](https://sling.apache.org/)** — a Java content-delivery platform
running on OSGi with a JCR content repository. The name is a pun on Sling's
long-neglected *Slingshot* sample app.

The core idea in one sentence: **pages are Sling content (JCR nodes) rendered
server-side by HTL templates, and interactivity is just more HTML over HTTP** —
[HTMX](https://htmx.org/) GETs fresh component markup and POSTs edits through
Sling's built-out-of-the-box resource endpoints. No SPA, no REST API layer, no
client-side state. You get a full inline-editing CMS (Tiptap rich text, field
modals) from plain `hx-get`/`hx-post` attributes on the server-rendered HTML.

It doubles as a complete **deployment pipeline demo**: Sling Feature Model →
Docker image → Traefik edge + caching web proxy → single-VPS Ansible/GitOps
deploy.

```
Maven (JDK 25) builds everything
 ├─ OSGi bundles (*.core)           → Java Sling-Models, services, servlets
 ├─ UI content packages (*.ui.apps) → HTL templates, CSS, JS bundles (esbuild)
 ├─ Sample content packages (VLT)   → demo pages / text / images
 └─ launcher/                       → Sling Feature Model aggregate + Docker image + ITs
```

## The Main Parts

| Area | What it is |
|---|---|
| `sling-apps/` | The actual apps. Each = optional `*.core` OSGi bundle + a `*.ui.apps` content package (templates + `frontend/` TS/CSS build). Apps: **zengarden** (reference implementation), **sling-matrix**, **digitalmedia** (a media library shipped as a standalone feature). `rage-against-ml` and `sling-bench` sit in the tree but are **not** in the root module list — WIP, not built. |
| `content-packages/` | Demo content as Jackrabbit FileVault zips (one `*.sample-content` per app) + `complete/`, a *container* package aggregating everything for one-shot install. |
| `launcher/` | The assembly point: `slingfeature-maven-plugin` composes Sling Starter features + your bundles/content packages into a runnable feature; also the Dockerfile, `launch.sh` (local dev run), integration tests, and the `launcher-dependencies` BOM. |
| `devops/` | **CONGA** — a Handlebars-based config generator: declare tenants in YAML, it renders Traefik routers, cache vhosts, and Sling `/etc/map` URL mappings. Plus Ansible playbooks (single-VPS prod, Vagrant local), a docker-compose sandbox, and webcache templates (apache/nginx/varnish). |
| `docs/` | Concept docs: `editing-patterns.md` (the component contract — read this), `composite-nodestore.md`, `conga-config-generation-concept.md`, and an agent skill for scaffolding new apps. |
| root `pom.xml` | Maven aggregator; parent is `io.wcm.maven.aem-global-parent` (an AEM parent, reused because Sling is AEM's foundation — it supplies most plugin config for free). |

## How It Fits Together

### 1. A page request (the render chain)

Every app mirrors this chain — zengarden is the model:

1. **Content node** — a request for
   `/content/slingslop/zengarden/home.html` resolves to the `home` node, which
   carries `sling:resourceType=slingslop/zengarden/pages/page`.
2. **Thin delegation** — `pages/page/html.html` is one line:
   `<sly data-sly-resource="${'jcr:content'}"/>`. It re-renders into the
   `jcr:content` child so all subsequent scripts run in *its* context (mimics
   what AEM's `cq:Page` does automatically — Sling has no page type).
3. **Page template** — `jcr:content` carries the real type (`homepage` /
   `basepage` / `c64page`); its `html.html` emits the `<head>` (design-picking
   Sling-Model + JS/CSS bundles) and then includes components by resource path
   (`data-sly-resource="${'./main/explanation'}"` …).
4. **Components** — each component is a folder under `components/` whose
   `<name>.html` renders JCR properties
   (`${properties.headline}`, `${properties.text @ context='html'}`).
5. **Java (optional)** — HTL pulls OSGi Sling-Models via `data-sly-use`, e.g.
   `CssZenGarden` (picks a Zen Garden design by URL suffix / HTL param /
   random) and `UserIsLoggedIn` (gates editor markup to logged-in users).

Content lives under `/content`, templates under `/apps` — the same JCR tree. In
FileVault source a `jcr:content` child node is spelled `_jcr_content` on disk.

### 2. Inline editing (the project's signature flow)

Documented end-to-end in [editing-patterns.md](editing-patterns.md) and
`sling-apps/zengarden/zengarden.ui.apps/AGENTS.md`:

1. **Click to edit** — view HTML carries
   `hx-get="${resource.path}.edit-form.html"` (a Sling *selector*) +
   `hx-swap="outerMorph"` — htmx morphs the component in place into its edit
   form, diffing the DOM instead of tearing the node out.
2. **Tiptap boots** — `editor.ts` listens on `htmx:after:swap`, initializes the
   Tiptap editor on `#tiptap-editor` and wires the toolbar + component-fields
   modal.
3. **Save** — `saveEditorContent()` writes Tiptap HTML into a hidden input and
   submits the form via HTMX POST straight to the component's JCR path;
   Sling's out-of-the-box POST servlet stores `text` / `headline` as JCR
   properties.
4. **Round-trip** — the POST response (re-rendered view HTML) is morphed back
   in; `htmx:before:swap` destroys the editor instance first (morphing doesn't).

Reusable contracts: components inherit
`sling:resourceSuperType=slingslop/zengarden/components/editable-component`
(richtext) or `editable-component-modal` (structured fields only), and only
provide `edit-form-fields.html` themselves. Every field control must carry
`form="editor-form"`.

### 3. Build & run

`mvn clean install -DskipITs` from the root builds everything in order: BOM →
each app's core + ui.apps (the ui.apps build runs `frontend-maven-plugin`:
install node → npm install → format/lint → `npm run build` with esbuild,
regenerating `js/` + `css/` bundles *into* the JCR tree) → sample content zips
→ `complete` package → launcher (feature aggregation + Docker + ITs).

Then:

```bash
cd launcher && ./launch.sh        # local Sling on :8080 (slingslop_aggregate feature)
./install-sample-content-local.sh # load demo content
```

The integration tests boot the real feature and check paths such as
`/content/slingslop/zengarden/home.html`
(`launcher/pom.xml` → `starter.check.paths`).

### 4. Deployment

CI builds an immutable image; merging to the deploy branch rolls it to a VPS
via Ansible behind Traefik. Adding a new public app to production is a
3-line CONGA tenant (`devops/conga/src/main/environments/*.yaml`) — the
generated cache vhost, Traefik router, and `/etc/map` short-URL mapping are
all derived from the app-name convention.

## Conventions Worth Knowing

- **`sling:resourceType` is the whole routing system.** A JCR node's type
  decides which template renders it; templates live at the same path under
  `/apps/...`. Supertypes (`sling:resourceSuperType`) work like class
  inheritance — the edit-form supertype pattern relies on Sling resolving
  `edit-form-inner.html` up the chain.
- **Page delegation is manual.** Sling has no `cq:Page`, so every app has a
  one-line `pages/page/html.html` that delegates to `jcr:content`. Don't
  "simplify" it away.
- **Shared "code" is the supertype components, not a JS library.** The editor
  bundle (Tiptap + htmx glue) is per-app under `frontend/`, and
  `editing-patterns.md` is the contract every new component must follow
  (there's a checklist).
- **BOM = provided dependencies.** `launcher/launcher-dependencies` declares
  everything already in the launcher, so app bundles don't re-ship
  Sling/OSGi jars — just declare the dependency, no version needed.
- **Don't hand-edit generated bundles.** Change TS/CSS in `frontend/src/`,
  then `npm run build` (or let Maven do it). Dev/prod split: minified bundles
  inline htmx; the `.noMinLibs` *URL selector* (not query param — keeps proxy
  cache keys clean) loads unminified bundles with inline source maps.
- **Three registration points for a new app** (see `ReadMe.md` → "Adding a new
  public-facing app"): root `pom.xml` modules,
  `content-packages/complete/pom.xml`, and a CONGA tenant. And a new app's
  `*.sample-content` package must also be added to the `stage-sample-content`
  execution in `launcher/pom.xml` — `mvn install` passes without it, but prod
  content is missing.
- **Fast loop:** `mvn sling:fsmount` (from the ui.apps module) +
  `npm run watch` (from `frontend/`) → edit anything, reload the browser with
  the `.noMinLibs` selector. Full details in the `ReadMe.md` section
  "File System Resource Provider (fast loop)".
- **Classic gotcha:** `launch.sh` persists its repo under `launcher/launcher/`.
  Stale repo → 404s after a rebuild. Wipe the folder and relaunch (README has
  the exact commands).

## Where to Start

1. **Run it:** `mvn clean install -DskipITs`, then `cd launcher && ./launch.sh`
   → open `/content/slingslop/zengarden/home.html` (admin UI at `/`, login
   `admin`/`admin`).
2. **Trace one page:**
   `content-packages/zengarden.sample-content/.../home/.content.xml` →
   `pages/page/html.html` → `pages/basepage/html.html` →
   `components/main/requirements/requirements.html` → its
   `edit-form-fields.html`. That's the whole system in six small files.
3. **Read `docs/editing-patterns.md`** before touching any component — it has
   the new-component checklist and copy-paste snippets.
4. **First change, small:** edit the `headline`/`text` properties in a
   sample-content node (or live, via the in-page editor — that *is* the
   product), or add a tiny new component following the checklist.
5. **For Java work:** `zengarden.core` has exactly two Sling-Models
   (`CssZenGarden`, `UserIsLoggedIn`) — a clean example of how HTL reaches
   into OSGi. `digitalmedia.core` shows the bigger end (services, servlets,
   rendition pipelines).
6. **For ops work:** `devops/conga/README.md` + `devops/README.md` (Ansible,
   Vagrant local testing, secret management).

One mental model to keep: **everything is content** — templates, CSS, JS, and
text are all JCR nodes under `/apps` or `/content`; Java is an optional
enhancement, not a requirement; and the "API" between front and back end is
just the component's own URL with different selectors.
