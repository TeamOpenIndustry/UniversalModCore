package cam72cam.mod;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.*;

public class PlayerCommandTest {
    @Test
    public void acceptsCommandsWithoutRewritingTheirArguments() {
        assertTrue(MinecraftClient.isPlayerCommand("/tp -12 ~ 34"));
        assertTrue(MinecraftClient.isPlayerCommand("/example:route station 2"));
        assertTrue(MinecraftClient.isPlayerCommand("//wand"));
    }

    @Test
    public void rejectsNonCommandsBeforeAccessingTheClient() {
        for (String input : new String[]{null, "", "hello", "tp 1 ~ 2", " /tp", "/", "/ tp", "/\u3000", "/tp\n/say hi", "/say \u00a7c"}) {
            assertThrows(IllegalArgumentException.class, () -> MinecraftClient.sendPlayerCommand(input));
        }
    }

    @Test
    public void rejectsCommandsThatWouldBeTruncated() {
        String limit = "/say " + String.join("", Collections.nCopies(251, "x"));
        assertTrue(MinecraftClient.isPlayerCommand(limit));
        assertFalse(MinecraftClient.isPlayerCommand(limit + "x"));
    }
}
