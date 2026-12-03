//AI Generated, need optimize
package cam72cam.mod.model.common.format;

import cam72cam.mod.model.common.material.Material;
import cam72cam.mod.model.common.mesh.IModelBuilder;
import cam72cam.mod.model.common.util.MalformedModelException;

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
 * <p>Geometry and groups are owned by the {@link IModelBuilder}. The only state kept while
 * parsing is the temporary material index table required to resolve <code>M(...)</code>
 * references, plus the first global vertex index of the object currently being read.</p>
 *
 * <p>Texture paths are interpreted relative to the model. The <code>bump</code> mapping is used as
 * the normal map and <code>alpha</code> mappings are ignored. Object transforms, mirroring and
 * lathe metadata are ignored; geometry is loaded in the object's local coordinates. Only the text
 * <code>vertex</code>/<code>face</code> representation is supported; the obsolete binary
 * <code>BVertex</code> chunks are not handled.</p>
 */
public class MQOParser {
    public static final String EXTENSION = "mqo";
    public static final String ZIP_EXTENSION = "mqoz";

    public static void parse(final IModelBuilder builder) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                builder.open(builder.getModelLoc()), StandardCharsets.UTF_8))) {
            parseModel(reader, builder);
        }
    }

    /** Parses the first <code>.mqo</code> entry of an MQOZ archive. */
    public static void parseMqoz(final IModelBuilder builder) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(
                builder.open(builder.getModelLoc()), StandardCharsets.UTF_8)) {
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

        line = reader.readLine();
        String format = line == null ? "" : line.trim().replace('\t', ' ').toLowerCase(Locale.ROOT);
        String[] header = format.split(" ");
        if (header.length >= 2 && header[0].equals("format") && header[1].equals("compress")) {
            throw new MalformedModelException("Model %s is compressed, which is not supported", builder.getModelLoc());
        }
        if (header.length < 2 || !header[0].equals("format") || !header[1].equals("text")) {
            throw new MalformedModelException("Unsupported MQO format in %s", builder.getModelLoc());
        }
        if (header.length < 4 || !header[2].equals("ver") || Float.parseFloat(header[3]) < 1.2f) {
            throw new MalformedModelException("Only MQO format version 1.2 or newer is supported: %s", builder.getModelLoc());
        }

        List<Material> materials = new ArrayList<>();
        Material fallbackMaterial = new Material(builder, "undefined");
        int vertexBase = -1;
        boolean inMaterial = false;
        boolean inVertex = false;
        boolean inFace = false;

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
                int index = builder.addIndexedVert(
                        Float.parseFloat(values[0]),
                        Float.parseFloat(values[1]),
                        Float.parseFloat(values[2]));
                if (vertexBase < 0) {
                    vertexBase = index;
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

                IModelBuilder.IFaceBuilder face = builder.newFace();
                for (int i = 0; i < vertices.length; i++) {
                    int uvIndex = -1;
                    if (uvs != null) {
                        uvIndex = builder.addIndexedUv(
                                Float.parseFloat(uvs[i * 2]),
                                1 - Float.parseFloat(uvs[i * 2 + 1]));
                    }
                    face.addVert(vertexBase + Integer.parseInt(vertices[i]), uvIndex, -1);
                }
                face.end();
                continue;
            }

            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("material ")) {
                inMaterial = true;
            } else if (lower.startsWith("object ")) {
                String name = line.substring(7).trim();
                int brace = name.lastIndexOf('{');
                if (brace >= 0) {
                    name = name.substring(0, brace).trim();
                }
                builder.newModelGroup(unquote(name));
                vertexBase = -1;
            } else if (lower.startsWith("vertex ")) {
                inVertex = true;
            } else if (lower.startsWith("face ")) {
                inFace = true;
            } else if (lower.startsWith("shading ")) {
                if (line.substring(8).trim().equals("1")) {
                    builder.doSmoothShading();
                }
            } else if (lower.startsWith("trialnoise")) {
                throw new MalformedModelException("Trial version MQO documents are not supported: %s", builder.getModelLoc());
            } else if (line.endsWith("{")) {
                // Skip chunks that do not contribute geometry (Scene, BVertex, vertexattr, Blob, ...)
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
