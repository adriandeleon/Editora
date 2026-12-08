---
title: GitLab (alpha)
description: "Merge requests, issues and pipelines through your own glab CLI: review, check out, create, approve, comment, and read failed jobs."
category: Version control
order: 4
---

> **Alpha.** The GitLab integration is new and has rough edges. It is **off by
> default**: turn it on in **Settings → Version Control → GitLab** (marked
> *Alpha*) or with **GitLab: Toggle Support** (`view.toggleGitlab`).

Editora talks to GitLab through the [`glab` CLI](https://gitlab.com/gitlab-org/cli)
you already have installed and signed in. **Editora never handles a token.** It
shells out to `glab`, as the [GitHub integration](/docs/github) does to `gh`, so
gitlab.com and self-managed GitLab instances both work, with no host
configuration of its own.

It works like the GitHub integration, with GitLab's words: a **merge request**
where GitHub has a pull request, a **pipeline** where GitHub has a workflow run,
and the head pipeline's **jobs** where GitHub has checks. Everything below that
is not described here works as the [GitHub page](/docs/github) says.

Once it's on, it stays invisible until all of these are true:

1. [Git support](/docs/git) is on.
2. `glab` is on your `PATH` (or its location is set in **glab command / path** on
   the Settings page, or with **GitLab: Set glab Command…**, `gitlab.setCommand`).
3. `glab` is signed in (`glab auth status`).
4. One of the repository's remotes points at a GitLab host: a host with `gitlab`
   in its name, or any host `glab` has an account on.
5. The repository has an open merge request, an open issue, or a pipeline.

If any of those fail, the GitLab tool window and status-bar indicator don't
appear, and each command reports the reason.

## Signing in

Authentication happens outside the editor. Run:

```bash
glab auth login
```

For a self-managed instance, add `--hostname gitlab.example.com`. Then run
**GitLab: Refresh** (`gitlab.refresh`), or just use any GitLab command: a
command that finds `glab` missing or signed out checks again.

## The GitLab tool window

**Tool Window: GitLab** (`tool.gitlab`) opens a window like the GitHub one, with
four segments:

- **Merge Requests**: double-click (or **Review Diff**) opens the merge request in
  a review tab; **Check Out** runs `glab mr checkout`.
- **Issues**: opens in the browser.
- **Pipelines**: **View Failure Log** prints the log of the pipeline's failed jobs
  (not the ones allowed to fail) in the Output console's CI tab; **Retry Failed
  Jobs** retries its failed and cancelled jobs; **Run Again** starts a new
  pipeline on the same branch or tag; **Cancel Pipeline** asks first. A pipeline
  waiting for a manual job is shown as waiting; it is started on GitLab.
- **To-Do List**: your GitLab to-do items for this project; see
  [The To-Do List](#the-to-do-list).

The state filter, **Mine** (the merge requests and issues you opened), the
filter box, its search of GitLab, and **load more** work as on GitHub.

## The To-Do List

The **To-Do List** segment (**GitLab: Show To-Do List**,
`gitlab.showNotifications`, also in Git ▸ GitLab) is GitLab's counterpart of
GitHub's notifications. It lists your to-do items for this project only
(`glab api todos?project_id=:id`), newest first; those of other projects stay
on GitLab. Each row shows a dot while the item is pending, what it is about
(merge request, issue, commit, epic, design, alert, …), its title, why it was
made (review requested, assigned, mentioned, addressed to you, pipeline failed,
approval required, can't be merged, added by you, …) and how long ago it
changed. The state chooser switches between **Pending** and **All**, which also
lists the ones already done.

Double-click or `Enter` opens the item: a merge request opens its review tab, as
its row in Merge Requests does, and anything else opens on GitLab in your
browser. Opening a pending item marks it done on GitLab. The row menu offers
**Mark as Done**, open on GitLab, and copy URL.

- **GitLab: Mark Selected To-Do Item as Done** (`gitlab.markNotificationRead`)
  marks the selected item done without opening it.
- **GitLab: Mark All To-Do Items of This Project as Done**
  (`gitlab.markAllNotificationsRead`) marks this project's pending items done,
  one at a time, then lists them again. GitLab's own "mark all as done" would
  also mark every other project's items done, so it isn't used. An item that
  arrives while this runs is left pending.

The To-Do List needs a `glab` token with the `api` scope. When GitLab refuses
the token for its scope, the segment says so; sign in again with `glab auth login`
using such a token. Any other refusal (a project you can't see, a blocked
account) is shown as GitLab gives it. Editora doesn't poll for to-do items or show a badge for them.

## A pipeline's jobs and artifacts

A pipeline's row menu also has **Show Jobs…** and **Download Artifacts…**, for
any pipeline, whatever its state. They're in the palette as **GitLab: Show Jobs
of Selected Pipeline** (`gitlab.showRunJobs`) and **GitLab: Download Artifacts of
Selected Pipeline** (`gitlab.downloadRunArtifacts`).

**Show Jobs…** lists the pipeline's jobs, each with its stage, its state and how
long it ran (or *running*, *not started*). Pick one to see its **whole log** in
the CI tab, as it is at that moment, with the same clickable stack frames and
3,000-line tail as a failure log. It's the way into a job that passed, or a job of
a pipeline still going. A retried job is shown once, as its latest try.

**Download Artifacts…** lists the pipeline's jobs that kept an artifacts archive,
each named by its job and shown with the archive's size. Pick one and choose a
folder: Editora downloads that job's archive (`glab api
projects/:fullpath/jobs/<id>/artifacts`) and unpacks it there, into a folder of
the job's name, and the status bar says where. The archive is fetched by the
job's id, so it's always this pipeline's job, not the latest one of that name on
the branch. An archive with an entry that would land outside that folder (a
`../` path, an absolute path, or a path through a symbolic link) is refused
whole, and nothing is unpacked. An archive past its expiry date is listed as
*expired* and isn't downloaded, since GitLab no longer has its files.

## Reviewing a merge request

The review tab shows the merge request's description and changed files, read
from the GitLab API. **Submit review…** offers **Comment** and **Approve** (GitLab
has no "request changes" review an API client can send). A review from the tab
is pinned to the head commit it loaded: line comments you drafted in its file
diffs are sent as diff discussions on those lines, then the comment, then the
approval, which GitLab refuses if new commits were pushed meanwhile. When the
head has moved before you submit, nothing is sent and the status line says to
refresh.

Diff discussions already on the merge request are marked on their lines, with
**Reply** and **Resolve** / **Reopen**. A discussion placed on an earlier head is
listed as outdated, with its original line.

GitLab keeps no per-user "viewed" mark that `glab` can read, so the review tab
has no **Viewed** boxes and no **Changes since your last review** link.

## Pipeline status in the status bar

On a branch with an open merge request, the status bar shows its head
pipeline's jobs, rolled up as on GitHub (✓, ✗ or ○ with the counts), and polls
while one is pending. Merge requests are written as GitLab writes them
(`!12`), here and everywhere else in Editora. Click it (or run **GitLab: Show Merge Request Checks**,
`gitlab.showChecks`) for the list of jobs, with a link to each and the log of a
failed one.

## Creating a merge request

**GitLab: Create Merge Request…** (`gitlab.createPr`) opens the same form as on
GitHub, filled from the branch's commits and the project's default template
(`.gitlab/merge_request_templates/Default.md`). The target branch, draft,
reviewers, assignees and labels go to `glab mr create`; the description goes on
its standard input.

## Open on GitLab

**GitLab: Open File on GitLab** (`gitlab.openOnGitLab`) opens the active file at
the caret line on the current branch.

## Known limits of the alpha

- The texts outside English were adapted from the GitHub ones and need a native
  speaker's review.
- A merge request in a project whose instance is reached on a non-default port
  is reviewed through the remote `glab` picks, not the merge request's own
  address.
- A GitLab instance installed under a sub-path (`example.com/gitlab/…`) is not
  supported for reviews yet.
