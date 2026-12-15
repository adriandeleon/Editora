# Chat message hover row

The AI Agent panel and the ADE transcript put a row under each prompt and each reply, as Claude Code Desktop does:
when the message was sent, then its buttons. The row shows while the pointer is over the message or the keyboard is
in it. It is faded out, never removed, so Tab still reaches its buttons (AGENTUI-7) and a message is as tall hovered
as not: nothing below it moves as the pointer crosses the transcript, and the ADE's virtual flow keeps the heights it
measured.

| Message | Panel | ADE |
| --- | --- | --- |
| Prompt | time, Copy, Edit in the prompt box | time, Copy, Edit in the prompt box, Edit and rerun, ↶ Rewind to here, Fork from here |
| Reply | time, Copy, Open in a new tab | time, Copy |

- **Edit in the prompt box** adds the prompt's text after what is written, never in its place, as the ADE's Fix checks
  draft does. It does not rewind or fork the chat; Rewind to here, Edit and rerun and Fork from here (the ADE,
  [ade-transcript.md](ade-transcript.md#edit-and-rerun-fork-from-here)) are their own buttons.
- **Open in a new tab** gives the reply's Markdown to the panel's `onCodeToTab` (the code blocks' New Tab), as `md`.
  The ADE has no editor of its own, so its replies have none.
- The row is `ChatMessageBar`; the ↶ that floated in the ADE prompt card's corner (U10) moved onto it.

## Times

`TranscriptEvent.UserPrompt` and `TranscriptEvent.AgentText` carry `at`, epoch milliseconds. A view or session that
does not know the time leaves `NOW` (0), and `TranscriptModel.add` stamps it from the model's clock, so every view of
one chat shows the same time. A reply's joined chunks keep the first chunk's time: when the reply began.

`UNKNOWN_TIME` (-1) says the time is not known, and the row shows none:

- an agent's replay of a chat (`session/load`) carries no times. When that replay replaces a transcript that was kept
  (`AgentSession.replaceKeptTranscript`), each replayed prompt takes back the time of the kept prompt with the same
  text, in order (`AgentSession.replayedPromptTime`); replies stay unknown;
- a chat log line written before times were kept.

The ADE chat log (`TranscriptLog`, `sessions/<id>.jsonl`) writes `"at"` on prompt and reply lines when it is known, so
a closed chat opened again keeps its times. The format version stays 1: an older reader ignores the field.

The row reads "today" when it is shown, not when it was built: a message sent today shows its time, an older one its
short date and time (`ChatMessageBar.timeText`, the locale's own forms via `HistoryRowText`). The tooltip and the
screen reader get the full date and time.
