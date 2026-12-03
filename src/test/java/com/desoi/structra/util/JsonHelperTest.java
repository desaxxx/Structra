package com.desoi.structra.util;

import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.POJONode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class JsonHelperTest {

    @TempDir
    Path dir;

    private static ObjectNode node(String key, int value) {
        ObjectNode node = JsonHelper.OBJECT_MAPPER.createObjectNode();
        node.put(key, value);
        return node;
    }

    private String[] fileNames() {
        String[] names = dir.toFile().list();
        assertNotNull(names);
        return names;
    }

    @Test
    void deserializeLocationReturnsNullForANullNode() {
        assertNull(JsonHelper.deserializeLocation(NullNode.getInstance()));
    }

    @Test
    void writeAtomicallyCreatesTheFile() throws IOException {
        File file = dir.resolve("a.structra").toFile();
        JsonHelper.writeAtomically(file, node("Version", 2));

        assertEquals(node("Version", 2), JsonHelper.OBJECT_MAPPER.readTree(file));
        assertArrayEquals(new String[]{"a.structra"}, fileNames(), "no temporary file is left behind");
    }

    @Test
    void writeAtomicallyReplacesExistingContent() throws IOException {
        File file = dir.resolve("a.structra").toFile();
        Files.writeString(file.toPath(), "{\"Old\":1,\"Padding\":\"" + "x".repeat(1000) + "\"}");

        JsonHelper.writeAtomically(file, node("New", 2));

        assertEquals(node("New", 2), JsonHelper.OBJECT_MAPPER.readTree(file));
        assertArrayEquals(new String[]{"a.structra"}, fileNames());
    }

    @Test
    void failedWriteKeepsTheOldFileAndLeavesNoTemporaryFile() throws IOException {
        File file = dir.resolve("a.structra").toFile();
        JsonHelper.writeAtomically(file, node("Old", 1));

        ObjectNode broken = JsonHelper.OBJECT_MAPPER.createObjectNode();
        broken.set("Broken", new POJONode(new Object() {
            @SuppressWarnings("unused")
            public String getValue() {
                throw new IllegalStateException("serialization fails");
            }
        }));

        assertThrows(IOException.class, () -> JsonHelper.writeAtomically(file, broken));
        assertEquals(node("Old", 1), JsonHelper.OBJECT_MAPPER.readTree(file), "old content is untouched");
        assertArrayEquals(new String[]{"a.structra"}, fileNames());
    }
}
