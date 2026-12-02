package com.desoi.structra.service.entityhandler;

import com.desoi.structra.command.CommandArgs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EntityOptionsTest {

    private static EntityOptions from(String... args) {
        return EntityOptions.from(CommandArgs.from(args));
    }

    @Test
    void allAllowsDecorationsAndOthers() {
        assertTrue(EntityOptions.ALL.allows(EntityCategory.DECORATIVE));
        assertTrue(EntityOptions.ALL.allows(EntityCategory.OTHER));
    }

    @Test
    void noneAllowsNothing() {
        assertFalse(EntityOptions.NONE.allows(EntityCategory.DECORATIVE));
        assertFalse(EntityOptions.NONE.allows(EntityCategory.OTHER));
    }

    @Test
    void ignoredIsNeverAllowed() {
        assertFalse(EntityOptions.ALL.allows(EntityCategory.IGNORED));
        assertFalse(new EntityOptions(true, true).allows(EntityCategory.IGNORED));
    }

    @Test
    void noFlagsMeansAll() {
        assertEquals(EntityOptions.ALL, from("write", "house"));
    }

    @Test
    void skipDecorationsKeepsOthers() {
        assertEquals(new EntityOptions(false, true), from("write", "house", "--skipDecorations"));
    }

    @Test
    void skipEntitiesKeepsDecorations() {
        assertEquals(new EntityOptions(true, false), from("write", "house", "--skipEntities"));
    }

    @Test
    void bothFlagsMeansNone() {
        assertEquals(EntityOptions.NONE, from("paste", "--skipEntities", "house", "--skipDecorations"));
    }

    @Test
    void flagsAreCaseInsensitive() {
        assertEquals(EntityOptions.NONE, from("paste", "house", "--SKIPENTITIES", "--skipdecorations"));
    }
}
