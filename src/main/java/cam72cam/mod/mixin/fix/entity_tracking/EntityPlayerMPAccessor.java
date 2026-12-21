package cam72cam.mod.mixin.fix.entity_tracking;

import net.minecraft.entity.player.EntityPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(EntityPlayerMP.class)
public interface EntityPlayerMPAccessor {
    @Accessor("destroyedItemsNetCache")
    List<Integer> umc$getPendingDestroys();
}
