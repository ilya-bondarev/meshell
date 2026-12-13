# Compaction validation

## External contract

The [OpenAI compaction guide](https://developers.openai.com/api/docs/guides/compaction) requires a fitting input window and returns a canonical replacement. Keep that replacement intact, including retained messages and encrypted compaction items.

The standalone request uses `model`, `input`, `instructions` and reads `output`; see the [Codex standalone client](https://github.com/openai/codex/blob/rust-v0.114.0/codex-rs/codex-api/src/endpoint/compact.rs). It is not an ordinary streaming request. MeShell uses this explicit endpoint to persist a covered history prefix; it does not assume support for server-side streaming compaction.

## Checks worth keeping

- `CompactTests`: preserve the original journal, resume from a completed prefix, reject unusable external replacements and avoid committing after cancellation. Also covers saved evidence and Unicode range boundaries.
- `CompactTransportTests`: exercise the actual HTTP contract and engine handoff with intercepted HTTPS, isolated credentials and a temporary database. No live account or inference is involved.
- `RepositoryCheck`: enforce the existing policy/storage/presentation boundaries and the single checkpoint-schema owner.

`tests/run_phone.sh` compiles current sources before running the suite. The Verify workflow runs Android integration tests. Test counts, fixture token-reduction percentages and historical build transcripts are not acceptance criteria; an implementation can shrink a context by deleting the very fact the task needs.

## Limits

Offline fixtures do not measure semantic recall, live latency, endpoint availability or billing. Compaction is lossy. The saved journal and read-only evidence access are recovery mechanisms, not a guarantee of lossless model memory.

The current turn stays outside history compaction. The preceding turn is protected unless automatic recovery needs it to fit the final request. Multi-part summaries and replacement of a valid but too large native output can require additional model calls. Oversized inputs fail explicitly when the permitted projection cannot fit. Capture limits and already-truncated old journals cannot be repaired by rereading them. Saved-result text retrieval does not restore screenshot pixels.

Request deadlines disconnect stalled connections; they are not hard real-time guarantees for an entire multi-batch task. Interruption before a durable commit may lose the in-flight batch and never triggers automatic replay.
