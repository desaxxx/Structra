package com.desoi.structra.command;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CommandArgsTest {

    private static final Set<String> VALUED = Set.of("--rotate");
    private static final Map<String, String> ALIASES = Map.of("-r", "--rotate");

    private static CommandArgs parse(String... args) {
        return CommandArgs.from(args, VALUED, ALIASES);
    }

    @Test
    void positionalArgumentsKeepTheirOrder() {
        CommandArgs parsed = parse("paste", "house", "100");
        assertEquals(List.of("paste", "house", "100"), parsed.args());
        assertTrue(parsed.flags().isEmpty());
        assertTrue(parsed.missingValues().isEmpty());
    }

    @Test
    void booleanFlagsAreRemovedFromPositionalsWhereverTheyAppear() {
        CommandArgs parsed = parse("paste", "--skipHistory", "house", "100");
        assertEquals(List.of("paste", "house", "100"), parsed.args());
        assertTrue(parsed.has("--skipHistory"));
        assertNull(parsed.value("--skipHistory"));
    }

    @Test
    void valuedFlagConsumesNextToken() {
        CommandArgs parsed = parse("paste", "house", "--rotate", "90", "100");
        assertEquals(List.of("paste", "house", "100"), parsed.args());
        assertEquals("90", parsed.value("--rotate"));
    }

    @Test
    void valuedFlagAcceptsInlineValue() {
        CommandArgs parsed = parse("paste", "house", "--rotate=180");
        assertEquals("180", parsed.value("--rotate"));
        assertEquals(List.of("paste", "house"), parsed.args());
    }

    @Test
    void aliasResolvesToCanonicalName() {
        assertEquals("270", parse("paste", "house", "-r", "270").value("--rotate"));
        assertEquals("90", parse("paste", "house", "-r=90").value("--rotate"));
        assertFalse(parse("paste", "house", "-r", "270").flags().containsKey("-r"));
    }

    @Test
    void flagNamesAreCaseInsensitive() {
        CommandArgs parsed = parse("paste", "house", "--SKIPHISTORY", "--Rotate", "90");
        assertTrue(parsed.has("--skipHistory"));
        assertEquals("90", parsed.value("--rotate"));
    }

    @Test
    void negativeNumbersArePositional() {
        CommandArgs parsed = parse("pos1", "-5", "64", "-120", "world");
        assertEquals(List.of("pos1", "-5", "64", "-120", "world"), parsed.args());
        assertTrue(parsed.flags().isEmpty());
    }

    @Test
    void valuedFlagCanTakeNegativeNumber() {
        CommandArgs parsed = CommandArgs.from(new String[]{"x", "--offset", "-5"}, Set.of("--offset"), Map.of());
        assertEquals("-5", parsed.value("--offset"));
        assertEquals(List.of("x"), parsed.args());
    }

    @Test
    void valuedFlagAtTheEndIsMissingItsValue() {
        CommandArgs parsed = parse("paste", "house", "--rotate");
        assertEquals(List.of("--rotate"), parsed.missingValues());
        assertFalse(parsed.has("--rotate"));
    }

    @Test
    void valuedFlagDoesNotSwallowNextFlag() {
        CommandArgs parsed = parse("paste", "house", "-r", "--skipHistory");
        assertEquals(List.of("--rotate"), parsed.missingValues());
        assertTrue(parsed.has("--skipHistory"));
    }

    @Test
    void emptyInlineValueIsMissing() {
        assertEquals(List.of("--rotate"), parse("paste", "house", "--rotate=").missingValues());
    }

    @Test
    void loneDashIsPositional() {
        assertEquals(List.of("a", "-"), parse("a", "-").args());
    }

    @Test
    void unknownFlagsAreBoolean() {
        CommandArgs parsed = parse("paste", "house", "--whatever", "100");
        assertTrue(parsed.has("--whatever"));
        assertEquals(List.of("paste", "house", "100"), parsed.args());
    }

    @Test
    void argWithDefault() {
        CommandArgs parsed = parse("paste", "house");
        assertEquals("house", parsed.arg(1));
        assertNull(parsed.arg(2));
        assertEquals("50", parsed.arg(2, "50"));
        assertEquals(2, parsed.size());
    }
}
