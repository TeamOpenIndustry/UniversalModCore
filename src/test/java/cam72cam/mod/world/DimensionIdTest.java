package cam72cam.mod.world;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DimensionIdTest {
    @Test
    public void vanillaIdsMatchModernDimensionKeys() {
        assertEquals("minecraft:overworld", World.dimensionId(0));
        assertEquals("minecraft:the_nether", World.dimensionId(-1));
        assertEquals("minecraft:the_end", World.dimensionId(1));
    }

    @Test
    public void customIdsPreserveTheSignedDimensionNumber() {
        assertEquals("umc:dim_42", World.dimensionId(42));
        assertEquals("umc:dim_-42", World.dimensionId(-42));
    }
}
