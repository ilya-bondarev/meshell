# Module ownership

`ModuleHub` owns definition preparation, installation, enablement, permission consent, export and dispatch. `ModuleDefinition` interprets the module interchange contract in `res/raw/module_schema.json`; that file is the source of truth for fields, types, limits, permissions and portable-field annotations. `ModuleStore` owns persistence. Callers do not read its tables.

The contract uses objects, arrays, strings and integers, with required fields, property names, patterns, enums, unique items, bounds and unknown-field rejection. `x-maxJsonCharacters` bounds compact JSON using Java string length, `x-uniqueBy` rejects duplicate action IDs, `x-local` removes a field during portable export, and `x-portableAliases` replaces vault references with their environment-variable names. There is no general schema framework or remote schema resolution.

Both workspaces offer installed modules and the consent-based catalogue. Standard mode highlights offline examples and omits authoring/import/export/publishing. Opening a disabled module shows its status and an explicit Enable action; visiting is not consent. Custom results show a preview on the module screen. Copying or inserting the full output in a chat draft is optional and does not send a message. The catalogue remains a separate delivery from the APK.

## Permissions

`x-permissions` names the declared list. A non-empty field annotated with `x-impliesPermission` (`env_secrets` → `secrets`, `packages` → `packages`) and a command matching an `x-permissionPatterns` expression imply a permission. Validation rejects a definition whose implied permissions are not declared; effective permissions are declared plus implied, in vocabulary order. Patterns recognise common commands, not every way of reaching a capability.

Install metadata records the source (`local` or `catalog`), catalogue version, author and granted permissions. A custom action runs only when every effective permission is granted. File, paste and catalogue installs show the permissions and grant them on confirmation; agent installs keep earlier grants, so a new permission waits for the user in the module page. Modules stored before install metadata existed have no metadata row value and keep running. Packages listed in `packages` are installed through `Packages.ensure` before the action runs.

## Import, export and catalogue

Import shows the permissions, offers the complete validated JSON and requires confirmation before saving or replacing a same-ID module. Saving does not execute commands. Agent-facing `module_install` also uses the same validation contract; the UI is not a second validator.

Portable export includes only contract fields and declares the effective permissions. It omits `cwd`, replaces personal vault aliases with neutral placeholders and excludes ignored legacy/UI fields. `ModuleHub` blocks output containing a known vault secret value. Inline credentials unknown to the vault or personal data embedded in commands may still exist: authors must inspect exported commands before publishing.

The separate [`meshell-tools`](https://github.com/ilya-bondarev/meshell-tools) project owns catalogue metadata, the index and statistics, and the GitHub issue protocol for ratings and submissions; `MarketRules` writes that protocol and the app never parses it. The catalogue vendors a pinned snapshot of this app-owned schema with its source commit and SHA-256 and does not edit it independently. `Marketplace` reads `index.json` and `stats.json` from the catalogue's Pages site, installs from the GitHub release asset named in the index (counted by GitHub) and rejects a download whose SHA-256 differs. There is no automatic install or update; each needs the user's confirmation.

Shell actions run with the selected broker’s capabilities, not a per-module sandbox. Local mode uses the companion’s private files and app UID. The user must explicitly select ADB mode for privileged device operations; declaring `screen`, `system` or `storage` is not an Android permission grant. Resolve a broker at dispatch and keep it for dependency installation, working directory and execution. The host passes approved `env_secrets` into that environment; modules can see credentials given to them. Standard mode can request setup without starting an interactive PTY. Import, export, publishing and catalogue browsing never execute an action.

The built-in `mathematics` module dispatches to `MathModule` for paper task queues and uses the normal tools-enabled chat profile for its tutor. Its queue is independent of custom-module definitions and cannot execute shell commands. See [mathematics rules](MATH_RULES.md).

## Catalogue illustrations

`ModuleArt` draws trusted, bundled scenes for known catalogue author/ID pairs only. `res/raw/module_art.json` is a byte-for-byte snapshot of `meshell-tools/scripts/module_art.json`. Neither metadata nor commands supply drawing code. Other entries keep their normal badges. Lists and permission dialogs are static; opening a detail or action page plays one short entrance if theme and system motion are enabled. No image downloads or background timers.

## Action results

`services.modules.ActionResult` reads a bounded copy of the already redacted output on the worker. It never invokes an action. Only the same catalogue author and IDs as `ModuleArt` receive the built-in projections. Unknown formats, truncated output, errors and local imports keep a plain preview. Password actions have no plaintext preview, including on errors. Full text, copying and insertion into a draft require a separate tap.

`ActionCard` owns the replaceable result below the buttons. `ActionText` translates known fields and measurements, not paths or package names. `ActionScene` draws the selected action, then plays one result transition with the reported face, level or relative bars. `MotionView` respects both motion settings, stops on detach and only repeats for visible pending work. A late reply cannot update another module page.
