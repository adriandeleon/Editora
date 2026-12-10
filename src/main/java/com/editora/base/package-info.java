/**
 * The bottom of the package graph: what the running build is ({@link com.editora.base.AppInfo}, {@link
 * com.editora.base.PautaConformance}) and which operating system it runs on ({@link com.editora.base.Os}). Used
 * from everywhere, so it depends on no other {@code com.editora} package except {@code perf}, which depends on
 * none; {@code ArchitectureTest} keeps it off every package cycle.
 */
@NullMarked
package com.editora.base;

import org.jspecify.annotations.NullMarked;
