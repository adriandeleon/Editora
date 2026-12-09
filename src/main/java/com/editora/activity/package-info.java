/**
 * The Activity view's data, without JavaFX: what Editora's own JVM is using, the processes it started (named
 * from {@link com.editora.process.ProcessRegistry}'s labels), their CPU and memory, the time plugins take, and
 * how late the UI thread answers. Sampled only while an Activity tab is shown; nothing here runs otherwise.
 */
@NullMarked
package com.editora.activity;

import org.jspecify.annotations.NullMarked;
