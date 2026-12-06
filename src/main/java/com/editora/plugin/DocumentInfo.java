package com.editora.plugin;

import java.nio.file.Path;

/** Which file a {@link Decorator} is asked about. */
public interface DocumentInfo {

    /**
     * The file. It can be on a remote (SSH) file system: compare {@code path.getFileSystem()} with {@code
     * FileSystems.getDefault()} before {@code toFile()}.
     */
    Path path();

    /** Editora's id for the file's language: {@code "java"}, {@code "css"}, a plugin language's id, {@code "text"}. */
    String languageId();
}
