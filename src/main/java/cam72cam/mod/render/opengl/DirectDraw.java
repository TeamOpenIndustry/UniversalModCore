package cam72cam.mod.render.opengl;

import cam72cam.mod.ModCore;
import cam72cam.mod.gui.helpers.GUIHelpers;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.ShaderHelper;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.*;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class DirectDraw {
    private final List<VertexBuilder> verts = new ArrayList<>();
    private static final RenderPipeline COLOR = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
                                                              .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath(ModCore.MODID, "direct_color")).build();
    private static final RenderPipeline TEXTURED = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                                                                 .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath(ModCore.MODID, "direct_textured")).build();

    static {
        if (ShaderHelper.isIrisInstalled()) {
            // Iris picks BASIC_COLOR / TEXTURED_COLOR from our vertex formats and copies the assignment to RenderContext's depth, cull and blend variants.
            IrisApi.getInstance().assignPipeline(COLOR, IrisProgram.BASIC);
            IrisApi.getInstance().assignPipeline(TEXTURED, IrisProgram.TEXTURED);
        }
    }

    public void draw(RenderState state) {
        //Add missing state
        if (state.color != null) {
            for (VertexBuilder vert : verts) {
                if (vert.r == null) {
                    vert.color(state.color[0], state.color[1], state.color[2], state.color[3]);
                }
            }
        }

        if (state.getStage() == RenderContext.Stage.GUI) {
            renderGui(state);
            return;
        }

        RenderState captured = state.clone();
        Runnable render = () -> {
            RenderPipeline pipeline = captured.texture == Texture.NO_TEXTURE ? COLOR : TEXTURED;
            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, pipeline.getVertexFormat());

            for (VertexBuilder vert : verts) {
                vert.draw(builder);
            }

            MeshData data = builder.build();
            if (data != null) {
                RenderContext.drawMesh(data, captured, pipeline);
            }
        };
        if (captured.getStage() != RenderContext.Stage.ENTITY) {
            render.run();
        } else {
            RenderContext.addDeferred(render);
        }
    }

    private void renderGui(RenderState state) {
        GuiGraphicsExtractor graphics = GUIHelpers.graphics;
        if (verts.isEmpty() || graphics == null) {
            return;
        }

        boolean textured = state.texture != null && state.texture != Texture.NO_TEXTURE;
        RenderPipeline pipeline = textured ? RenderPipelines.GUI_TEXTURED : RenderPipelines.GUI;
        TextureSetup textureSetup = textured
                                    ? TextureSetup.singleTexture(state.texture.getTexView(),
                                                                 RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                                    : TextureSetup.noTexture();

        Matrix4f transform = state.model_view != null ? state.model_view.convertToMoj().transpose() : new Matrix4f();

        ScreenRectangle scissor = graphics.peekScissorStack();
        graphics.submitGuiElementRenderState(new GuiMeshElement(pipeline, textureSetup, transform, new ArrayList<>(verts), scissor));
    }

    public VertexBuilder vertex(double x, double y, double z) {
        VertexBuilder target = new VertexBuilder(x, y, z);
        verts.add(target);
        return target;
    }

    public VertexBuilder vertex(Vec3d pos) {
        return vertex(pos.x, pos.y, pos.z);
    }

    public static class VertexBuilder {
        private final float x;
        private final float y;
        private final float z;
        private Float u;
        private Float v;
        private Float j;
        private Float k;
        private Float l;
        private Float r;
        private Float g;
        private Float b;
        private Float a;

        private VertexBuilder(double x, double y, double z) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
        }

        public VertexBuilder uv(double u, double v) {
            this.u = (float)u;
            this.v = (float)v;
            return this;
        }

        public VertexBuilder normal(double j, double k, double l) {
            this.j = (float)j;
            this.k = (float)k;
            this.l = (float)l;
            return this;
        }

        public VertexBuilder color(double r, double g, double b, double a) {
            this.r = (float) Math.max(r, 0);
            this.g = (float) Math.max(g, 0);
            this.b = (float) Math.max(b, 0);
            this.a = (float) Math.max(a, 0);
            return this;
        }

        public void draw(Matrix4f matrix4f, VertexConsumer builder) {
            drawRem(builder.addVertex(matrix4f, x, y, z));
        }
        public void draw(VertexConsumer builder) {
            drawRem(builder.addVertex(x, y, z));
        }
        private void drawRem(VertexConsumer part) {
            if (u != null) {
                part = part.setUv(u, v);
            } else {
                part.setUv(0, 0);
            }
            if (r != null) {
                part = part.setColor(r, g, b, a);
            } else {
                part = part.setColor(255, 255, 255, 255);
            }
            if (j != null) {
                part = part.setNormal(j, k, l);
            } else {
                part = part.setNormal(1, 1, 1);
            }
            part.setLight(15 << 16 | 15);
//            part.endVertex();
        }
    }

    public record GuiMeshElement(
            RenderPipeline pipeline,
            TextureSetup textureSetup,
            Matrix4f transform,
            List<DirectDraw.VertexBuilder> verts,
            ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer consumer) {
            for (DirectDraw.VertexBuilder vert : verts) {
                vert.draw(consumer);
            }
        }

        @Override
        public ScreenRectangle bounds() {
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            Vector3f pos = new Vector3f();
            for (VertexBuilder vert : verts) {
                transform.transformPosition(pos.set(vert.x, vert.y, vert.z));
                minX = Math.min(minX, pos.x);
                minY = Math.min(minY, pos.y);
                maxX = Math.max(maxX, pos.x);
                maxY = Math.max(maxY, pos.y);
            }
            int x = (int) Math.floor(minX);
            int y = (int) Math.floor(minY);
            ScreenRectangle bounds = new ScreenRectangle(x, y, Math.max(1, (int) Math.ceil(maxX) - x), Math.max(1, (int) Math.ceil(maxY) - y));
            return scissorArea != null ? scissorArea.intersection(bounds) : bounds;
        }
    }
}
