package cam72cam.mod.event;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;

public class WorldDataDirectoryTest {
    @Test
    public void resolvesOneDirectoryPerDimensionUnderTheSave() {
        File root = new File("saves", "Test World");
        File umc = new File(root, "umc");
        assertEquals(new File(umc, "minecraft_overworld"), CommonEvents.WorldData.directory(root, "minecraft:overworld"));
        assertEquals(new File(umc, "minecraft_the_nether"), CommonEvents.WorldData.directory(root, "minecraft:the_nether"));
        assertEquals(new File(umc, "minecraft_the_end"), CommonEvents.WorldData.directory(root, "minecraft:the_end"));
        assertEquals(new File(umc, "umc_dim_-42"), CommonEvents.WorldData.directory(root, "umc:dim_-42"));
    }
}
