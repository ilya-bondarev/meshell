# Chat Markdown presentation

`MarkdownView` owns block layout and view reuse for assistant messages. `MarkdownInline` owns inline text and span formatting for prose, headings and table cells; callers must not implement their own inline replacements. `MarkdownTables` owns table cell boundaries. User messages and the previous-attempt dialog remain plain text, intentionally outside the assistant Markdown renderer.

This is presentation only: rendering never mutates the stored message or its copy/export source. Fenced code bypasses inline formatting. Inline code is literal, monospaced, smaller and mint on a panel background; matching backtick runs can contain shorter backtick runs. Escaped Markdown punctuation is displayed literally. Bold, italic and strike can contain inline formatting, including links; a link label can contain emphasis or code without creating nested clickable spans. Span ranges use displayed-text offsets, not source offsets. Nesting is bounded; the remaining text stays literal at that boundary.

Only HTTP(S) links receive URL spans. `[label](destination)` displays the formatted label and retains the original destination, including balanced parentheses, query and fragment. Bare HTTP(S) URLs and `<https://example.org>` are clickable too. Sentence punctuation and excess closing brackets are excluded from bare-link targets, not removed from the displayed prose. Unsupported schemes and relative Markdown destinations remain literal. Rendering does not fetch URLs or previews: tapping a mint, underlined link dispatches the Android URL action. Prose, headings and table cells share the same selectable-link configuration; code has no link interaction.

Local destinations get `FileLinkSpan`, never `URLSpan`. Support `file:///`, `sandbox:/`, `meshell://attachment/` and recognized absolute workspace prefixes. Local Markdown paths can contain spaces. A tap shows the destination and explicit actions; it does not automatically read files, execute code or grant access. Resolve local attachments against the active chat and workspace files through `WorkspaceFile`. A Cloud path **never** resolves on the phone. A sandbox path alone is not a download endpoint. Offer copy, Codex navigation or an editable, unsent request for a file. Never derive an authenticated URL from model text.

During streaming, unmatched single backticks and bold asterisks are provisionally closed for display only. Once an unfinished supported Markdown destination is recognizable, only its label is displayed, without a URL span, until the closing parenthesis arrives. Final incomplete syntax stays literal. Final rendering uses the unchanged source. These are the app's supported inline forms, not a full CommonMark implementation (reference links, optional link titles and raw HTML are not parsed).

Selectable text needs a registered Android context for smart selection.

## Image previews

In assistant prose, `MarkdownInline.images` recognizes complete `![label](https://host/path)` destinations allowed by `MediaFetch`. `MarkdownView` places a `MediaView` between adjacent prose blocks without changing the message source. Fenced or inline code and escaped image markers do not create cards. Never interpret a model-supplied path as a local file. Show the host and a separate external link. Only tapping the preview requests an image. Stop outstanding downloads and discard temporary files on detach.

For attached or fetched media, decode a scaled thumbnail or video frame off the UI thread only while visible. Release the frame when scrolled away and reject stale completions. Open the larger image, animation or video only on tap. Local audio uses the same player as voice clips. Saving a copy is a separate explicit action.

## Mathematics

Complete TeX-delimited prose and display blocks use the shared offline `FormulaView` renderer; `FormulaMarkup` protects math before calling `MarkdownInline`, so underscores, braces and matrix separators are not interpreted as Markdown. Multiline display math stays one block, including internal blank lines. Ordinary prose/headings/tables still use their original rendering path; fenced and inline code stay literal. Incomplete streaming math stays literal until closed. The mathematical source and copy/export text are never rewritten. See [mathematics rules](MATH_RULES.md) for supported delimiters, packages and offline restrictions.
