# Compaction validation

## Upstream review

Reviewed the official [OpenAI compaction guide](https://developers.openai.com/api/docs/guides/compaction) and public Codex sources. Relevant contracts:

- The standalone endpoint consumes a window that still fits the model context, and returns a canonical replacement window. It can contain retained user messages as well as an encrypted compaction item. OpenAI explicitly says **not to prune standalone compact output**.
- The guide also documents server-side `context_management` compaction during ordinary Responses calls. This change deliberately uses the explicit standalone request: MeShell needs a locally durable covered-message prefix, and support for the newer streaming mode on its ChatGPT backend has not been established. Do not add an unverified request flag or silently treat an emitted item as a completed local checkpoint.
- Codex's [`CompactionInput` and standalone HTTP client at rust-v0.114.0](https://github.com/openai/codex/blob/rust-v0.114.0/codex-rs/codex-api/src/endpoint/compact.rs) use `responses/compact` and return `output`. The [request type](https://github.com/openai/codex/blob/rust-v0.114.0/codex-rs/codex-api/src/common.rs) has `model`, `input`, `instructions`, not ordinary streaming/tool/reasoning options.
- The inspected main-tree snapshot was `e8e6a922c0008bc08bacc69dd2ce9b6c3c12944c`. Its [`context_manager/history.rs`](https://github.com/openai/codex/blob/e8e6a922c0008bc08bacc69dd2ce9b6c3c12944c/codex-rs/core/src/context_manager/history.rs) limits tool output and normalizes call/output pairs. Its [`compact.rs`](https://github.com/openai/codex/blob/e8e6a922c0008bc08bacc69dd2ce9b6c3c12944c/codex-rs/core/src/compact.rs) and [`compact_remote_v2.rs`](https://github.com/openai/codex/blob/e8e6a922c0008bc08bacc69dd2ce9b6c3c12944c/codex-rs/core/src/compact_remote_v2.rs) illustrate checkpoint replacement and bounded retry policy. MeShell does not copy the newer remote-v2 wire protocol or claim to implement all of Codex's context machinery.
- The [Codex handoff prompt](https://github.com/openai/codex/blob/e8e6a922c0008bc08bacc69dd2ce9b6c3c12944c/codex-rs/prompts/templates/compact/prompt.md) focuses on progress, decisions, constraints, next steps and critical references. MeShell additionally calls out modifying/paid actions, unknown outcomes, local evidence references and untrusted tool content.

The app-reported Codex client version is not proof of an identical compaction implementation. The requested `rust-v0.163.0` raw source path was not available during review; the standalone contract above was verified against the explicitly named older tag and current OpenAI documentation instead.

## Refactor baseline

Behavior-preserving ownership refactor: `705e6cf`. The phone suite passed 195 checks before behavior changes. The deterministic legacy context dump had SHA-256 `bd39390ac96112f39a2fe3d55eebe25b1dea4e0265c14cff49f2c073fb4bf523` (15 Unicode-safe legacy chunks on its small fixture). This separated the old policy move from the new algorithm.

## Offline fixtures on the Android phone

Run from the repository:

```sh
sh tests/run_phone.sh en
sh tests/run_phone.sh ru
```

The scripts compile **current** application/test sources and execute through `app_process`; they also run repository, native-handshake and atomic-file-write gates. The existing Verify workflow compiles on Linux and executes the integration suite on an Android emulator for both languages.

`CompactTransportTests` replaces HTTPS URL handling for the entire isolated test process. Unscheduled URLs fail; no live OpenAI request or real credential is used. It exercises the actual transport, an isolated credential store/temporary Android keystore alias, isolated database/preferences, and `ChatEngine.respond`, including:

- native request schema, complete canonical result, returned usage and connection cleanup;
- credential refresh once on 401, no retry on 429, per-model unsupported-endpoint caching;
- text fallback with tools disabled and the selected low effort;
- request-deadline disconnection/cancellation;
- history compaction followed by answering with protected recent turns;
- active-chain compaction with original results retained in the durable journal;
- AutoCompact failure continuing only when the entire available context fits;
- explicit failure, without a model request or source loss, when it does not fit;
- saved-result tool dispatch, exact middle-output recovery and cross-chat access rejection.

`CompactTests` adds failure injection for empty/malformed/oversized responses, cancellation before commit, failed storage, later-batch failure and resume, legacy summaries, model switching, interrupted call repair, duplicate/orphan identities, Unicode boundaries, attachment disclaimers, and exact saved evidence reads.

Deterministic payload observations (the byte/3 estimator, **not billing tokens**):

| Fixture | Before | After | Interpretation |
| --- | ---: | ---: | --- |
| 100 older tool logs, using the previous full 8000-character allowance | 267267 | 52730 | About 80% less history input before model compaction |
| 10 large shell results in a live chain | 140850 | 6878 | About 95% less active input, with status metadata and recent-output allowances |
| About 144000 source characters, large context profile | At least 6 fixed-size legacy requests | 1 native request | Fewer sequential model round trips on this fixture |

Original output remains readable from the saved action journal in the new implementation. The compacted fixture windows are deterministic test responses, **not summaries generated by a model**. These tests establish payload reduction, protocol handling and preservation of recorded evidence; they do not establish semantic recall quality.

Final phone results for this change: `FEATURE_TESTS_OK 295` in both English and Russian, including 76 compaction-policy checks and 31 transport/engine checks. Repository, native-handshake and atomic-file-write gates passed. Three manual negative probes in a disposable source copy confirmed that the new repository boundaries reject platform dependencies, checkpoint-schema duplication and context arithmetic in presentation. `sh build.sh --unsigned` completed APK packaging and reran the English suite successfully; the development artifact was not installed.

## Deliberately unverified / limits

- No paid/live compaction or end-to-end inference benchmark was run. Endpoint availability for a particular subscription/model, real latency, reasoning-state compatibility, actual usage and model summary quality remain unmeasured. HTTP fixtures cannot establish them.
- Compaction is lossy, and opaque native state is not human-auditable. Text fallback can omit facts. Source history and read-only retrieval are the recovery mechanism, not a promise of lossless model recall.
- Large histories still need sequential token-budget batches. A single message or live chain larger than the permitted input fails explicitly rather than silently throwing away its middle to force success.
- The latest two turns are protected from compaction, not guaranteed to fit any arbitrarily small final request budget. Final omissions are disclosed; an oversized latest turn stops execution.
- Original here means the tool result received and saved by MeShell. Tool/broker capture limits that occurred before that result, older versions' already-truncated journals and missing screenshot contents cannot be reconstructed by `read_tool_result`.
- The request deadline is a connection-disconnect deadline, not a hard real-time or total multi-batch guarantee. A process kill before a successful durable commit can lose that in-flight batch; it does not trigger automatic replay after restart.
- No new APK was installed and no repository was published as part of validation. A production integration check would be a separate, explicitly quota-consuming operation.
