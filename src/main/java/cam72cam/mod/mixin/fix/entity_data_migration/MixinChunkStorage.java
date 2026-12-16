package cam72cam.mod.mixin.fix.entity_data_migration;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.datafixers.DataFixer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fix mojang's DataFixer which deletes our custom entity data in saves updated from 1.16- to 1.18+
 * <p>
 * Though we could solve that by letting players update to 1.17 first then 1.18 we'd better handle here
 */
@Mixin(SimpleRegionStorage.class)
public class MixinChunkStorage {
    @Shadow
    @Final
    private DataFixTypes dataFixType;

    @Shadow
    @Final
    private DataFixer fixerUpper;

    @Inject(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;ILnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;", at = @At("HEAD"))
    public void captureEntitiesTag(CompoundTag chunkTag, int defaultVersion, CompoundTag dataFixContextTag, int targetVersion, CallbackInfoReturnable<CompoundTag> cir,
                                   @Share("tag") LocalRef<ListTag> shared) {
        if(chunkTag.contains("Level")
           && chunkTag.getCompoundOrEmpty("Level").getList("Entities").isPresent()) {
            shared.set(chunkTag.getCompoundOrEmpty("Level").getList("Entities").orElseThrow());
        }
    }

    @Redirect(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;ILnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixTypes;update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;"))
    public CompoundTag reInject(DataFixTypes instance, DataFixer fixer, CompoundTag tag, int from, int to, @Share("tag") LocalRef<ListTag> shared) {
        CompoundTag compoundTag = this.dataFixType.update(this.fixerUpper, tag, NbtUtils.getDataVersion(tag, from), to);
        if (shared.get() != null) {
            compoundTag.put("entities", shared.get());
        }
        return compoundTag;
    }
}
