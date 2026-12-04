package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The file name Save Response offers: the URL's own file name when it has one, else "response" and the type's. */
class HttpResponseSaveNameTest {

    @Test
    void aUrlThatNamesAFileKeepsItsName() {
        assertEquals("logo.png", HttpResponseActions.saveName("https://example.com/img/logo.png", ".bin"));
        assertEquals(
                "data.tar.gz",
                HttpResponseActions.saveName("https://example.com/dl/data.tar.gz?token=1#frag", ".bin"),
                "the query and the fragment are not part of the name");
        assertEquals("report-2026.csv", HttpResponseActions.saveName("http://h/reports/report-2026.csv#top", ""));
    }

    @Test
    void aUrlWithNoFileNameGetsResponseAndTheContentTypesExtension() {
        assertEquals("response.json", HttpResponseActions.saveName("https://api.example.com/users/42", ".json"));
        assertEquals(
                "response.json",
                HttpResponseActions.saveName("https://api.example.com/", ".json"),
                "a trailing slash names no file");
        assertEquals(
                "response.html",
                HttpResponseActions.saveName("https://example.com", ".html"),
                "the host alone is not a file name, though it has dots");
        assertEquals(
                "response.txt",
                HttpResponseActions.saveName("https://example.com/v1/items?page=2", ""),
                "no known extension: plain text");
        assertEquals("response.txt", HttpResponseActions.saveName(null, null));
        assertEquals(
                "response.xml",
                HttpResponseActions.saveName("https://example.com/a/file.toolongextension", ".xml"),
                "more than eight characters after the dot is not an extension");
    }
}
