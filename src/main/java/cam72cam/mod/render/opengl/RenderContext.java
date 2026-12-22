package cam72cam.mod.render.opengl;

import cam72cam.mod.ModCore;
import cam72cam.mod.gui.helpers.GUIHelpers;
import cam72cam.mod.util.With;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL32;
import util.Matrix4;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.*;

import static cam72cam.mod.render.opengl.Texture.NO_TEXTURE;

public class RenderContext {
    //Lightmap UV coordinate for full bright
    public static final int FULL_BRIGHT = 240;
    public static final MultiBufferSource.BufferSource IMMEDIATE = MultiBufferSource.immediate(new ByteBufferBuilder(16*1024));

    //Modified from rendertype_entity_cutout, fix model normal
    public static ShaderInstance UMC_CORE;
    private static final Matrix3f MODEL_NORMAL = new Matrix3f();
    private static final Matrix3f MODEL_VIEW_LINEAR = new Matrix3f();

    private static IntBuffer fourIntBuffer;

    public static float lastLightX;
    public static float lastLightY;

    public static ThreadLocal<RenderState> currentState = new ThreadLocal<>();

    private static final List<Runnable> deferredCall = new LinkedList<>();

    private RenderContext() {
    }

    public static With apply(RenderState state) {
        RenderContext.checkError();
        List<Runnable> restore = new ArrayList<>();

        ShaderInstance shader = RenderSystem.getShader();
        if (state.model_view != null) {
            Matrix4f oldModelView = new Matrix4f(RenderSystem.getModelViewMatrix());
            restore.add(() -> RenderSystem.getModelViewMatrix().set(oldModelView));
            Matrix4f target = state.model_view.copy().transpose().convertToMoj();
            RenderSystem.getModelViewMatrix().set(target);
        }

        if (state.projection != null) {
            Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
            restore.add(() -> RenderSystem.getProjectionMatrix().set(oldProjection));
            Matrix4f target = state.projection.copy().transpose().convertToMoj();
            RenderSystem.getProjectionMatrix().set(target);
        }

        if (state.texture != NO_TEXTURE && state.texture != null) {
            currentState.set(state);
            //Normal and Specular handled in mixin.feat.iris_pbr
            int oldTexture = RenderSystem.getShaderTexture(0);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(state.texture.getId());
            RenderSystem.setShaderTexture(0, state.texture.getId());
            restore.add(() -> {
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                RenderSystem.bindTexture(oldTexture);
                RenderSystem.setShaderTexture(0, oldTexture);
            });
            currentState.remove();
        }

        {
            float[] color = state.color;
            if (color == null) {
                color = new float[]{1.0F, 1.0F, 1.0F, 1.0F};
            }
            float[] oldColor = Arrays.copyOf(RenderSystem.getShaderColor(), 4);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            restore.add(() -> RenderSystem.setShaderColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]));
        }

        if (state.lightmap != null) {
            //Our custom shader will handle vanilla emissive stuff
            float oldX;
            float oldY;
            if (state.stage == Stage.ENTITY) {
                oldX = lastLightX;
                oldY = lastLightY;
            } else {
//                oldX = GlStateManager.lastBrightnessX;
//                oldY = GlStateManager.lastBrightnessY;
                //TODO Add our own tracer
                oldX = 1;
                oldY = 1;
            }
            setupLightMap(shader, state.lightmap[0], state.lightmap[1]);
            restore.add(() -> {
                setupLightMap(shader, oldX, oldY);
            });
        }

//        if (state.lighting != null) {
//            boolean oldValue = GL11.glGetBoolean(GL11.GL_LIGHTING);
//            applyBool(GL11.GL_LIGHTING, state.lighting);
//            restore.add(() -> applyBool(GL11.GL_LIGHTING, oldValue));
//        }
//
//        if (state.alpha_test != null) {
//            boolean oldValue = GL11.glGetBoolean(GL11.GL_ALPHA_TEST);
//            applyBool(GL11.GL_ALPHA_TEST, state.alpha_test);
//            restore.add(() -> applyBool(GL11.GL_ALPHA_TEST, oldValue));
//        }

        if (state.depth_test != null) {
            boolean oldState = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);
            if(state.depth_test) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
            } else {
                RenderSystem.disableDepthTest();
            }
            restore.add(() -> {
                if(oldState) {
                    RenderSystem.enableDepthTest();
                } else {
                    RenderSystem.disableDepthTest();
                }
            });
        }

//        if (state.rescale_normal != null) {
//            boolean oldValue = GL11.glGetBoolean(GL12.GL_RESCALE_NORMAL);
//            applyBool(GL12.GL_RESCALE_NORMAL, state.rescale_normal);
//            restore.add(() -> applyBool(GL12.GL_RESCALE_NORMAL, oldValue));
//        }

        if (state.cull_face != null) {
            boolean oldState = GL11.glGetBoolean(GL11.GL_CULL_FACE);
            if(state.cull_face) {
                RenderSystem.enableCull();
            } else {
                RenderSystem.disableCull();
            }
            restore.add(() -> {
                if(oldState) {
                    RenderSystem.enableCull();
                } else {
                    RenderSystem.disableCull();
                }
            });
        }

        if (state.depth_mask != null) {
            RenderSystem.depthMask(state.depth_mask);
            restore.add(() -> RenderSystem.depthMask(true));
        }

        if (state.blend != null) {
            restore.add(state.blend.apply());
        }

        if (state.scissor_test != null) {
            boolean oldValue = GL11.glGetBoolean(GL11.GL_SCISSOR_TEST);
            applyBool(GL11.GL_SCISSOR_TEST, state.scissor_test);
            if (state.scissor_test && state.scissor_range != null) {
                int scaleFactor = (int) Minecraft.getInstance().getWindow().getGuiScale();
                int screenHeight = GUIHelpers.getScreenHeight() * scaleFactor;

                int x = (int) (state.scissor_range.getMinX() * scaleFactor);
                int y = (int) (state.scissor_range.getMinY() * scaleFactor);
                int width = (int) (state.scissor_range.getWidth() * scaleFactor);
                int height = (int) (state.scissor_range.getHeight() * scaleFactor);

                if (fourIntBuffer == null) {
                    //16 ints in case it overflows...
                    fourIntBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asIntBuffer();
                }
                fourIntBuffer.position(0);
                GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, fourIntBuffer);
                int[] oldScissor = new int[]{fourIntBuffer.get(0), fourIntBuffer.get(1), fourIntBuffer.get(2), fourIntBuffer.get(3)};
                restore.add(() -> GL11.glScissor(oldScissor[0], oldScissor[1], oldScissor[2], oldScissor[3]));

                //We set origin point at Top-Left corner but OpenGL takes Bottom-Left corner, so wraps y
                GL11.glScissor(x, screenHeight - y - height, width, height);
            }
            restore.add(() -> applyBool(GL11.GL_SCISSOR_TEST, oldValue));
        }

        if (state.stage == Stage.ITEM_SPRITE_TEX) {
            Matrix4f matrix4 = new Matrix4().rotate(Math.toRadians(90), 0, 1, 0).convertToMoj();
//            Lighting.setupLevel(matrix4.convertToMoj());
            Vector4f transformed0 = matrix4.transform(new Vector4f(Lighting.DIFFUSE_LIGHT_0, 1));
            Vector4f transformed1 = matrix4.transform(new Vector4f(Lighting.DIFFUSE_LIGHT_1, 1));
            RenderSystem.setShaderLights(new Vector3f(transformed0.x(), transformed0.y(), transformed0.z()),
                                         new Vector3f(transformed1.x(), transformed1.y(), transformed1.z()));
        }

        applyShaderFields(shader);

        shader.apply();
        restore.add(shader::clear);
        checkError();
        return () -> restore.forEach(Runnable::run);
    }

    private static void applyShaderFields(ShaderInstance shader) {
        if (shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(RenderSystem.getModelViewMatrix());
        }

        if (shader == UMC_CORE) {
            // The stack holds the camera rotation V, while the active matrix includes the animated part (V * M).
            // Vanilla diffuse lights are in world space, so transform normals by inverse-transpose(M) only.
            MODEL_NORMAL.set(RenderSystem.getModelViewStack()).transpose()
                    .mul(MODEL_VIEW_LINEAR.set(RenderSystem.getModelViewMatrix())).normal();
            if (!MODEL_NORMAL.isFinite()) MODEL_NORMAL.identity(); // A part may be scaled to zero.
            shader.safeGetUniform("ModelNormalMat").set(MODEL_NORMAL);
        }

        if (shader.PROJECTION_MATRIX != null) {
            shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        }

//        if (shader.INVERSE_VIEW_ROTATION_MATRIX != null) {
//            shader.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
//        }

        if (shader.COLOR_MODULATOR != null) {
            shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }

        for (int i = 0; i < 8; ++i) {
            int o = RenderSystem.getShaderTexture(i);
            shader.setSampler("Sampler" + i, o);
        }

        if (shader.FOG_START != null) {
            shader.FOG_START.set(RenderSystem.getShaderFogStart());
        }

        if (shader.FOG_END != null) {
            shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        }

        if (shader.FOG_COLOR != null) {
            shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }

        if (shader.FOG_SHAPE != null) {
            shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }

        if (shader.TEXTURE_MATRIX != null) {
            shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        if (shader.GAME_TIME != null) {
            shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (shader.SCREEN_SIZE != null) {
            Window window = Minecraft.getInstance().getWindow();
            shader.SCREEN_SIZE.set((float)window.getWidth(), (float)window.getHeight());
        }

        RenderSystem.setupShaderLights(shader);
    }

    private static void setupLightMap(ShaderInstance shader, float oldX, float oldY) {
        LightTexture light = Minecraft.getInstance().gameRenderer.lightTexture();

        List<VertexFormatElement> elements1 = shader.getVertexFormat().getElements();
        for (int i = 0; i < elements1.size(); i++) {
            VertexFormatElement element = elements1.get(i);
            if (element.usage() == VertexFormatElement.Usage.UV) {
                for (Map.Entry<String, VertexFormatElement> entry : shader.getVertexFormat().getElementMapping().entrySet()) {
                    if (entry.getValue() == element && entry.getKey().equals("UV2")) {
                        //240 means full bright
                        int x = (int) (oldX * RenderContext.FULL_BRIGHT);
                        int y = (int) (oldY * RenderContext.FULL_BRIGHT);
                        GL32.glVertexAttribI2i(i, x, y);
                    }
                }
            }
        }
    }

    public static void applyBool(int opt, boolean currState) {
        if (currState) {
            GL32.glEnable(opt);
        } else {
            GL32.glDisable(opt);
        }
    }

    public static void checkError() {
        int err = GL32.glGetError();
        if (err != 0) {
            ModCore.error("We broke something: %s", err);
        }
    }

    public static void addDeferred(Runnable runnable) {
        deferredCall.add(runnable);
    }

    public static boolean hasDeferred() {
        return !deferredCall.isEmpty();
    }

    public static void flushDeferred() {
        deferredCall.forEach(Runnable::run);
        deferredCall.clear();
    }

    public enum Stage {
        BLOCK,

        ENTITY, //Also particles

        ITEM_SPRITE_TEX,
        ITEM_IN_WORLD,
        ITEM_IN_GUI,

        GUI,

        OVERLAY,      //Mouseover...
        OVERLAY_TEXT, //Name plates...

        NONE
    }
}
