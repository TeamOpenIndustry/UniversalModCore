package cam72cam.mod.render;

import cam72cam.mod.item.ItemStack;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.opengl.RenderContext;
import cam72cam.mod.render.opengl.RenderState;
import cam72cam.mod.render.opengl.Texture;
import cam72cam.mod.resource.Identifier;
import cam72cam.mod.util.With;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.world.IBlockAccess;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.opengl.GL11;
import util.Matrix4;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A model that can render both standard MC constructs and custom OpenGL */
public class StandardModel {
    private List<Consumer<RenderInfo>> models = new ArrayList<>();

    private class RenderInfo {
        IBlockAccess world;
        int x;
        int y;
        int z;
        boolean preview;

        public RenderInfo(IBlockAccess world, int x, int y, int z, boolean preview) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.preview = preview;
        }
    }
    private List<RenderFunction> custom = new ArrayList<>();

    // The world contains a rail tile (or air in the preview), not the selected block.
    private Integer itemMeta;
    private final RenderBlocks renderBlocks = new RenderBlocks() {
        @Override
        public IIcon getBlockIcon(Block block, IBlockAccess world, int x, int y, int z, int side) {
            return itemMeta == null ? super.getBlockIcon(block, world, x, y, z, side)
                    : getBlockIconFromSideAndMetadata(block, side, itemMeta);
        }
    };

    /** Add a block with a solid color */
    public StandardModel addColorBlock(Color color, Matrix4 transform) {
        return addColorBlock(color, transform, null);
    }

    public StandardModel addColorBlock(Color color, Matrix4 transform, Plane plane) {
        addItemBlock(new ItemStack(new net.minecraft.item.ItemStack(Blocks.stained_hardened_clay, 1, color.internal)), transform, plane);
        return this;
    }

    /** Add snow layers */
    public StandardModel addSnow(int layers, Matrix4 transform) {
        return addSnow(layers, transform, null);
    }

    public StandardModel addSnow(int layers, Matrix4 transform, Plane plane) {
        addItemBlock(new ItemStack(new net.minecraft.item.ItemStack(Blocks.snow)), transform.copy().scale(1, Math.max(1, Math.min(8, layers))/8f, 1), plane);
        return this;
    }

    /** Add item as a block (best effort) */
    public StandardModel addItemBlock(ItemStack stack, Matrix4 matrix4) {
        return addItemBlock(stack, matrix4, null);
    }

    public StandardModel addItemBlock(ItemStack stack, Matrix4 matrix4, Plane plane) {
        if (stack.isEmpty()) {
            return this;
        }
        Vec3d bmin = matrix4.apply(new Vec3d(0, 0, 0));
        Vec3d bmax = matrix4.apply(new Vec3d(1, 1, 1));
        Block block = Block.getBlockFromItem(stack.internal.getItem());
        if (block == null || block == Blocks.air) return this;
        int meta = stack.internal.getMetadata();
        boolean box = block.getRenderType() == 0 || block instanceof BlockRotatedPillar;
        boolean shaped = block instanceof BlockStairs || block instanceof BlockSlab;
        CutBlockRenderer mesh = box || shaped ? new CutBlockRenderer(block, meta, bmin, bmax, plane) : null;
        models.add(pt -> {
            if (mesh != null && (shaped || plane != null || pt.preview)) {
                mesh.render(pt.world, pt.x, pt.y, pt.z, pt.preview);
                return;
            }
            // Keep vanilla lighting for uncut blocks, and the native renderer for special models.
            renderBlocks.blockAccess = pt.world;
            renderBlocks.setRenderBounds(bmin.x, bmin.y, bmin.z, bmax.x, bmax.y, bmax.z);
            renderBlocks.lockBlockBounds = true;
            itemMeta = box ? meta : null;
            try {
                renderBlocks.renderBlockAllFaces(block, pt.x, pt.y, pt.z);
            } finally {
                renderBlocks.lockBlockBounds = false;
                renderBlocks.blockAccess = null;
                itemMeta = null;
            }
        });
        return this;
    }

    /** Add item (think dropped item) */
    public StandardModel addItem(ItemStack stack, Matrix4 apply) {
        if (stack.isEmpty()) {
            return this;
        }
        custom.add((state, pt) -> {
            state = state.clone().texture(Texture.wrap(new Identifier(TextureMap.locationBlocksTexture)));
            state.model_view().multiply(apply);

            try (With ctx = RenderContext.apply(state)) {
                IItemRenderer ir = MinecraftForgeClient.getItemRenderer(stack.internal, IItemRenderer.ItemRenderType.ENTITY);
                if (ir != null) {
                    ir.renderItem(IItemRenderer.ItemRenderType.ENTITY, stack.internal);
                } else {
                    Block block = Block.getBlockFromItem(stack.internal.getItem());
                    if (block != null) {
                        renderBlocks.renderBlockAsItem(block, stack.internal.getMetadata(), 1.0f);
                    }
                }
            }
        });
        return this;
    }

    /** Do whatever you want here! */
    public StandardModel addCustom(RenderFunction fn) {
        this.custom.add(fn);
        return this;
    }

    /** Render this entire model */
    public void render(RenderState state) {
        render(state, 0);
    }

    /** Render this entire model (partial tick aware) */
    public void render(RenderState state, float partialTicks) {
        renderCustom(state, partialTicks);
        try (With ctx = RenderContext.apply(state.clone().texture(Texture.wrap(new Identifier(TextureMap.locationBlocksTexture))))) {
            GL11.glTranslated(0, -255, 0);
            Tessellator.instance.startDrawingQuads();
            renderQuads(new RenderInfo(Minecraft.getMinecraft().theWorld, 0, 255, 0, true));
            Tessellator.instance.draw();
        }
    }

    public void renderQuads(IBlockAccess world, int x, int y, int z) {
        renderQuads(new RenderInfo(world, x, y, z, false));
    }

    private void renderQuads(RenderInfo info) {
        models.forEach(a -> a.accept(info));
    }

    /** Render the OpenGL parts directly
     * @param state*/
    public void renderCustom(RenderState state) {
        renderCustom(state, 0);
    }

    /** Render the OpenGL parts directly (partial tick aware) */
    public void renderCustom(RenderState state, float partialTicks) {
        custom.forEach(cons -> cons.render(state.clone(), partialTicks));
    }

    /** Is there anything that's not MC standard in this model? */
    public boolean hasCustom() {
        return !custom.isEmpty();
    }
}
