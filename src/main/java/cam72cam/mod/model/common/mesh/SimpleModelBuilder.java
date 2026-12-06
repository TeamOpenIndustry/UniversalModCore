package cam72cam.mod.model.common.mesh;

import cam72cam.mod.Config;
import cam72cam.mod.model.common.material.Material;
import cam72cam.mod.model.common.material.TextureRepacker;
import cam72cam.mod.model.common.material.UVConverter;
import cam72cam.mod.model.common.util.FaceUtils;
import cam72cam.mod.model.common.util.Buffers;
import cam72cam.mod.model.common.util.MalformedModelException;
import cam72cam.mod.resource.Identifier;
import cam72cam.mod.serialization.ResourceCache;
import it.unimi.dsi.fastutil.ints.*;
import it.unimi.dsi.fastutil.objects.Object2IntArrayMap;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.*;

public class SimpleModelBuilder implements IModelBuilder {
    private final Identifier modelLoc;
    private final Set<String> variants;

    // 3 floats per vertex (x, y, z)
    private Buffers.FloatBuffer posIndices = new Buffers.FloatBuffer(1024);
    // 2 floats per uv (u, v)
    private Buffers.FloatBuffer uvIndices = new Buffers.FloatBuffer(1024);
    // 3 floats per normal (x, y, z)
    private Buffers.FloatBuffer normIndices = new Buffers.FloatBuffer(1024);
    // 4 floats per color (r, g, b, a)
    private Buffers.FloatBuffer colorIndices = new Buffers.FloatBuffer(1024);
    // Internal scale for positions when building
    private final double scale;
    // Cacheable input supplier
    private final ResourceCache.ResourceProvider input;
    private final IFaceBuilder faceBuilder = new SimpleFaceBuilder();

    // 4 ints per vert (posIdx, uvIdx, normIdx, colorIdx)
    private static final int STRIDE = 4;
    // 3 verts (12 ints) per triangle
    private Buffers.IntBuffer faceBuffer = new Buffers.IntBuffer(1024);
    // 1 int per face for material indexing
    private Buffers.IntBuffer materialByFace = new Buffers.IntBuffer(1024);

    private final List<Material> materials = new ArrayList<>();
    private final Object2IntArrayMap<String> materialIds = new Object2IntArrayMap<>();
    private final IntArraySet usedMaterials = new IntArraySet(); // Useful when repacking UVs
    private int currMaterial;
    private TextureRepacker repacker;

    private final List<String> groupNames = new ArrayList<>();
    // Start face of each group in declaration order plus 1 trailing sentinel to make the range left-closed/right-open
    private final IntArrayList groupStartFaces = new IntArrayList();
    // Target group indices sorted by name, for build() to read when building actual VBO
    private int[] groupOrder = new int[0];
    private boolean smoothShading;

    private final LinkedHashMap<String, ModelGroup> groups = new LinkedHashMap<>();

    // quick fallback for legacy rendering pipeline
    private boolean hasNormal = true;
    private boolean finished = false;

    public SimpleModelBuilder(Identifier modelLoc, double scale, Collection<String> variants, ResourceCache.ResourceProvider input) {
        this.modelLoc = modelLoc;
        this.scale = scale;
        this.input = input;
        if (variants == null || variants.isEmpty()) {
            this.variants = new HashSet<>(Collections.singleton(""));
        } else {
            this.variants = new HashSet<>(variants);
        }
        // Record the model file's hash so cache invalidation notices source edits.
        input.apply(modelLoc);
        // Faces without an explicit usemtl resolve to the default material
        materials.add(new Material(this, "undefined"));
        materialIds.defaultReturnValue(-1);
        materialIds.put("undefined", 0);
        currMaterial = 0;
        // Add default group
        newModelGroup("defaultName");
    }

    @Override
    public Identifier getModelLoc() {
        return modelLoc;
    }

    @Override
    public void newModelGroup(String name) {
        groupNames.add(name);
        groupStartFaces.add(faceBuffer.size() / (3 * STRIDE));
    }

    @Override
    public void setCurrentMaterial(Material mat) {
        checkUnfinished();
        int id = materialIds.getInt(mat.name);
        if (id == materialIds.defaultReturnValue()) {
            id = materials.size();
            materialIds.put(mat.name, materials.size());
            materials.add(mat);
        }
        currMaterial = id;
    }

    @Override
    public int addIndexedVert(float x, float y, float z) {
        checkUnfinished();
        if (Float.isNaN(x) || Float.isNaN(y) || Float.isNaN(z)) {
            throw new MalformedModelException("Model %s contain NaN values in position definition", modelLoc.toString());
        }
        int index = posIndices.size() / 3;
        posIndices.add((float) (x * scale));
        posIndices.add((float) (y * scale));
        posIndices.add((float) (z * scale));
        return index;
    }

    @Override
    public int addIndexedUv(float u, float v) {
        checkUnfinished();
        if (Float.isNaN(u) || Float.isNaN(v)) {
            throw new MalformedModelException("Model %s contain NaN values in uv definition", modelLoc.toString());
        }
        int index = uvIndices.size() / 2;
        uvIndices.add(u);
        uvIndices.add(v);
        return index;
    }

    @Override
    public int addIndexedNormal(float nx, float ny, float nz) {
        checkUnfinished();
        if (Float.isNaN(nx) || Float.isNaN(ny) || Float.isNaN(nz)) {
            throw new MalformedModelException("Model %s contain NaN values in normal definition", modelLoc.toString());
        }
        // Normalize
        double lengthSq = nx * nx + ny * ny + nz * nz;
        if (Math.abs(lengthSq - 1.0) > 1e-8) {
            double factor = 1 / Math.sqrt(lengthSq);
            nx = (float) (nx * factor);
            ny = (float) (ny * factor);
            nz = (float) (nz * factor);
        }
        int index = normIndices.size() / 3;
        normIndices.add(nx);
        normIndices.add(ny);
        normIndices.add(nz);
        return index;
    }

    @Override
    public int addIndexedColor(float r, float g, float b, float a) {
        checkUnfinished();
        if (Float.isNaN(r) || Float.isNaN(g) || Float.isNaN(b) || Float.isNaN(a)) {
            throw new MalformedModelException("Model %s contain NaN values in color definition", modelLoc.toString());
        }
        int index = colorIndices.size() / 4;
        colorIndices.add(r);
        colorIndices.add(g);
        colorIndices.add(b);
        colorIndices.add(a);
        return index;
    }

    @Override
    public IFaceBuilder newFace() {
        checkUnfinished();
        return faceBuilder;
    }

    @Override
    public void doSmoothShading() {
        checkUnfinished();
        this.smoothShading = true;
    }

    @Override
    public InputStream open(Identifier id) {
        // Via cache, records file modified time to invalid cache
        return new ByteArrayInputStream(input.apply(id));
    }

    public Collection<ModelGroup> getValidGroups() {
        checkFinished();
        return groups.values();
    }

    public boolean isSmoothShading() {
        checkFinished();
        return smoothShading;
    }

    public void finish() {
        checkUnfinished();

        int triCount = faceBuffer.size() / (3 * STRIDE);
        int groupCount = groupNames.size();

        // Sentinel so every group's source range is [starts[i], starts[i + 1])
        groupStartFaces.add(triCount);
        int[] order = new int[groupCount];
        for (int i = 0; i < groupCount; i++) {
            order[i] = i;
        }
        IntArrays.quickSort(order, new AbstractIntComparator() {
            @Override
            public int compare(int a, int b) {
                return groupNames.get(a).compareTo(groupNames.get(b));
            }
        });
        groupOrder = order;

        // Build groups data
        BitSet usedVerts = new BitSet(posIndices.size() / 3);
        float[] positions = posIndices.raw();
        int[] pointIdx = new int[posIndices.size() / 3]; // reused, valid range is [0, pointCount)

        // Walk groups in name order. Bounds are computed from the source (not yet reordered) faces,
        // while each group stores the contiguous range build() will place it at.
        int newStart = 0;
        for (int i = 0; i < groupCount; i++) {
            int groupIdx = groupOrder[i];
            int srcStart = groupStartFaces.getInt(groupIdx);
            int srcEnd = groupStartFaces.getInt(groupIdx + 1); // exclusive
            int count = srcEnd - srcStart;

            if (count <= 0) {
                //Skip empty groups
                continue;
            }

            int pointCnt = 0;
            usedVerts.clear();
            for (int tri = srcStart; tri < srcEnd; tri++) {
                int idx = tri * 3 * STRIDE;

                // De-duplicated vertex data for group building
                for (int k = 0; k < 3; k++) {
                    int posIdx = faceBuffer.get(idx + k * STRIDE);
                    if (!usedVerts.get(posIdx)) {
                        usedVerts.set(posIdx);
                        pointIdx[pointCnt++] = posIdx;
                    }
                }

                // Build UV repacking data
                {
                    Material mat = materials.get(materialByFace.get(tri));
                    int u0 = faceBuffer.get(idx + 1);
                    int u1 = faceBuffer.get(idx + STRIDE + 1);
                    int u2 = faceBuffer.get(idx + STRIDE * 2 + 1);
                    if (u0 < 0 || u1 < 0 || u2 < 0) {
                        continue;
                    }
                    float vminU = Math.min(uvIndices.get(u0 * 2), Math.min(uvIndices.get(u1 * 2), uvIndices.get(u2 * 2)));
                    float vmaxU = Math.max(uvIndices.get(u0 * 2), Math.max(uvIndices.get(u1 * 2), uvIndices.get(u2 * 2)));
                    float vminV = Math.min(uvIndices.get(u0 * 2 + 1), Math.min(uvIndices.get(u1 * 2 + 1), uvIndices.get(u2 * 2 + 1)));
                    float vmaxV = Math.max(uvIndices.get(u0 * 2 + 1), Math.max(uvIndices.get(u1 * 2 + 1), uvIndices.get(u2 * 2 + 1)));
                    int offU = (int) Math.floor(vminU);
                    int offV = (int) Math.floor(vminV);
                    mat.copiesOnU = Math.max(mat.copiesOnU, (int) Math.ceil(vmaxU - offU));
                    mat.copiesOnV = Math.max(mat.copiesOnV, (int) Math.ceil(vmaxV - offV));
                }
            }
            String name = groupNames.get(groupIdx);
            groups.put(name, ModelGroup.buildGroup(name, newStart, newStart + count - 1, positions, pointIdx, pointCnt));
            newStart += count;
        }

        // Build the texture atlas, uv conversion are done later in build() to avoid large arrays
        Set<Material> used = new HashSet<>();
        if (Config.getMaxTextureSize() > 0) {
            // Only pack texture on client and leave empty collection for repacker on server
            for (int i : usedMaterials) {
                used.add(materials.get(i));
            }
        }
        repacker = new TextureRepacker(this, used, variants);

        finished = true;
    }

    public ByteBuffer build() {
        ByteBuffer buff;
        if (hasNormal) {
            buff = build(VAOLayout.POS_TEX_COLOR_NORMAL);
        } else {
            buff = build(VAOLayout.POS_TEX_COLOR);
        }
        // Since this is only called in ModelCache and only called once we can safely destroy cache here
        this.posIndices = null;
        this.uvIndices = null;
        this.normIndices = null;
        this.colorIndices = null;
        this.faceBuffer = null;
        this.materialByFace = null;
        return buff;
    }

    public ByteBuffer build(VAOLayout layout) {
        checkFinished();

        int strideF = layout.getStride();
        int triCount = faceBuffer.size() / (3 * STRIDE);
        ByteBuffer data = ByteBuffer.allocate(triCount * 3 * strideF * Float.BYTES);
        FloatBuffer fb = data.asFloatBuffer();

        int posOff = layout.getOffset(VAOLayout.Usage.POSITION);
        int uvOff = layout.getOffset(VAOLayout.Usage.UV);
        int colorOff = layout.getOffset(VAOLayout.Usage.COLOR);
        int normalOff = layout.getOffset(VAOLayout.Usage.NORMAL);

        // Emit faces in the final (name-sorted) group order into the VBO
        int outputPtr = 0;
        for (int gi : groupOrder) {
            int srcStart = groupStartFaces.getInt(gi);
            int srcEnd = groupStartFaces.getInt(gi + 1); // exclusive
            for (int tri = srcStart; tri < srcEnd; tri++) {
                int b = tri * 3 * STRIDE;
                int posIdx0 = faceBuffer.get(b);
                int posIdx1 = faceBuffer.get(b + STRIDE);
                int posIdx2 = faceBuffer.get(b + STRIDE * 2);

                float paX = posIndices.get(posIdx0 * 3), paY = posIndices.get(posIdx0 * 3 + 1), paZ = posIndices.get(posIdx0 * 3 + 2);
                float pbX = posIndices.get(posIdx1 * 3), pbY = posIndices.get(posIdx1 * 3 + 1), pbZ = posIndices.get(posIdx1 * 3 + 2);
                float pcX = posIndices.get(posIdx2 * 3), pcY = posIndices.get(posIdx2 * 3 + 1), pcZ = posIndices.get(posIdx2 * 3 + 2);

                Material mat = materials.get(materialByFace.get(tri));

                // Transform atlas UV
                UVConverter converter = null;
                int offU = 0;
                int offV = 0;
                if (uvOff != -1) {
                    converter = repacker.converters.get(mat.name);
                    int uIdx0 = faceBuffer.get(b + 1);
                    int uIdx1 = faceBuffer.get(b + STRIDE + 1);
                    int uIdx2 = faceBuffer.get(b + STRIDE * 2 + 1);
                    if (uIdx0 >= 0 && uIdx1 >= 0 && uIdx2 >= 0) {
                        offU = (int) Math.floor(Math.min(uvIndices.get(uIdx0 * 2), Math.min(uvIndices.get(uIdx1 * 2), uvIndices.get(uIdx2 * 2))));
                        offV = (int) Math.floor(Math.min(uvIndices.get(uIdx0 * 2 + 1), Math.min(uvIndices.get(uIdx1 * 2 + 1), uvIndices.get(uIdx2 * 2 + 1))));
                    }
                }

                for (int k = 0; k < 3; k++) {
                    // Output slot follows the reordered group layout
                    int vert = outputPtr * 3 + k;
                    int base = vert * strideF;

                    float pX = k == 0 ? paX : (k == 1 ? pbX : pcX);
                    float pY = k == 0 ? paY : (k == 1 ? pbY : pcY);
                    float pZ = k == 0 ? paZ : (k == 1 ? pbZ : pcZ);

                    int uvIdx = faceBuffer.get(b + k * STRIDE + 1);
                    int nrmIdx = faceBuffer.get(b + k * STRIDE + 2);

                    fb.put(base + posOff, pX);
                    fb.put(base + posOff + 1, pY);
                    fb.put(base + posOff + 2, pZ);

                    if (uvOff != -1) {
                        // Converted into atlas space on the fly, with 0.5 as fallback if missing
                        float u = uvIdx >= 0 ? uvIndices.get(uvIdx * 2) : 0.5f;
                        float v = uvIdx >= 0 ? uvIndices.get(uvIdx * 2 + 1) : 0.5f;
                        if (converter != null) {
                            u = converter.convertU(u - offU);
                            v = converter.convertV(v - offV);
                        }
                        fb.put(base + uvOff, u);
                        fb.put(base + uvOff + 1, v);
                    }

                    if (colorOff != -1) {
                        int colorIdx = faceBuffer.get(b + k * STRIDE + 3);
                        if (colorIdx >= 0) {
                            // Material color is multiplied by the vert color
                            int colorBase = colorIdx * 4;
                            fb.put(base + colorOff, mat.r * colorIndices.get(colorBase));
                            fb.put(base + colorOff + 1, mat.g * colorIndices.get(colorBase + 1));
                            fb.put(base + colorOff + 2, mat.b * colorIndices.get(colorBase + 2));
                            fb.put(base + colorOff + 3, mat.a * colorIndices.get(colorBase + 3));
                        } else {
                            // Treat no color as white
                            fb.put(base + colorOff, mat.r);
                            fb.put(base + colorOff + 1, mat.g);
                            fb.put(base + colorOff + 2, mat.b);
                            fb.put(base + colorOff + 3, mat.a);
                        }
                    }

                    if (normalOff != -1) {
                        if (nrmIdx >= 0) {
                            fb.put(base + normalOff, normIndices.get(nrmIdx * 3));
                            fb.put(base + normalOff + 1, normIndices.get(nrmIdx * 3 + 1));
                            fb.put(base + normalOff + 2, normIndices.get(nrmIdx * 3 + 2));
                        } else {
                            // Generate normal
                            // pb.subtract(pa).crossProduct(pc.subtract(pa)).normalize()
                            float abX = pbX - paX, abY = pbY - paY, abZ = pbZ - paZ;
                            float acX = pcX - paX, acY = pcY - paY, acZ = pcZ - paZ;
                            float nx = abY * acZ - abZ * acY, ny = abZ * acX - abX * acZ, nz = abX * acY - abY * acX;
                            double lenSqr = nx * nx + ny * ny + nz * nz;
                            if (lenSqr < 1e-8) {
                                nx = 0;
                                ny = 0;
                                nz = 0;
                            } else {
                                double inv = 1 / Math.sqrt(lenSqr);
                                nx = (float) (nx * inv);
                                ny = (float) (ny * inv);
                                nz = (float) (nz * inv);
                            }
                            fb.put(base + normalOff, nx);
                            fb.put(base + normalOff + 1, ny);
                            fb.put(base + normalOff + 2, nz);
                        }
                    }
                }
                outputPtr++;
            }
        }

        return data;
    }

    public TextureRepacker getRepacker() {
        checkFinished();
        return repacker;
    }

    public boolean hasNormal() {
        return hasNormal;
    }

    private void checkUnfinished() {
        if (finished) {
            throw new IllegalStateException("Model builder already finished");
        }
    }
    private void checkFinished() {
        if (!finished) {
            throw new IllegalStateException("Must call finish() before this method");
        }
    }

    public class SimpleFaceBuilder implements IFaceBuilder {
        private final Buffers.IntBuffer buffer = new Buffers.IntBuffer(4 * STRIDE);

        @Override
        public IFaceBuilder addVert(int posIdx, int uvIdx, int normalIdx) {
            return addVert(posIdx, uvIdx, normalIdx, -1);
        }

        @Override
        public IFaceBuilder addVert(int posIdx, int uvIdx, int normalIdx, int colorIdx) {
            if (posIdx == -1) {
                throw new MalformedModelException("Unable to read geometry data of model because vertex position is broken!", modelLoc);
            } else if (normalIdx == -1) {
                // A quick fallback for now
                SimpleModelBuilder.this.hasNormal = false;
            }
            buffer.add(posIdx);
            buffer.add(uvIdx);
            buffer.add(normalIdx);
            buffer.add(colorIdx);
            return this;
        }

        @Override
        public void end() {
            int vertCount = buffer.size() / STRIDE;
            if (vertCount < 3) {
                buffer.clear();
                return;
            }

            if (vertCount == 3) {
                for (int k = 0; k < 3; k++) {
                    int base = k * STRIDE;
                    faceBuffer.add(buffer.get(base));
                    faceBuffer.add(buffer.get(base + 1));
                    faceBuffer.add(buffer.get(base + 2));
                    faceBuffer.add(buffer.get(base + 3));
                }
                materialByFace.add(currMaterial);
                usedMaterials.add(currMaterial);
            } else {
                int[] indices;
                if (vertCount == 4) {
                    // Positions are the first int of each STRIDE-wide vertex block.
                    indices = FaceUtils.triangulateQuad(posIndices.raw(),
                                  buffer.get(0), buffer.get(STRIDE), buffer.get(2 * STRIDE), buffer.get(3 * STRIDE));
                } else {
                    float[] positions = new float[vertCount * 3];
                    for (int i = 0, vertex = 0; i < buffer.size(); i += STRIDE, vertex++) {
                        int p = buffer.get(i);
                        positions[vertex * 3] = posIndices.get(p * 3);
                        positions[vertex * 3 + 1] = posIndices.get(p * 3 + 1);
                        positions[vertex * 3 + 2] = posIndices.get(p * 3 + 2);
                    }
                    indices = FaceUtils.triangulatePolygon(positions);
                }

                // materialByFace is one entry per triangle, so add it once per 3 vertices
                for (int t = 0; t < indices.length; t += 3) {
                    for (int k = 0; k < 3; k++) {
                        int i = indices[t + k];
                        faceBuffer.add(buffer.get(i * STRIDE));
                        faceBuffer.add(buffer.get(i * STRIDE + 1));
                        faceBuffer.add(buffer.get(i * STRIDE + 2));
                        faceBuffer.add(buffer.get(i * STRIDE + 3));
                    }
                    materialByFace.add(currMaterial);
                    usedMaterials.add(currMaterial);
                }
            }

            buffer.clear();
        }
    }
}
