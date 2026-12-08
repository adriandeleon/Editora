package com.editora.lsp;

import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonElement;
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest;
import org.eclipse.lsp4j.services.LanguageServer;

/**
 * The standard language-server surface plus the JDT LS (and Spring Boot server) requests Editora invokes directly.
 *
 * <p>Registering these methods on the LSP4J launcher is required even though calls are issued through its
 * raw endpoint. LSP4J uses the method registry to deserialize responses; an unknown method's non-null JSON
 * result is otherwise converted to {@code null} during response dispatch.
 */
interface JdtLanguageServer extends LanguageServer {

    @JsonRequest("java/classFileContents")
    CompletableFuture<JsonElement> classFileContents(Object params);

    @JsonRequest("java/checkToStringStatus")
    CompletableFuture<JsonElement> checkToStringStatus(Object params);

    @JsonRequest("java/checkHashCodeEqualsStatus")
    CompletableFuture<JsonElement> checkHashCodeEqualsStatus(Object params);

    @JsonRequest("java/checkConstructorsStatus")
    CompletableFuture<JsonElement> checkConstructorsStatus(Object params);

    @JsonRequest("java/listOverridableMethods")
    CompletableFuture<JsonElement> listOverridableMethods(Object params);

    @JsonRequest("java/generateToString")
    CompletableFuture<JsonElement> generateToString(Object params);

    @JsonRequest("java/generateHashCodeEquals")
    CompletableFuture<JsonElement> generateHashCodeEquals(Object params);

    @JsonRequest("java/generateConstructors")
    CompletableFuture<JsonElement> generateConstructors(Object params);

    @JsonRequest("java/addOverridableMethods")
    CompletableFuture<JsonElement> addOverridableMethods(Object params);

    @JsonRequest("java/buildWorkspace")
    CompletableFuture<JsonElement> buildWorkspace(Object params);

    @JsonRequest("java/organizeImports")
    CompletableFuture<JsonElement> organizeImports(Object params);

    @JsonRequest("java/resolveUnimplementedAccessors")
    CompletableFuture<JsonElement> resolveUnimplementedAccessors(Object params);

    @JsonRequest("java/generateAccessors")
    CompletableFuture<JsonElement> generateAccessors(Object params);

    @JsonRequest("java/checkDelegateMethodsStatus")
    CompletableFuture<JsonElement> checkDelegateMethodsStatus(Object params);

    @JsonRequest("java/generateDelegateMethods")
    CompletableFuture<JsonElement> generateDelegateMethods(Object params);

    @JsonRequest("java/checkExtractInterfaceStatus")
    CompletableFuture<JsonElement> checkExtractInterfaceStatus(Object params);

    @JsonRequest("java/getRefactorEdit")
    CompletableFuture<JsonElement> getRefactorEdit(Object params);

    @JsonRequest("java/getChangeSignatureInfo")
    CompletableFuture<JsonElement> getChangeSignatureInfo(Object params);

    @JsonRequest("java/getMoveDestinations")
    CompletableFuture<JsonElement> getMoveDestinations(Object params);

    @JsonRequest("java/move")
    CompletableFuture<JsonElement> move(Object params);

    @JsonRequest("java/searchSymbols")
    CompletableFuture<JsonElement> searchSymbols(Object params);

    @JsonRequest("java/inferSelection")
    CompletableFuture<JsonElement> inferSelection(Object params);

    /** The clean-ups in {@code java.cleanup.actions} for one document: a {@code WorkspaceEdit}. */
    @JsonRequest("java/cleanup")
    CompletableFuture<JsonElement> cleanup(Object params);

    /**
     * Links of a {@code type} from a position, {@code superImplementation} for Go to Super Method: a list of
     * {@code {uri, range, displayName, kind}}. Undeclared, its answer reached the session as null.
     */
    @JsonRequest("java/findLinks")
    CompletableFuture<JsonElement> findLinks(Object params);

    /**
     * The Spring Boot server's beans of a project ({@link SpringBootBeans#REQUEST}), for the Map's Spring layer and
     * the {@code spring_*} tools. Undeclared, every answer reached the session as null: the Map never had beans.
     */
    @JsonRequest(SpringBootBeans.REQUEST)
    CompletableFuture<JsonElement> springIndexBeans(Object params);
}
