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
 * Metasequoia MQO/MQOZ text parser for format version 1.2+.<br>
 * This parser parses 1 mqo unit as 1 decimetre in honor of RTM.
 */
public class MQOParser {
    public static final String EXTENSION = "mqo";
    public static final String ZIP_EXTENSION = "mqoz";
    // mirror_axis bitmasks, contain the copies need making
    // X = 1, Y = 1 << 1, Z = 1 << 2
    private static final int[][] MIRROR_MASKS = {
            {0},                      // No mirror
            {0, 1},                   // X
            {0, 2},                   // Y
            {0, 1, 2, 3},             // X Y (original + X copy + Y copy + X&Y copy)
            {0, 4},                   // Z
            {0, 1, 4, 5},             // X Z
            {0, 2, 4, 6},             // Y Z
            {0, 1, 2, 3, 4, 5, 6, 7}  // X Y Z
    };
    private static final int[] NO_MIRROR = MIRROR_MASKS[0];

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
        String[] header = line.split(" ");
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
        int[] uvScratch = new int[0];
        int[] colorScratch = new int[0];

        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.equals("}")) {
                inMaterial = inVertex = inFace = false;
                continue;
            }

            if (inMaterial) {
                boolean quoted = line.charAt(0) == '"';
                int end = quoted ? line.indexOf('"', 1) : line.indexOf(' ');
                String name = line.substring(quoted ? 1 : 0, end < 0 ? line.length() : end);

                float r = 1, g = 1, b = 1, a = 1;
                String col = attribute(line, "col(");
                if (col != null) {
                    String[] parsed = col.split(" ");
                    r = Float.parseFloat(parsed[0]); g = Float.parseFloat(parsed[1]); b = Float.parseFloat(parsed[2]); a = Float.parseFloat(parsed[3]);
                }

                Material material = new Material(builder, name, r, g, b, a);
                String tex = attribute(line, "tex(");
                if (tex != null) {
                    tex = unquote(tex).replace('\\', '/');
                    if (!tex.isEmpty()) {
                        material.setAlbedo(tex).defaultSpecular().defaultNormal();
                    }
                }
                String bump = attribute(line, "bump(");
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
                float x = Float.parseFloat(values[0]);
                float y = Float.parseFloat(values[1]);
                float z = Float.parseFloat(values[2]);
                int[] masks = mirror != 0 ? mirrorMasks : NO_MIRROR;
                for (int mask : masks) {
                    float px = (mask & 1) != 0 ? -x : x, py = (mask & 2) != 0 ? -y : y, pz = (mask & 4) != 0 ? -z : z;
                    px *= scaleX; py *= scaleY; pz *= scaleZ;

                    float rx = px * cosH + pz * sinH;
                    float rz = -px * sinH + pz * cosH;
                    float ry = py * cosP - rz * sinP;
                    rz = py * sinP + rz * cosP;
                    float bx = rx * cosB - ry * sinB;
                    py = rx * sinB + ry * cosB;
                    vertexMap.add(builder.addIndexedVert((bx + transX) / 10, (py + transY) / 10, (rz + transZ) / 10));
                }
                continue;
            }

            if (inFace) {
                String[] vertices = attribute(line, "V(").split(" ");
                String uv = attribute(line, "UV(");
                float[] uvs = uv == null ? null : floats(uv);
                String col = attribute(line, "COL(");
                String[] colors = col == null ? null : col.split(" ");
                String material = attribute(line, "M(");
                int materialIndex = material == null ? -1 : Integer.parseInt(material);
                builder.setCurrentMaterial(materialIndex < 0 ? fallbackMaterial : materials.get(materialIndex));

                if (uvScratch.length < vertices.length) {
                    uvScratch = new int[vertices.length];
                }
                int[] uvIndices = uvScratch;
                if (colorScratch.length < vertices.length) {
                    colorScratch = new int[vertices.length];
                }
                int[] colorIndices = colorScratch;
                for (int i = 0; i < vertices.length; i++) {
                    uvIndices[i] = uvs == null ? -1 : builder.addIndexedUv(uvs[i * 2], 1 - uvs[i * 2 + 1]);
                    if (colors == null) {
                        colorIndices[i] = -1;
                    } else {
                        int argb = Integer.parseUnsignedInt(colors[i]);
                        colorIndices[i] = builder.addIndexedColor(
                                (argb & 0xFF) / 255f,
                                ((argb >>> 8) & 0xFF) / 255f,
                                ((argb >>> 16) & 0xFF) / 255f,
                                ((argb >>> 24) & 0xFF) / 255f);
                    }
                }

                int[] masks = mirror != 0 ? mirrorMasks : NO_MIRROR;
                for (int copy = 0; copy < masks.length; copy++) {
                    boolean reverse = (Integer.bitCount(masks[copy]) & 1) != 0;
                    IModelBuilder.IFaceBuilder face = builder.newFace();
                    for (int i = 0; i < vertices.length; i++) {
                        int vi = reverse ? vertices.length - 1 - i : i;
                        int local = Integer.parseInt(vertices[vi]);
                        face.addVert(vertexMap.getInt(local * masks.length + copy), uvIndices[vi], -1, colorIndices[vi]);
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
                    if (brace >= 0) {
                        name = name.substring(0, brace).trim();
                    }
                    builder.newModelGroup(unquote(name));
                    vertexMap.clear();
                    mirrorMasks = NO_MIRROR;
                    scaleX = scaleY = scaleZ = 1;
                    transX = transY = transZ = 0;
                    sinH = sinP = sinB = 0; cosH = cosP = cosB = 1;
                    mirror = mirrorAxis = 0;
                    break;
                }
                case "vertex":
                    inVertex = true;
                    break;
                case "face":
                    inFace = true;
                    break;
                case "translation": {
                    float[] values = floats(content);
                    transX = values[0]; transY = values[1]; transZ = values[2];
                    break;
                }
                case "scale": {
                    float[] values = floats(content);
                    scaleX = values[0]; scaleY = values[1]; scaleZ = values[2];
                    break;
                }
                case "rotation": {
                    float[] values = floats(content);
                    sinH = (float) Math.sin(values[0]); cosH = (float) Math.cos(values[0]);
                    sinP = (float) Math.sin(values[1]); cosP = (float) Math.cos(values[1]);
                    sinB = (float) Math.sin(values[2]); cosB = (float) Math.cos(values[2]);
                    break;
                }
                case "mirror":
                    mirror = Integer.parseInt(content);
                    if (mirror != 0 && mirrorAxis == 0) {
                        mirrorAxis = 1;
                        mirrorMasks = MIRROR_MASKS[1];
                    }
                    break;
                case "mirror_axis": {
                    mirrorAxis = Integer.parseInt(content) & 0b111;
                    mirrorMasks = MIRROR_MASKS[mirrorAxis];
                    break;
                }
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

    private static String attribute(String line, String prefix) {
        int start = line.indexOf(prefix);
        if (start < 0) {
            return null;
        }
        int val = start + prefix.length();
        String result = line.substring(val, line.indexOf(')', val));
        return unquote(result);
    }

    private static String unquote(String value) {
        return value.length() > 1 && value.charAt(0) == '"' ? value.substring(1, value.length() - 1) : value;
    }

    private static float[] floats(String value) {
        String[] parts = value.split(" ");
        float[] result = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Float.parseFloat(parts[i]);
        }
        return result;
    }
}
