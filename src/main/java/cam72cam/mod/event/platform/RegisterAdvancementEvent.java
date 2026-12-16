package cam72cam.mod.event.platform;

import cam72cam.mod.item.Fuzzy;
import com.google.common.collect.ImmutableMap;
import net.minecraft.advancements.*;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.RecipeUnlockedTrigger;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Fired when advancement datapacks are reloaded
 */
public class RegisterAdvancementEvent extends Event implements IModBusEvent {
    private static final net.minecraft.resources.Identifier RECIPE_ROOT = net.minecraft.resources.Identifier.tryParse("minecraft:recipes/root");
    private final ImmutableMap.Builder<net.minecraft.resources.Identifier, AdvancementHolder> map;
    private final HolderLookup.Provider registries;

    public RegisterAdvancementEvent(ImmutableMap.Builder<net.minecraft.resources.Identifier, AdvancementHolder> map, HolderLookup.Provider registries) {
        this.map = map;
        this.registries = registries;
    }

    @SuppressWarnings("removal")
    public void registerRecipeTrigger(net.minecraft.resources.Identifier advancementIdent, net.minecraft.resources.Identifier target, Fuzzy... trigger) {
        Advancement.Builder builder = Advancement.Builder.advancement().parent(RECIPE_ROOT);
        List<String> stringList = new ArrayList<>();

        ResourceKey<Recipe<?>> recipe = ResourceKey.create(Registries.RECIPE, target);
        Criterion<RecipeUnlockedTrigger.TriggerInstance> alreadyHasRecipe
                = new Criterion<>(CriteriaTriggers.RECIPE_UNLOCKED, new RecipeUnlockedTrigger.TriggerInstance(Optional.empty(), recipe));
        builder.addCriterion("already_has_recipe", alreadyHasRecipe);
        stringList.add("already_has_recipe");

        for (int i = 0; i < trigger.length; i++) {
            Fuzzy ingredient = trigger[i];
            if (ingredient == null || ingredient.getTag() == null) continue;

            Criterion<InventoryChangeTrigger.TriggerInstance> hasItem = InventoryChangeTrigger.TriggerInstance
                    .hasItems(ItemPredicate.Builder.item().of(registries.lookupOrThrow(Registries.ITEM), ingredient.getTag()).build());
            String name = "has" + ingredient + i;
            builder.addCriterion(name, hasItem);
            stringList.add(name);
        }
        //Unlock the recipe when any of the ingredients being acquired
        builder.requirements(AdvancementRequirements.Strategy.OR);
        builder.rewards(AdvancementRewards.Builder.recipe(recipe));

        map.put(advancementIdent, builder.build(advancementIdent));
    }
}