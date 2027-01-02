package cam72cam.mod.world;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DimensionIdTest {
    @Test
    public void vanillaIdsMatchModernDimensionKeys() {
        Assertions.assertEquals("minecraft:overworld", World.dimensionId(0));
        Assertions.assertEquals("minecraft:the_nether", World.dimensionId(-1));
        Assertions.assertEquals("minecraft:the_end", World.dimensionId(1));
    }

    @Test
    public void customIdsPreserveTheSignedDimensionNumber() {
        Assertions.assertEquals("umc:dim_42", World.dimensionId(42));
        Assertions.assertEquals("umc:dim_-42", World.dimensionId(-42));
    }
}
