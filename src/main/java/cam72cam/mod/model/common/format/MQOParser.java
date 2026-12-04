//AI Generated, need optimize
package cam72cam.mod.model.common.format;

import cam72cam.mod.model.common.material.Material;
import cam72cam.mod.model.common.mesh.IModelBuilder;
import cam72cam.mod.model.common.util.MalformedModelException;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Metasequoia MQO/MQOZ {@link Parser} implementation, supporting the text based document format
 * version 1.2 and newer.
 *
 * <p>MQO files are made of nested chunks, for example:</p>
 * <pre>{@code
 * Metasequoia Document
 * Format Text Ver 1.2
 * Material 1 {
 *     "mat" col(1.0 1.0 1.0 1.0) tex("tex/mat.png") bump("tex/mat_n.png")
 * }
 * Object "body" {
 *     vertex 3 {
 *         0 0 0
 *         1 0 0
 *         0 1 0
 *     }
 *     face 1 {
 *         3 V(0 1 2) M(0) UV(0 0 1 0 0 1)
 *     }
 * }
 * }</pre>
 *
 * <p>MQOZ is a zip archive containing an MQO document (plus optional .mqx and thumbnail entries);
 * the first <code>.mqo</code> entry is parsed with the same code path as a plain MQO file.</p>
 *
 * <p>The specification allows a space or a tab as delimiter, but the documented export format
 * strings use single spaces between values (tabs are only used for indentation). This parser
 * follows that export format: lines are trimmed, tabs are treated as spaces, and values are split
 * on single spaces. There is no general purpose tokenizer.</p>
 *
 * <p>Geometry and groups are owned by the {@link IModelBuilder}. The parser keeps only the
 * temporary material table, the per-object local-to-global vertex map and the current object
 * transform/mirror state.</p>
 *
 * <p>Texture paths are interpreted relative to the model. The <code>bump</code> mapping is used as
 * the normal map and <code>alpha</code> mappings are ignored. Object scale, HPB rotation (radians,
 * H around Y, P around X, B around Z, applied in that order) and translation are baked into the
 * vertices. Mirror copies are generated in local space before the object transform; connector
 * faces and <code>mirror_dis</code> for joined mirrors are not used. Lathe metadata is ignored.
 * Only the text <code>vertex</code>/<code>face</code> representation is supported; the obsolete
 * binary <code>BVertex</code> chunks are not handled.</p>
 */
public class MQOParser {
    public static final String EXTENSION = "mqo";
    public static final String ZIP_EXTENSION = "mqoz";
    private static final int[] NO_MIRROR = {0};

    public static void parse(final IModelBuilder builder) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(builder.open(builder.getModelLoc()), StandardCharsets.UTF_8))) {
            parseModel(reader, builder);
        }
    }

    /** Parses the first <code>.mqo</code> entry of an MQOZ archive. */
    public static void parseMqoz(final IModelBuilder builder) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(builder.open(builder.getModelLoc()), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".mqo")) {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8))) {
                        parseModel(reader, builder);
                    }
                    return;
                }
            }
        }
        throw new MalformedModelException("Model %s is marked as .mqoz but does not contain a .mqo file", builder.getModelLoc());
    }

    private static void parseModel(BufferedReader reader, IModelBuilder builder) throws IOException {
        String line = reader.readLine();
        if (line != null && line.startsWith("\uFEFF")) {
            line = line.substring(1);
        }
        if (line == null || !line.trim().equalsIgnoreCase("Metasequoia Document")) {
            throw new MalformedModelException("Model %s is not a Metasequoia document", builder.getModelLoc());
        }

        // Header check
        line = reader.readLine();
        if (line == null) {
            throw new MalformedModelException("Model %s is empty", builder.getModelLoc());
        }
        String[] header = line.trim().split(" ");
        if (header.length < 4
                || !header[0].equalsIgnoreCase("format")
                || !header[1].equalsIgnoreCase("text")
                || !header[2].equalsIgnoreCase("ver")
                || Float.parseFloat(header[3]) < 1.2f) {
            throw new MalformedModelException("Model %s is not a supported MQO document (Format Text Ver 1.2 or newer is required)", builder.getModelLoc());
        }

        List<Material> materials = new ArrayList<>();
        Material fallbackMaterial = new Material(builder, "undefined");
        IntList vertexMap = new IntArrayList();
        int[] mirrorMasks = NO_MIRROR;
        float scaleX = 1, scaleY = 1, scaleZ = 1;
        float transX = 0, transY = 0, transZ = 0;
        float sinH = 0, cosH = 1, sinP = 0, cosP = 1, sinB = 0, cosB = 1;
        int mirror = 0, mirrorAxis = 0;
        boolean inMaterial = false, inVertex = false, inFace = false;

        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            line = line.replace('\t', ' ');
            if (line.equals("}")) {
                inMaterial = inVertex = inFace = false;
                continue;
            }

            if (inMaterial) {
                String name;
                if (line.charAt(0) == '"') {
                    name = line.substring(1, line.indexOf('"', 1));
                } else {
                    int space = line.indexOf(' ');
                    name = space < 0 ? line : line.substring(0, space);
                }

                float r = 1, g = 1, b = 1, a = 1;
                String col = attribute(line, "col");
                if (col != null) {
                    String[] values = col.trim().split(" ");
                    r = Float.parseFloat(values[0]);
                    g = Float.parseFloat(values[1]);
                    b = Float.parseFloat(values[2]);
                    a = Float.parseFloat(values[3]);
                }

                Material material = new Material(builder, name, r, g, b, a);
                String tex = attribute(line, "tex");
                if (tex != null) {
                    tex = unquote(tex).replace('\\', '/');
                    if (!tex.isEmpty()) {
                        material.setAlbedo(tex).defaultSpecular().defaultNormal();
                    }
                }
                String bump = attribute(line, "bump");
                if (bump != null) {
                    bump = unquote(bump).replace('\\', '/');
                    if (!bump.isEmpty()) {
                        material.setNormal(bump);
                    }
                }
                materials.add(material);
                continue;
            }

            if (inVertex) {
                String[] values = line.split(" ");
                float x = Float.parseFloat(values[0]), y = Float.parseFloat(values[1]), z = Float.parseFloat(values[2]);
                int[] masks = mirror != 0 ? mirrorMasks : NO_MIRROR;
                for (int mask : masks) {
                    float px = (mask & 1) != 0 ? -x : x, py = (mask & 2) != 0 ? -y : y, pz = (mask & 4) != 0 ? -z : z;
                    px *= scaleX; py *= scaleY; pz *= scaleZ;
                    float rx = px * cosH + pz * sinH, rz = -px * sinH + pz * cosH;
                    float ry = py * cosP - rz * sinP;
                    rz = py * sinP + rz * cosP;
                    float bx = rx * cosB - ry * sinB;
                    py = rx * sinB + ry * cosB;
                    vertexMap.add(builder.addIndexedVert(bx + transX, py + transY, rz + transZ));
                }
                continue;
            }

            if (inFace) {
                String[] vertices = attribute(line, "V").trim().split(" ");
                String uv = attribute(line, "UV");
                String[] uvs = uv == null ? null : uv.trim().split(" ");
                String material = attribute(line, "M");
                int materialIndex = material == null ? -1 : Integer.parseInt(material.trim());
                builder.setCurrentMaterial(materialIndex < 0 ? fallbackMaterial : materials.get(materialIndex));

                int[] uvIndices = new int[vertices.length];
                for (int i = 0; i < vertices.length; i++) {
                    uvIndices[i] = uvs == null ? -1 : builder.addIndexedUv(Float.parseFloat(uvs[i * 2]), 1 - Float.parseFloat(uvs[i * 2 + 1]));
                }

                int[] masks = mirror != 0 ? mirrorMasks : NO_MIRROR;
                for (int copy = 0; copy < masks.length; copy++) {
                    boolean reverse = (Integer.bitCount(masks[copy]) & 1) != 0;
                    IModelBuilder.IFaceBuilder face = builder.newFace();
                    for (int i = 0; i < vertices.length; i++) {
                        int vi = reverse ? vertices.length - 1 - i : i;
                        int local = Integer.parseInt(vertices[vi]);
                        face.addVert(vertexMap.getInt(local * masks.length + copy), uvIndices[vi], -1);
                    }
                    face.end();
                }
                continue;
            }

            int firstSpace = line.indexOf(' ');
            String cmd = (firstSpace < 0 ? line : line.substring(0, firstSpace)).toLowerCase(Locale.ROOT);
            String content = line.substring(cmd.length()).trim();
            switch (cmd) {
                case "material":
                    inMaterial = true;
                    break;
                case "object": {
                    String name = content;
                    int brace = name.lastIndexOf('{');
                    if (brace >= 0) name = name.substring(0, brace).trim();
                    builder.newModelGroup(unquote(name));
                    vertexMap.clear();
                    mirrorMasks = NO_MIRROR;
                    scaleX = scaleY = scaleZ = 1;
                    transX = transY = transZ = 0;
                    sinH = sinP = sinB = 0; cosH = cosP = cosB = 1;
                    mirror = 0; mirrorAxis = 0;
                    break;
                }
                case "scale": {
                    String[] values = content.split(" ");
                    scaleX = Float.parseFloat(values[0]); scaleY = Float.parseFloat(values[1]); scaleZ = Float.parseFloat(values[2]);
                    break;
                }
                case "rotation": {
                    String[] values = content.split(" ");
                    double h = Float.parseFloat(values[0]), p = Float.parseFloat(values[1]), b = Float.parseFloat(values[2]);
                    sinH = (float) Math.sin(h); cosH = (float) Math.cos(h);
                    sinP = (float) Math.sin(p); cosP = (float) Math.cos(p);
                    sinB = (float) Math.sin(b); cosB = (float) Math.cos(b);
                    break;
                }
                case "translation": {
                    String[] values = content.split(" ");
                    transX = Float.parseFloat(values[0]); transY = Float.parseFloat(values[1]); transZ = Float.parseFloat(values[2]);
                    break;
                }
                case "mirror":
                    mirror = Integer.parseInt(content);
                    if (mirror != 0 && mirrorAxis == 0) { mirrorAxis = 1; mirrorMasks = new int[] {0, 1}; }
                    break;
                case "mirror_axis": {
                    mirrorAxis = Integer.parseInt(content) & 0b111;
                    mirrorMasks = new int[1 << Integer.bitCount(mirrorAxis)];
                    int index = 0;
                    for (int mask = 0; mask < 8; mask++) {
                        if ((mask & ~mirrorAxis) == 0)
                            mirrorMasks[index++] = mask;
                    }
                    break;
                }
                case "vertex":
                    inVertex = true;
                    break;
                case "face":
                    inFace = true;
                    break;
                case "shading":
                    if (content.equals("1")) {
                        builder.doSmoothShading();
                    }
                    break;
                case "trialnoise":
                    throw new MalformedModelException("Trial version MQO documents are not supported: %s", builder.getModelLoc());
                default:
                    if (line.endsWith("{")) {
                        // Skip chunks that do not contribute geometry (Scene, BVertex, vertexattr/uid, Blob, ...)
                        int depth = 1;
                        while (depth > 0 && (line = reader.readLine()) != null) {
                            for (int i = 0; i < line.length(); i++) {
                                char c = line.charAt(i);
                                if (c == '{') {
                                    depth++;
                                } else if (c == '}') {
                                    depth--;
                                }
                            }
                        }
                    }
                    break;
            }
        }
    }

    private static String attribute(String line, String key) {
        int start = line.indexOf(key + '(');
        if (start < 0) {
            return null;
        }
        int valueStart = start + key.length() + 1;
        if (line.charAt(valueStart) == '"') {
            return line.substring(valueStart, line.indexOf('"', valueStart + 1) + 1);
        }
        return line.substring(valueStart, line.indexOf(')', valueStart));
    }

    private static String unquote(String value) {
        return value.length() > 1 && value.charAt(0) == '"' ? value.substring(1, value.length() - 1) : value;
    }
}
