# Compaction validation

## External contract

The [OpenAI compaction guide](https://developers.openai.com/api/docs/guides/compaction) requires a fitting input window and returns a canonical replacement. Keep that replacement intact, including retained messages and encrypted compaction items.

The standalone request uses `model`, `input`, `instructions` and reads `output`; see the [Codex standalone client](https://github.com/openai/codex/blob/rust-v0.114.0/codex-rs/codex-api/src/endpoint/compact.rs). It is not an ordinary streaming request. MeShell uses this explicit endpoint to persist a covered history prefix; it does not assume support for server-side streaming compaction.

## Limits

Compaction is lossy. The saved journal and read-only evidence access are recovery mechanisms, not a guarantee of lossless model memory.

The current turn stays outside history compaction. The preceding turn is protected unless automatic recovery needs it to fit the final request. Multi-part summaries and replacement of a valid but too large native output can require additional model calls. Oversized inputs fail explicitly when the permitted projection cannot fit. Capture limits and already-truncated old journals cannot be repaired by rereading them. Saved-result text retrieval does not restore screenshot pixels.

Request deadlines disconnect stalled connections; they are not hard real-time guarantees for an entire multi-batch task. Interruption before a durable commit may lose the in-flight batch and never triggers automatic replay.
