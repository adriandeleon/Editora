/**
 * Objectives: a durable engineering contract above the agent's chats (docs/design/ade/gap-analysis.md). An {@link
 * com.editora.objective.Objective} holds an outcome, acceptance criteria, a policy, a validated state ({@link
 * com.editora.objective.ObjectiveTransitions}) and the ids of the chats that work on it (its runs). The store keeps an
 * index and an append-only, sequenced event log per objective ({@link com.editora.objective.ObjectiveStore}).
 *
 * <p>Pure: no JavaFX and no other Editora package but {@code io}, {@code config} and {@code process}. Chats are named
 * by id only; {@code com.editora.ui} maps their status onto {@link com.editora.objective.RunStatus}. An experiment on
 * branch {@code exp/ade-objectives}, reached only from the ADE when {@code -Deditora.adeObjectives=true}.
 */
@NullMarked
package com.editora.objective;

import org.jspecify.annotations.NullMarked;
