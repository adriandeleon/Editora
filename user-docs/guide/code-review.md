---
title: Code review
description: Comment on lines of your repository's files, suggest changes, and answer, resolve or dismiss review threads, in the editor and in diffs.
category: Version control
order: 3
beta: true
---

Editora lets you review code where you read it. A **review thread** is a
comment on one or more lines of a file in a Git repository, with the replies
to it. Threads follow their lines as the file changes, and say when the code
they were about is gone. They are yours and stay on this computer unless you
choose to [keep them in the project](#keeping-threads-in-the-project).

## Commenting on lines

Select the lines (or put the caret on one) and run **Add Review Comment**
(`review.addComment`), from the command palette or the editor's right-click
menu. Write the comment in the box that opens; it is Markdown. **Comment**
saves it.

**Suggest Change** (`review.suggestChange`) starts the comment with the
selected lines in a suggestion block, as on GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Edit the lines inside the block into what they should be. Any comment can
carry a suggestion this way, a reply too.

## Reading and answering a thread

A thread shows as a marker after its last line, like a language server's code
lens: `💬 2 · Use a clearer name.` gives the number of comments and the start
of the first. Click it, or run **Show Review Thread** (`review.showThread`) with
the caret on its lines, to open its card under the lines. The card shows every
comment with its author and time, and what a suggestion proposes. From it you
can:

| Button | What it does |
| --- | --- |
| **Reply** | Adds what you wrote in the box. Replying to a resolved or dismissed thread opens it again. |
| **Resolve** / **Reopen** | Marks the thread done, or not done any more. |
| **Dismiss…** | Closes the thread without acting on it, with the reason you give. The reason is kept. |
| **Apply Suggestion** | Replaces the thread's lines with the latest suggestion, as one edit that Undo takes back, and resolves the thread. Nothing is saved until you save. |
| **Edit** | Changes your latest comment in the thread. |
| **Delete** | Deletes the thread and all its comments, after asking. |

**Next Review Comment** (`review.next`) and **Previous Review Comment**
(`review.previous`) move the caret from thread to thread in the file, and
wrap around at the ends.

![A review thread open over line 50 of Shelf.java: the path and line, the comment Round the subtotal to cents before it goes into total with its author and time, a reply field, and the Reply, Resolve, Dismiss, Apply Suggestion, Fix with Agent, Edit and Delete buttons](/screenshots/docs/review-comment.png "A comment's thread, opened at its line.")

## When the code changes

A thread is anchored to the text of its lines and a little of what surrounds
them, as a [personal note](/docs/bookmarks-notes) is. Edits move its marker
with the lines; when you save, the thread is kept where its lines are now.
When its lines are changed or deleted, the thread is **outdated**: its card
says so, and **Apply Suggestion** is refused, since the lines it would replace
are not there. If the lines come back, an undo or a revert, so does the
thread.

A file you rename or move in the Project tool window takes its threads with it,
and so does a folder. **Save As** makes a copy with no threads of its own: the
original keeps them.

## In a diff

In a side-by-side diff whose side is your file as it is on disk (a file
compared with HEAD, a branch or a revision, or a working-tree change), that
side's gutter marks the lines with a thread. A click on the mark opens the
file at the thread with its card. **Add Review Comment** and **Suggest
Change** work there too, with the caret or the selection on your file's side.

## Reviewing several files

A review of several files (**Review Working Changes**, **Review Staged
Changes**, a stash, two revisions or a patch file) lists them by kind: source
first, then tests, configuration, docs, and generated files such as lock files
and minified or built output. Within source and within tests, a file that
another file of the review uses comes before that file, so you read what is
used before what uses it: a file counts as used when another names it (its file
name without the extension, as a whole word). Plain text files and files whose
names are shorter than three characters are left out of this, and files that
use each other, or nothing, keep their order.

Generated files are hidden at first: **Show N generated files** under the list
brings them back, dimmed, and **Hide generated files** hides them again. A review
of nothing but generated files shows them all. When the review has more than one
kind, a small heading marks where each kind starts.

**Diff: Ask Agent for a Review Walkthrough** sends the review's diffs, in that
order, to the [AI Agent](/docs/ai) and asks what the change does, where it is
most likely wrong, and in what order to read it. The agent is asked not to
change any file. When the AI Agent is off but AI Actions are on, the same
walkthrough is written by AI Actions instead; with both off, the status bar
says what to turn on. Up to 80,000 characters of diff are sent; the prompt says
how many files were left out.

**Diff: Review Walkthrough with AI Actions** always uses AI Actions (the
provider and model in Settings → AI Actions): the walkthrough streams into a new
`walkthrough.md` tab shown as a Markdown preview, like **AI: Explain
Selection**, and ends with the provider and model that wrote it.

## Viewed files

A review of several files (**Review Working Changes**, **Review Staged
Changes**, a stash or two revisions) has a box by each file to mark it viewed,
and counts the files viewed so far. Marking the file you are reading moves on
to the next one you have not viewed. **Diff: Mark File in Review Viewed**
does the same from the keyboard.

The marks are kept per repository in Editora's config folder, never in the
project, so a review you open again remembers them. A file whose diff changed
since you marked it shows as not viewed again. For pull requests, see
[GitHub](/docs/github): their marks are GitHub's.

## The Review Comments window

**Tool Window: Review Comments** (`tool.reviews`) lists the threads of the
active file's repository, by file. Type to filter by path, text or author.
**Resolved and dismissed** shows those too. **Enter** or a double click opens
a thread at its lines with its card, **Delete** deletes it, and each row's
menu has **Open**, **Resolve** or **Reopen**, and **Delete**.

![Shelf.java with a comment marker and its first words at the end of line 50, and the Review Comments window on the right listing that open thread under its file, with a filter field and a Resolved toggle](/screenshots/docs/review-comments-window.png "The Review Comments window lists the project's threads by file.")

## Agents

An agent connected over [MCP](/docs/mcp#review-comments), such as Claude Code,
can read the threads, add its own on lines it reviewed, reply, and resolve a
thread once it has done what the thread asks, with a note that says so. Its
comments carry its name; a finding it marks with a severity shows that first,
`◆ IMPORTANT · Off by one`, and its card says the category. You answer, resolve
or dismiss them as any other thread.

In Claude Code, `/mcp__editora__review_changes` asks it to review your
uncommitted changes and leave its findings here, and
`/mcp__editora__fix_open_comments` asks it to work through the open threads
(see [MCP prompts](/docs/mcp#prompts)).

## Findings

A finding is a thread an agent marked with a severity: blocker, important,
minor or nit. **Findings** in the Review Comments window
(`review.toggleFindings`) lists only those, of every file together, the most
severe first. Each row's menu, like the card, has:

| Row | What it does |
| --- | --- |
| **Fix with Agent** | Sends the [AI Agent](/docs/ai#ai-agent) panel what to fix: the file and its lines as they are now, every comment, and the suggestion if there is one. Resolve the thread once it is done. |
| **Copy Fix Prompt** | Copies the same text, to paste into an agent in a terminal, such as Claude Code. It includes the thread's id, so an agent with Editora's MCP tools can resolve the thread itself. |
| **Dismiss…** | Closes the finding with your reason. |

**Fix Review Thread with Agent** (`review.fixWithAgent`) and **Copy Fix
Prompt** (`review.copyFixPrompt`) do the same for the thread at the caret.
They work on any thread, a comment of yours too.

A dismissed finding stays dismissed: an agent that tries to add a finding on
the same lines again is refused and told your reason.

### Sending all your comments at once

**Send Review Comments to Agent** (`review.sendWaitingToAgent`, under AI →
Review with Agent, and **Send to Agent** at the top of the Review Comments window) sends the AI
Agent every open thread of the repository you are reviewing whose last word is
yours, in one message, file by file and line by line. Comment on the lines of a
diff as you read it, then send them all: the agent's fixes come back as its
next turn, which you review like any other. The button counts the threads
waiting. Each thread is sent once; reply to it (after the agent answered, say)
and it waits again. An agent's own finding is not sent back to it until you
reply. Resolve each thread once it is done.

## Keeping threads in the project

Threads are kept in `reviews.json` in Editora's
[config folder](/docs/configuration), per repository: private to you and this
computer. Turn on **Settings → Git → Keep review comments in the project** to
keep each repository's threads in its own `.editora/reviews.json` instead,
which you can commit and share. Threads already written stay where they were
written.

Every window shares one copy of a repository's threads. When the file changes
on disk (a pull, a branch switch, a teammate's commit), your changes are merged
into it thread by thread and comment by comment, so neither side's are lost. If
the file cannot be read, for example because a merge left conflict markers in
it, or a newer Editora wrote it, Editora never writes over it: the status bar
says why, your new comments are kept in memory, and they are added to the file
once it can be read again (the next time you open one of the repository's
files).
