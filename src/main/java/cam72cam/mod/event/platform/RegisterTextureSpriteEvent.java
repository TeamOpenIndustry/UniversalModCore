package cam72cam.mod.event.platform;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.sources.SingleFile;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

import java.util.List;
import java.util.Optional;

/**
 * Fired when texture stitch datapacks are reloaded
 */
public class RegisterTextureSpriteEvent extends Event implements IModBusEvent {
	private final List<SpriteSource> spriteSources;

	public RegisterTextureSpriteEvent(List<SpriteSource> spriteSources) {
		this.spriteSources = spriteSources;
	}

	/**
	 * Add custom sprite to <code>InventoryMenu.BLOCK_ATLAS</code>
	 * @param location Your custom texture
	 */
	public void addSprite(net.minecraft.resources.Identifier location) {
		this.addSprite(new SingleFile(location, Optional.empty()));
	}

	public void addSprite(SpriteSource source) {
		this.spriteSources.add(source);
	}
}
