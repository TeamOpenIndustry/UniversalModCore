package cam72cam.mod.render.opengl;

import cam72cam.mod.ModCore;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.ShaderHelper;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.*;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public class DirectDraw {
    private final List<VertexBuilder> verts = new ArrayList<>();
    private static final RenderPipeline COLOR = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
                                                              .withLocation(ResourceLocation.fromNamespaceAndPath(ModCore.MODID, "direct_color")).build();
    private static final RenderPipeline TEXTURED = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                                                                 .withLocation(ResourceLocation.fromNamespaceAndPath(ModCore.MODID, "direct_textured")).build();

    static {
        if (ShaderHelper.isIrisInstalled()) {
            // Iris picks BASIC_COLOR / TEXTURED_COLOR from our vertex formats and copies the assignment to RenderContext's depth, cull and blend variants.
            IrisApi.getInstance().assignPipeline(COLOR, IrisProgram.BASIC);
            IrisApi.getInstance().assignPipeline(TEXTURED, IrisProgram.TEXTURED);
        }
    }

    public void draw(RenderState state) {
        Runnable render = () -> {
            RenderPipeline pipeline = state.texture == Texture.NO_TEXTURE ? COLOR : TEXTURED;
            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, pipeline.getVertexFormat());
            //Add missing state
            if (state.color != null) {
                for (VertexBuilder vert : verts) {
                    if (vert.r == null) {
                        vert.color(state.color[0], state.color[1], state.color[2], state.color[3]);
                    }
                }
            }

            for (VertexBuilder vert : verts) {
                vert.draw(builder);
            }

            MeshData data = builder.build();
            if (data != null) {
                RenderContext.drawMesh(data, state, pipeline);
            }
        };
        if (state.getStage() != RenderContext.Stage.ENTITY) {
            render.run();
        } else {
            RenderContext.addDeferred(render);
        }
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

        private void draw(BufferBuilder builder) {
            VertexConsumer part = builder.addVertex(x, y, z);
            if (u != null) {
                part = part.setUv(u, v);
            } else {
                part.setUv(0, 0);
            }
            if (r != null) {
                part = part.setColor(r, g, b, a);
            } else {
                part = part.setColor(1, 1, 1, 1);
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
}
