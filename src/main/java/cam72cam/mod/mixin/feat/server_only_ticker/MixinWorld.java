package cam72cam.mod.mixin.feat.server_only_ticker;

import cam72cam.mod.block.BlockEntityTickable;
import cam72cam.mod.block.tile.TileEntityTickable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(World.class)
public class MixinWorld {
    @Shadow
    @Final
    public boolean isRemote;

    @WrapOperation(method = "tickBlockEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/tileentity/TileEntity;isRemoved()Z", ordinal = 0))
    public boolean byPassClientTicker(TileEntity instance, Operation<Boolean> original) {
        if (instance instanceof TileEntityTickable) {
            BlockEntityTickable tickable = (BlockEntityTickable) ((TileEntityTickable) instance).instance();
            if (tickable != null && this.isRemote && !tickable.shouldTickOnClient()) {
                return true;
            }
        }
        return original.call(instance);
    }
}
