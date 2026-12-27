package cam72cam.mod;


import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Collections;


public class PlayerCommandTest {
    @Test
    public void acceptsCommandsWithoutRewritingTheirArguments() {
        Assertions.assertTrue(MinecraftClient.isPlayerCommand("/tp -12 ~ 34"));
        Assertions.assertTrue(MinecraftClient.isPlayerCommand("/example:route station 2"));
        Assertions.assertTrue(MinecraftClient.isPlayerCommand("//wand"));
    }

    @Test
    public void rejectsNonCommandsBeforeAccessingTheClient() {
        for (String input : new String[]{null, "", "hello", "tp 1 ~ 2", " /tp", "/", "/ tp", "/\u3000", "/tp\n/say hi", "/say §c"}) {
            Assertions.assertThrows(IllegalArgumentException.class, () -> MinecraftClient.sendPlayerCommand(input));
        }
    }

    @Test
    public void rejectsCommandsThatWouldBeTruncated() {
        String limit = "/say " + String.join("", Collections.nCopies(251, "x"));
        Assertions.assertTrue(MinecraftClient.isPlayerCommand(limit));
        Assertions.assertFalse(MinecraftClient.isPlayerCommand(limit + "x"));
    }
}
