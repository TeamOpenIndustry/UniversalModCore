package cam72cam.mod.event.platform;

import cam72cam.mod.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Fired when item tag datapacks are reloaded
 */
public class RegisterItemTagEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.resources.Identifier, List<TagLoader.EntryWithSource>> map;

    public RegisterItemTagEvent(Map<net.minecraft.resources.Identifier, List<TagLoader.EntryWithSource>> map) {
        this.map = map;
    }

    public void registerTag(net.minecraft.resources.Identifier ident, Collection<Item> includes) {
        for (Item include : includes) {
            registerTag(ident, include);
        }
    }

    public void registerTag(net.minecraft.resources.Identifier ident, Item item) {
        List<TagLoader.EntryWithSource> builder = map.getOrDefault(ident, new ArrayList<>());
        net.minecraft.resources.Identifier key = BuiltInRegistries.ITEM.getKey(item);
        builder.add(new TagLoader.EntryWithSource(TagEntry.element(key), "universalmodcore_generated"));
        map.put(ident, builder);
    }

    public void registerTag(net.minecraft.resources.Identifier ident, TagKey<Item> includes) {
        List<TagLoader.EntryWithSource> builder = map.getOrDefault(ident, new ArrayList<>());
        //Don't pass in direct tag reference
        builder.add(new TagLoader.EntryWithSource(TagEntry.tag(includes.location()), "universalmodcore_generated"));
        map.put(ident, builder);
    }

    public void registerTag(net.minecraft.resources.Identifier ident, ItemStack itemStack) {
        List<TagLoader.EntryWithSource> builder = map.getOrDefault(ident, new ArrayList<>());
        net.minecraft.resources.Identifier key = BuiltInRegistries.ITEM.getKey(itemStack.internal().getItem());
        builder.add(new TagLoader.EntryWithSource(TagEntry.element(key), "universalmodcore_generated"));
        map.put(ident, builder);
    }
}