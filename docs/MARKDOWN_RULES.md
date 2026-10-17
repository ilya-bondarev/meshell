# Chat Markdown presentation

`MarkdownView` owns block layout and view reuse for assistant messages. `MarkdownInline` owns inline text and span formatting for prose, headings and table cells; callers must not implement their own inline replacements. `MarkdownTables` owns table cell boundaries.

This is presentation only: rendering never mutates the stored message or its copy/export source. Fenced code bypasses inline formatting. Inline code is literal, monospaced, smaller and mint on a panel background. Bold, italic, strike and HTTP(S) link spans use displayed-text offsets, not source offsets.

During streaming, unmatched single backticks and bold asterisks are provisionally closed for display only. Final rendering uses the unchanged source.

`MarkdownTests` runs in the existing offline Android suite (`tests/run_phone.sh`, also built and executed by Verify). It checks exact visible text and span ranges, including legacy behavior before a rendering change.
