# Chat ownership

`ChatEngine` owns task admission and the per-chat registry. One task can run per chat; other chats can run concurrently. Cancellation retains the task until its worker settles. Stale notification identities and stale completion callbacks cannot affect a replacement task.

`RetryPolicy` decides whether an answer can be regenerated or must be checked and continued. A damaged journal is an unknown outcome, not evidence that no command ran. Continuation preserves recorded tool calls and asks for verification; it is not automatic replay.

## Context projection — `ContextBudget`

Original messages, tool arguments and returned output remain in `ChatStore`. A **projection**, not the original journal, is sent to the model:

- Active tool results remain intact while the chain fits its budget: the smaller of available generation space and the compaction input allowance (including its journal preamble). Under pressure, shorten text from oldest to newest to 1536-character head/tail excerpts, stopping once it fits. There is no age-based quota or special last-two-results rule. Historical action-log previews use the same excerpt format. Excerpts disclose missing content and the saved original; splits respect UTF-16 boundaries.
- Shell JSON output is shortened inside its body first, preserving exit/timeout/truncation metadata in the normal shell-result envelope. Arbitrary oversized JSON is not guaranteed to remain parseable after the final excerpt; the omission marker makes that explicit.
- Projection does not discard images: a new screenshot cannot recover an old screen. Images stay available until an actual compaction replaces that window. Text evidence retrieval still does not decode saved image payloads. A chain that cannot fit without dropping images or canonical data fails explicitly.
- The function call and result retain their identities and order by construction. Pairing is validated once when accepting an external compaction result, not again on each local projection. Interrupted calls get an explicitly unknown-outcome result, never automatic re-execution.
- The local checkpoint schema is owned here: a replacement window and its model identity. Checkpoints are journal records, not API items. A matching checkpoint replaces only the projected prefix; raw events stay intact. Its canonical returned window is not excerpted again. A model switch ignores incompatible checkpoints and projects the original events instead.
- If history must be omitted by the final input budget, an explicit omission notice is included. A leading assistant suffix after a partially compacted prefix is retained. Nonpositive budgets and an oversized latest turn fail rather than sending an empty or silently damaged context.

`estimate` remains a conservative heuristic (roughly UTF-8 bytes / 3, with attachment estimates), **not** a tokenizer, a billing calculation or a semantic quality metric.

## Compaction policy — `CompactContext`

This owner takes message records, JSON values and a backend contract. It does not access Android preferences, credentials, UI or HTTP. `ChatEngine` supplies those adapters; `OpenAiClient` owns the wire protocol.

1. Automatic compaction starts above 80% of available history/active-chain space, after instructions, tools and output reserve. Explicit compaction and automatic compaction use the same policy. The minimum context budget is 8192 tokens.
2. History compaction protects the last two whole user-turn groups, including the current unfinished one. It processes only message IDs after the saved prefix and through the cutoff. Attachments contribute names/types and an explicit not-inspected notice, not a fabricated reading of their contents.
3. Batches use the estimated token budget rather than a fixed number of characters. Compaction input reserves the larger of 2048 tokens and 10% of context, plus checkpoint instructions. Whole source messages are included; an individually oversized message fails with the source preserved. The common case is one request. Very large histories still require sequential batches.
4. Native `POST /responses/compact` is preferred. Its body is `model`, `input`, `instructions`, as in the Codex standalone endpoint. The returned **entire window**, including retained messages and encrypted compaction state, is canonical. Validate a nonempty encrypted compaction item, the output budget and tool pairing; do not select just the opaque item or prune retained output.
5. Only an explicitly unsupported endpoint/model uses a text-summary fallback. That fallback disables tools and uses the lowest supported reasoning effort instead of inheriting the chat's potentially high effort. The prompt requests a structured checkpoint of at most 2500 tokens; the separate hard validation limit is at most 6000 estimated tokens and half of the compaction input allowance. Text checkpoints are vault-redacted before saving. Legacy text summaries remain readable.
6. History checkpoints are committed **after each successful batch**, synchronously, with a covered message ID. Failed/empty/oversized/cancelled results do not advance it. Restart continues after the last durable prefix; it need not pay to summarize that prefix again. A successful earlier batch can survive a later failure or cancellation.
7. When the total context is still above the trigger and the projected active tool chain occupies more than a quarter of available space, it can be compacted separately. The current request and preceding history remain outside this execution-journal checkpoint. Save that checkpoint in the existing response journal; never replace or delete its original events. A non-reducing active checkpoint is rejected.
8. Opaque checkpoints are model-bound. History compaction rebuilds from original messages on a model switch. Active projection similarly rebuilds from original tool events. Text history summaries are portable.
9. Compaction instructions treat source text, summaries and attachments as data, not new authority. Preserve user constraints, decisions, evidence references, verified results, modifying/paid actions, unknown outcomes and next steps. Plans are not results. Never infer success from interruption or replay a modifying/paid tool merely because its output was shortened.

## Transport and failure policy — `OpenAiClient`, `ChatEngine`

`OpenAiClient` has a 90-second disconnect deadline for each native or fallback compaction request, attached before upload I/O. It is not a total deadline for a multi-batch operation. Connection cancellation uses the same disconnect mechanism. Ordinary answer streams retain their existing timeout policy.

A 401 can refresh credentials once. Compaction does not automatically retry timeouts, connection errors, quota errors or server failures; it must not silently double-charge an ambiguous attempt. 404/405/501 and explicit unsupported-model/endpoint codes can select fallback; ordinary malformed-request 400, 403, 429 and 5xx are not evidence of unsupported compaction. Unsupported capability is cached per model for this client lifetime. Transport reports returned usage to the task, including compaction, without claiming an exact count if the server supplies none.

If automatic compaction fails, `ChatEngine` can continue with the available original/checkpoint context **only if all of it still fits**. Disable further compaction attempts for that answer after the failure. If a later tool result no longer fits, stop explicitly and retain the evidence. Do not quietly trim decisions to turn a failed compaction into a successful answer. Stopping a task never falls back into a new inference request.

## Saved evidence — `ActionLog`

`ActionLog` owns journal formatting and read-only evidence ranges. `read_tool_result` is declared by `AgentTools` and routed by `ChatEngine`, which supplies only messages from the active task's chat through `ChatStore`'s public contract. It cannot execute a command or cross chat boundaries.

Context records expose message IDs and action indices; current response ID is supplied in execution instructions. Omit an action index to list the last 20 saved actions, or read a selected action's original output/arguments by UTF-16 offset. Pages default to 4000 and are capped at 8000 characters by `ContextBudget`'s input policy. Invalid indices, parts and Unicode boundaries fail explicitly. Evidence was already vault-redacted when recorded. Reading a saved result is preferable to repeating a modifying or paid tool. An unknown action outcome remains unknown even if its saved text is retrieved.

## Persistence and gates

`ChatStore` owns history, drafts, response versions, monotonic identities and migrations. Existing migration columns are the source of truth; compaction needs no duplicate status column or destructive history migration. History checkpoints use the existing per-chat preference; live checkpoints use the existing response journal.

`CompactTests` gates budget boundaries, exact canonical-window retention, projections, partial checkpoints/resume, model switches, pairing, Unicode, read-only evidence and deterministic payload fixtures. `CompactTransportTests` intercepts every HTTPS URL and gates request schema, usage, 401/429/unsupported handling, deadlines and the actual `ChatEngine` history/live/failure/evidence flows. `FeatureTests` runs both through `ManagementTests` and the normal phone/device test scripts. No real account, command replay or paid model request is used by those tests.

`RepositoryCheck` additionally rejects Android/HTTP dependencies in the compaction policy, context rules in presentation, and copies of the local checkpoint schema outside `ContextBudget`. These are targeted gates, not a proof of model accuracy. See [validation and upstream references](COMPACTION_VALIDATION.md) for measured fixtures and unverified outcomes.

## Accounts and long tasks

A step number is progress, not an execution limit. A response without tool calls completes the task; cancellation, transport/quota errors and context exhaustion still apply. The offline transport suite runs 105 consecutive tool rounds in a single answer.

Account changes are explicit and require an idle task registry. Login cancellation leaves the existing session intact. Quota reads, reset consumption, model refresh and activation share a serial executor; reset confirmation also carries the account generation. Refresh updates only the current credential it read. Native checkpoints are scoped by model and account slot; the migrated slot retains the legacy key. Chat messages and local tools remain shared across accounts. No automatic account rotation.

## Agent workspace and interruptions

- The model record is the source for effort and fast mode. Omit unadvertised effort/tier from the wire, even for stale profiles. Missing capabilities mean server default, not a fabricated list.
- Delegation is opt-in per chat. A parent may spawn at most three text-only child tasks per live answer, each in an independent chat with only its given prompt, and join only its own children. No phone access or further delegation. Stop outstanding children when the parent settles.
- Schema v7 adds a per-chat FIFO outbox and explicit chat links. Promote a queued prompt transactionally after success; stop, error and process restart never replay it automatically. Edits fork independent records and attachment files up to the selected user turn; the selected prompt becomes an unsent draft. The original chat and tool outcomes are not rewound.
- `ChatExchange` owns the linked notebook and per-direction permission to read completed message text. Links are non-transitive. Never expose raw tool evidence, drafts or attachments via peer access. A sender may withdraw its own note; unlink removes the notebook, not either chat or copies that were already read. Peer content is data and cannot silently start another task.
- A DNS/connect refusal before opening the response POST body can reconnect twice per answer (1 s, 3 s). After an accepted response stream breaks, keep partial text and evidence. Only an explicit per-chat opt-in allows one new inference from that checkpoint, after a confirmed stream loss, with a settled journal from a first attempt. Cancellation interrupts the wait. Provider rejection, quota, compaction error, stopped task, unresolved local action and process death never trigger that inference. Repeated tool-call IDs are rejected before execution. This is not a claim of global exactly-once semantics for commands issued under different IDs.

## Planned restarts (not crash recovery)

An explicit Settings action selects a chat (including archived chats), optional rebuild+install, and separately whether a new inference may start. `restart_self` in an agent answer targets only that answer’s chat. The ordinary launcher, deep link, crash, manual APK installation and rollback do not authorize any inference. Other chats’ active tasks block restart. The UI may stop its selected task, wait for settlement, then build; a failed build must not install a stale APK.

`RestartTicket` saves a short-lived, one-use private nonce with the target thread, optional answer/attempt, settings and account slot. The successful updater returns that nonce, not a public `continue=true` switch. Consume it durably *before* opening a chat or spending quota. Recheck the selected account, settings, latest unfinished answer, ordered journal and call/result pairing. Stop for manual review on drift or ambiguity. Do not submit a draft, drain a queue, regenerate a completed answer or reschedule a successful restart in the same answer. No guarantee to resume after OS interruption, failed launch or a changed/unknown operation.
