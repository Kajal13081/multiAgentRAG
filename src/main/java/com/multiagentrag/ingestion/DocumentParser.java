package com.multiagentrag.ingestion;

import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Extracts plain text from documents using Apache Tika.
 * Supports PDF, DOCX, HTML, Markdown, plain text, and more out of the box.
 */
@Component
public class DocumentParser {

    private final Tika tika = new Tika();

    /**
     * Parses an InputStream to plain text. The filename hint helps Tika detect MIME type.
     */
    public String parse(InputStream inputStream, String filename) throws IOException, TikaException {
        return tika.parseToString(inputStream);
    }

    /**
     * Parses a file on disk to plain text.
     */
    public String parse(Path path) throws IOException, TikaException {
        return tika.parseToString(path.toFile());
    }

    /**
     * Parses raw bytes to plain text.
     */
    public String parse(byte[] bytes) throws IOException, TikaException {
        return tika.parseToString(new java.io.ByteArrayInputStream(bytes));
    }
}
