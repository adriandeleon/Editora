/**
 * The services of one project folder, apart from any window: {@link com.editora.project.ProjectServices} holds them
 * for one canonical folder and {@link com.editora.project.ProjectServicesRegistry} hands out ref-counted leases on
 * them, so an IDE window and the ADE's agent sessions on the same folder use one set, and a session on a folder no
 * window has open still has one (ADE M2, {@code docs/ade-m2-project-services.md}). No {@code com.editora.ui} here:
 * the window side reaches these through the registry.
 */
@NullMarked
package com.editora.project;

import org.jspecify.annotations.NullMarked;
