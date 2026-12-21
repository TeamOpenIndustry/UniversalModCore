package cam72cam.mod.render.common;

import cam72cam.mod.model.mesh.Model;
import cam72cam.mod.model.mesh.ModelGroup;
import cam72cam.mod.model.mesh.VAOLayout;
import cam72cam.mod.model.util.VertexBuffer;
import cam72cam.mod.render.opengl.RenderState;
import cam72cam.mod.render.opengl.VBO;
import cam72cam.mod.util.With;

import java.util.*;
import java.lang.ref.WeakReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/* TODO!!!!!
     Remove IGeomDrawable or provide another VBO-like scoped binder
     Add back binder
     Only defer transparency of entity and block phase
*/
/**
 * GPU-side renderer (VBO) for a {@link Model}.<br>
 * Renderers are cached per model via {@link #getRendererFor}. To draw, obtain a {@link Binding} with <code>bind</code>,
 * then call one of the {@code enqueue} methods.
 */
public class ModelRenderer extends VBO {
    private static final Map<Model, ModelRenderer> renderers = new WeakHashMap<>();
    public static final ModelConfig DEFAULT_CONFIG = new ModelConfig();

    private final WeakReference<Model> modelRef;

    public ModelRenderer(Model model) {
        super(bufferSupplier(model), s -> {});
        this.modelRef = new WeakReference<>(model);
    }

    /**
     * Builds the VBO data supplier without capturing the {@link Model} itself, so that the cached
     * renderer (which is held by the static {@code VBO} list) does not keep the model alive.
     */
    private static Supplier<VertexBuffer> bufferSupplier(Model model) {
        Supplier<float[]> vbo = model.getVboSupplier();
        boolean hasNormal = model.getLayout().has(VAOLayout.Usage.NORMAL);
        return () -> new VertexBuffer(vbo.get(), hasNormal);
    }

    public static ModelRenderer getRendererFor(Model model) {
        synchronized (renderers) {
            return renderers.computeIfAbsent(model, ModelRenderer::new);
        }
    }

    @Override
    public Binding bind(RenderState state) {
        return bind(state, false);
    }

    @Override
    public Binding bind(RenderState state, boolean waitForLoad) {
        Model model = modelRef.get();
        if (model != null) {
            DEFAULT_CONFIG.apply(state, model);
        }
        return new Binding(state, waitForLoad);
    }

    public Binding bind(ModelConfig config, RenderState state) {
        return bind(config, state, false);
    }

    public Binding bind(ModelConfig config, RenderState state, boolean waitForLoad) {
        Model model = modelRef.get();
        if (model != null) {
            config.apply(state, model);
        }
        return new Binding(state, waitForLoad);
    }

    public class Binding extends VBO.Binding {
        protected Binding(RenderState state, boolean wait) {
            super(state, wait);
        }

        /**
         * Enqueue a (set of) opaque part to the batch.
         * @param groups Group names to draw
         * @param mod    Temporary render-state modifier applied while drawing
         */
        public void enqueueOpaque(Collection<String> groups, Consumer<RenderState> mod) {
            draw(groups, mod);
        }

        /**
         * Enqueue a (set of) opaque part to the batch.
         * @param groups Group names to draw
         */
        public void enqueueOpaque(Collection<String> groups) {
            //So it turns out that in 1.17+ previous applied modifier will affect next operation and so on...
            //Why not manually add a empty modifier in order to clear it?
            //TODO Figure out why
            draw(groups, state -> state.translate(0, 0, 0));
        }

        /**
         * Append the entire model as opaque to the batch.
         */
        public void enqueueOpaque() {
            draw();
        }

        /**
         * Enqueue a (set of) transparent part to the batch.
         * @param groups Group names to draw
         * @param mod    Temporary render-state modifier applied while drawing
         */
        public void enqueueTransparent(Collection<String> groups, Consumer<RenderState> mod) {
            draw(groups, mod);
        }

        /**
         * Enqueue a (set of) transparent part to the batch.
         * @param groups Group names to draw
         */
        public void enqueueTransparent(Collection<String> groups) {
            draw(groups, state -> state.translate(0, 0, 0));
        }

        /**
         * Enqueue the entire model as transparent to the batch.
         */
        public void enqueueTransparent() {
            draw();
        }

        /**
         * @deprecated Kept for legacy compatibility, per-batch rendering will be implemented in upcoming UMC versions
         */
        @Deprecated
        private void draw(Collection<String> groups, Consumer<RenderState> mod) {
            if (!isLoaded()) {
                return;
            }
            try (With ignored = super.push(mod)) {
                draw(groups);
            }
        }

        /**
         * @deprecated Kept for legacy compatibility, per-batch rendering will be implemented in upcoming UMC versions
         */
        @Deprecated
        private void draw(Collection<String> groups) {
            if (!isLoaded()) {
                return;
            }
            Model model = modelRef.get();
            if (model == null) {
                return;
            }

            // Model faces are ordered by group name at build time
            List<String> names = new ArrayList<>(groups);
            names.sort(String::compareTo);

            int start = -1;
            int stop = -1;
            for (String name : names) {
                ModelGroup info = model.getGroups().get(name);
                if (start == -1) {
                    start = info.faceStart;
                    stop = info.faceEnd + 1;
                } else if (info.faceStart == stop) {
                    stop = info.faceEnd + 1;
                } else {
                    drawRange(start * 3, (stop - start) * 3);
                    start = info.faceStart;
                    stop = info.faceEnd + 1;
                }
            }
            if (start != -1) {
                drawRange(start * 3, (stop - start) * 3);
            }
        }

        /**
         * @deprecated Kept for legacy compatibility, per-batch rendering will be implemented in upcoming UMC versions
         */
        @Override
        @Deprecated
        public void draw() {
            super.draw();
        }
    }

    public static void release(Model holder) {
        synchronized (renderers) {
            ModelRenderer renderer = renderers.get(holder);
            if (renderer != null) {
                renderer.free();
            }
        }
    }

    /** Releases this renderer's GPU resources and deletes it from the per-model cache. */
    @Override
    public void free() {
        super.free();
        synchronized (renderers) {
            Model model = modelRef.get();
            if (model != null) {
                renderers.remove(model);
            }
        }
        modelRef.clear();
    }
}
