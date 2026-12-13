# Mathematics

## Ownership

- `services.mathematics.MathRules`: plain immutable task/queue values, input bounds and cursor boundaries. It does not solve or classify mathematics and has no Android dependency.
- `MathModule`: the single mathematics adapter for demo tasks, validated queue replacement and agent actions. `ModuleHub` only registers and dispatches it.
- `MathStore`: private `mathematics.db`, an ordered task table and a session cursor. Replacement is transactional; an invalid set never deletes the previous set. No caller reads its tables.
- `MathPage`: mode selection and tutor navigation. `MathPaperActivity`: Android landscape/fullscreen lifecycle and buttons. Neither computes answers or learner levels.
- `FormulaMarkup` protects TeX from the existing `MarkdownInline` formatter. `FormulaView` plus `formula_page.html` are the one formula presentation implementation, shared by paper mode and assistant Markdown (including math-enabled table cells). Sizing arithmetic concerns viewport geometry only.
- `ChatEngine.openTutor`: chat-owned reusable profile/conversation coordination. The mathematics entry point supplies localized teaching instructions through the existing agent configuration; it never accesses chat tables or sends a request on opening.

There was no pre-existing mathematics domain or formula renderer (`MathJax`, `KaTeX`, `WebView`, `tex-svg`, mathematics and fraction-expression search before implementation). This is a new owner, not a second implementation beside an old one. Ordinary Markdown still uses its existing owners; code fences remain literal.

## Task actions

Built-in module ID: `mathematics`, no module permissions. `module_list` advertises:

- `list {}` returns `tasks`, zero-based `position`, `has_next`.
- `set_tasks {tasks:[{title?:string,statement:string}]}` validates the entire set, replaces it and resets the cursor to zero. Size and length bounds are defined only in `MathRules`.
- `next {}` / `previous {}` persist the new cursor. At either end they stay on that task. Navigation never marks a solution correct and never silently loops or generates another task.

The paper schema contains no answer, hint or solution field. The tutor must put only complete conditions in `statement`; this is an instructional constraint, not a semantic spoiler detector. Answers and solution review belong to the chat. Demo tasks require a deliberate tap and are labeled as rendering examples, not a learner assessment. Replacing an existing set with the demo asks for confirmation. Explicit module data clearing deletes the paper queue/cursor; it does not delete chat history or agent profiles.

## Presentation

Paper mode is an independent, non-exported `sensorLandscape` Activity, white with black text, immersive system bars and screen-awake only during that Activity. Its window also has a white background; fullscreen does not reserve hidden status-bar space (the stable-layout flag without fullscreen layout created a dark top strip on the phone). It displays one condition, queue position, previous/next, close and text size controls. The final next button is disabled. Queue position survives process death. Open Paper is offered only with a queue. With no queue, start with the tutor or explicitly open the demo; no placeholder writing mode is offered.

The bundled renderer is MathJax 3.2.2 `tex-svg-full.js` (Apache-2.0). Its npm tarball integrity was verified against the registry SHA-512 before extraction; `RepositoryCheck` pins the included file SHA-256. No CDN, font download, JavaScript bridge or filesystem/content access. Subresources are allowlisted to the bundled script, network loads are blocked, and a restrictive CSP disallows remote content. Input HTML is escaped; only HTML emitted by `MarkdownInline`/Android spans is inserted. MathJax error output remains visible and a later valid task recovers normally.

Supported delimiters: `\(...\)`, `\[...\]`, `$...$`, `$$...$$`. Complete math is typeset; incomplete streamed syntax stays literal until closed. Existing fenced/inline code is not typeset. The fixed package selection includes AMS, mathtools, systems, matrices, roots, fractions, sums, integrals, bra-ket, cancel, physics and mhchem. This is **not** a full LaTeX document engine: arbitrary packages, TikZ, external images and custom document classes are not supported.

Paper text starts large and adapts down only to a readable floor. If a condition cannot fit at that floor, scrolling preserves the complete condition instead of cropping or silently shrinking it to illegible type. Particularly wide display formulas have horizontal scrolling; pinch zoom is available on paper. An arbitrarily large condition cannot be simultaneously complete, huge and confined to one phone screen. The tutor is instructed to keep conditions concise.

## Tutor

The first tap creates a tools-enabled tutor profile using the current model and a reusable named chat. Subsequent taps preserve that chat, draft, user profile edits and history. A deleted tutor chat is recreated through chat contracts. Opening it does not call a paid API. Sending messages uses the existing ChatGPT authorization, foreground task cancellation, attachments and quota. Paper solutions can be supplied as text or images through existing chat attachments. This is an AI tutor, not a formal proof checker or an independent background agent. It asks about current progress before choosing difficulty.

## Gates

- `MathTests` in the offline suite: bounds, immutable values, no wrapping, persistence, invalid replacement preservation, explicit clear, TeX escaping, HTML escaping, placeholder collisions, code exclusion and multiline math parsing.
- `ManagementTests`: reusable tutor profile/chat, draft and instruction preservation, no automatic request.
- `RepositoryCheck`: platform-free rules, persistence ownership, pinned MathJax and renderer offline/non-bridge settings, translations.
- `tests/run_formula.sh`: builds a disposable, separately signed test APK with **no INTERNET permission**, uses a real Android WebView to verify SVG for representative formula families, visible syntax errors, recovery and inert HTML, then exercises the real paper Activity's fullscreen origin, white window, screen-awake flag and one-step navigation with an isolated queue before uninstalling only the fixture. It never installs/opens the user's MeShell APK or uses an account. Verify runs it after the existing emulator integration suite.

The offline paper examples and queue are available in the standard workspace. The tutor can discuss problems in chat, but cannot write a paper queue when model tools are disabled.
