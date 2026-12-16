package cam72cam.mod.render.opengl;

import cam72cam.mod.resource.Identifier;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

public class MinecraftTexture implements Texture {
    private final Identifier id;

    public MinecraftTexture(Identifier id) {
        this.id = id;
    }

    @Override
    public GpuTextureView getTexView() {
        TextureManager texManager = Minecraft.getInstance().getTextureManager();

        AbstractTexture tex = texManager.getTexture(id.internal);
        //noinspection ConstantConditions
        if (tex == null) {
            try {
                Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(id.internal);
                if (resource.isPresent()) {
                    texManager.register(id.internal, new SimpleTexture(id.internal));
                    tex = texManager.getTexture(id.internal);
                }
            } catch (Exception ex) {
                // Pass
            }

            if (tex == null) {
                // Fallback to zips
                texManager.register(id.internal, new SimpleTexture(id.internal) {
                    @Override
                    public TextureContents loadContents(ResourceManager p_118140_) throws IOException {
                        return TextureContents.load(new ResourceManager() {
                            @Override
                            public Set<String> getNamespaces() {
                                throw new RuntimeException("INVALID");
                            }

                            @Override
                            public List<Resource> getResourceStack(net.minecraft.resources.Identifier p_10730_) {
                                throw new RuntimeException("INVALID");
                            }

                            @Override
                            public Map<net.minecraft.resources.Identifier, Resource> listResources(String p_215563_, Predicate<net.minecraft.resources.Identifier> p_215564_) {
                                throw new RuntimeException("INVALID");
                            }

                            @Override
                            public Map<net.minecraft.resources.Identifier, List<Resource>> listResourceStacks(String p_215565_, Predicate<net.minecraft.resources.Identifier> p_215566_) {
                                throw new RuntimeException("INVALID");
                            }

                            @Override
                            public Stream<PackResources> listPacks() {
                                throw new RuntimeException("INVALID");
                            }

                            @Override
                            public Optional<Resource> getResource(net.minecraft.resources.Identifier identifier) {
                                return Optional.of(new Resource(null, MinecraftTexture.this.id::getResourceStream));
                            }
                        }, this.resourceId());
                    }
                });
                tex = texManager.getTexture(id.internal);
            }
        }
        return tex.getTextureView();
    }
}
