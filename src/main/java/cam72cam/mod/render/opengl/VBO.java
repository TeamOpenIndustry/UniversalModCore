package cam72cam.mod.render.opengl;

import cam72cam.mod.event.ClientEvents;
import cam72cam.mod.gui.helpers.GUIHelpers;
import net.minecraft.client.gui.GuiGraphics;
import util.Matrix4;
import cam72cam.mod.mixin.accessor.AGlBuffer;
import cam72cam.mod.model.util.VertexBuffer;
import cam72cam.mod.render.ShaderHelper;
import cam72cam.mod.util.With;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL32;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class VBO {
    private static final List<VBO> vbos = new ArrayList<>();
    private static final Map<GlBuffer, VBO> vertexBuffers = new HashMap<>();
    public static void registerClientEvents() {
        // free unused vbos
        ClientEvents.TICK.subscribe(() -> {
            synchronized (vbos) {
                for (VBO vbo : vbos) {
                    if (vbo.vbo != null && System.currentTimeMillis() - vbo.lastUsed > 30 * 1000) {
                        vbo.free();
                    }
                }
            }
        });
    }

    private final Supplier<VertexBuffer> buffer;
    private final Consumer<RenderState> settings;

    private int vao;
    private GlBuffer vbo;
    private int length;
    private long lastUsed;
    private VertexBuffer vbInfo;

    private static final ExecutorService pool = new ThreadPoolExecutor(0, Runtime.getRuntime().availableProcessors(),
            5L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            runnable -> {
                Thread thread = new Thread(runnable);
                thread.setName("UMC-VertexBufferLoader");
                thread.setPriority(Thread.MIN_PRIORITY);
                return thread;
            });
    private Future<VertexBuffer> loader = null;

    public VBO(Supplier<VertexBuffer> buffer, Consumer<RenderState> settings) {
        this.buffer = buffer;
        this.vao = -1;
        this.settings = settings;

        synchronized (vbos) {
            vbos.add(this);
        }
    }

    private GlBuffer load(boolean wait) {
        lastUsed = System.currentTimeMillis();
        if (vbo == null) {
            if (loader == null) {
                loader = pool.submit(buffer::get);
            }
            if (wait || loader.isDone()) {
                try {
                    VertexBuffer source = loader.get();
                    vbInfo = new VertexBuffer(0, source.hasNormals);
                    length = source.data.length / source.stride;
                    if (length == 0) {
                        vbo = (GlBuffer) RenderSystem.getDevice().createBuffer(
                                () -> "UMC model vertices", GpuBuffer.USAGE_VERTEX, Float.BYTES);
                    } else {
                        ByteBuffer data = MemoryUtil.memAlloc(Math.multiplyExact(source.data.length, Float.BYTES));
                        data.asFloatBuffer().put(source.data);
                        vbo = (GlBuffer) RenderSystem.getDevice().createBuffer(() -> "UMC model vertices", GpuBuffer.USAGE_VERTEX, data);
                        MemoryUtil.memFree(data);
                    }
                    vao = GL32.glGenVertexArrays();
                    vertexBuffers.put(vbo, this);
                } catch (InterruptedException | ExecutionException e) {
                    throw new RuntimeException("Cannot create VBO: ", e);
                }
                loader = null;
            }
        }
        return vbo;
    }

    public Binding bind(RenderState state) {
        return bind(state, false);
    }

    public Binding bind(RenderState state, boolean waitForLoad) {
        return new Binding(state, waitForLoad);
    }

    public class Binding implements With {
        private final GlBuffer boundVBO;
        private RenderState state;
        private GuiModelRenderer.Batch guiBatch;

        protected Binding(RenderState state, boolean wait) {
            boundVBO = load(wait);
            if (boundVBO != null) {
                this.state = state.clone();
                settings.accept(this.state);
                if (this.state.lightmap == null) {
                    this.state.lightmap(1, 1);
                }

            }
        }

        @ApiStatus.Internal
        public static boolean tryBindingProxied(VertexFormat format, GlBuffer buffer) {
            VBO vbo = vertexBuffers.get(buffer);
            if (vbo == null) {
                return false;
            }
            GL32.glBindVertexArray(vbo.vao);
            int previousBuffer = GL32.glGetInteger(GL32.GL_ARRAY_BUFFER_BINDING);
            GL32.glBindBuffer(GL32.GL_ARRAY_BUFFER, AGlBuffer.from(vbo.vbo).getHandle());
            int stride = vbo.vbInfo.stride * Float.BYTES;
            List<VertexFormatElement> elements = format.getElements();
            for (int i = 0; i < elements.size(); i++) {
                VertexFormatElement element = elements.get(i);
                switch (element.usage()) {
                    case POSITION -> {
                        GL32.glEnableVertexAttribArray(i);
                        GL32.glVertexAttribPointer(i, 3, GL32.GL_FLOAT, false, stride, (long) vbo.vbInfo.vertexOffset * Float.BYTES);
                    }
                    case NORMAL -> {
                        if (vbo.vbInfo.hasNormals) {
                            GL32.glEnableVertexAttribArray(i);
                            GL32.glVertexAttribPointer(i, 3, GL32.GL_FLOAT, true, stride, (long) vbo.vbInfo.normalOffset * Float.BYTES);
                        } else {
                            GL32.glDisableVertexAttribArray(i);
                            GL32.glVertexAttrib3f(i, 0, 1, 0);
                        }
                    }
                    case COLOR -> {
                        GL32.glEnableVertexAttribArray(i);
                        GL32.glVertexAttribPointer(i, 4, GL32.GL_FLOAT, true, stride, (long) vbo.vbInfo.colorOffset * Float.BYTES);
                    }
                    case UV -> {
                        switch (element.index()) {
                            case 0 -> {
                                GL32.glEnableVertexAttribArray(i);
                                GL32.glVertexAttribPointer(i, 2, GL32.GL_FLOAT, false, stride, (long) vbo.vbInfo.textureOffset * Float.BYTES);
                            }
                            case 1 -> {
                                GL32.glDisableVertexAttribArray(i);
                                GL32.glVertexAttribI2i(i, 0, OverlayTexture.WHITE_OVERLAY_V);
                            }
                            case 2 -> {
                                // Handled in RenderContext
                                GL32.glDisableVertexAttribArray(i);
                            }
                        }
                    }
                    case GENERIC -> {
                        Map<String, VertexFormatElement> attributes = format.getElementMapping();

                        if (element == attributes.get("at_tangent")) {                                GL32.glDisableVertexAttribArray(i);
                            GL32.glDisableVertexAttribArray(i);
                            GL32.glVertexAttrib4f(i, 1.0F, 0.0F, 0.0F, 1.0F);
                        } else if (element == attributes.get("iris_Entity")) {
                            CapturedRenderingState ids = CapturedRenderingState.INSTANCE;
                            GL32.glVertexAttribI3i(i, ids.getCurrentRenderedEntity() & 0xFFFF,
                                                   ids.getCurrentRenderedBlockEntity() & 0xFFFF,
                                                   ids.getCurrentRenderedItem() & 0xFFFF);
                        } else if (element == attributes.get("mc_midTexCoord")) {
                            GL32.glVertexAttrib2f(i, 0, 0);
                        }
                    }
                }
            }
            GL32.glBindBuffer(GL32.GL_ARRAY_BUFFER, previousBuffer);
            return true;
        }

        public boolean isLoaded() {
            return state != null && vbo == boundVBO;
        }

        @Override
        public void restore() {
            state = null;
        }

        protected With push(Consumer<RenderState> mod) {
            if (!isLoaded()) {
                return () -> {};
            }
            RenderState previous = state;
            RenderState nested = previous.clone();
            mod.accept(nested);
            state = nested;
            return () -> state = previous;
        }

        /**
         * Draw the entire VB
         */
        public void draw() {
            if (!isLoaded()) {
                return;
            }
            drawRange(0, length);
            RenderContext.checkError();
        }

        /**
         * Draw a contiguous range in the original triangle vertex order
         */
        protected void drawRange(int first, int count) {
            if (!isLoaded() || count == 0) {
                return;
            }
            if (state.stage == RenderContext.Stage.GUI) {
                GuiGraphics graphics = GUIHelpers.graphics;
                if (graphics == null) {
                    return;
                }
                if (guiBatch == null || !Objects.equals(guiBatch.scissorArea(), graphics.peekScissorStack())) {
                    guiBatch = new GuiModelRenderer.Batch(graphics);
                    graphics.submitPictureInPictureRenderState(guiBatch);
                }
                RenderState captured = state.clone();
                if (captured.projection == null) {
                    int scale = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
                    captured.model_view = new Matrix4().scale(scale, scale, 1).multiply(captured.model_view());
                }
                guiBatch.draws().add(() -> {
                    if (!boundVBO.isClosed()) drawImmediately(captured, first, count);
                });
                return;
            }
            drawImmediately(state, first, count);
        }

        private void drawImmediately(RenderState state, int first, int count) {
            int previousVao = GL32.glGetInteger(GL32.GL_VERTEX_ARRAY_BINDING);
            RenderContext.drawVbo(state, boundVBO, DefaultVertexFormat.NEW_ENTITY, first, count);
            GL32.glBindVertexArray(previousVao);
        }
    }

    /**
     * Clear this VB from standard and GPU memory
     */
    public void free() {
        synchronized (vbos) {
            if (vbo != null) {
                vertexBuffers.remove(vbo);
                GL32.glDeleteVertexArrays(vao);
                vbo.close();
                vbo = null;
            }
        }
    }
}
