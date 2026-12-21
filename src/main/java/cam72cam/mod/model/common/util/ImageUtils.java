package cam72cam.mod.model.common.util;

import cam72cam.mod.model.common.material.Material;
import org.apache.commons.lang3.tuple.Pair;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferInt;
import java.awt.image.RescaleOp;

public class ImageUtils {
    public static Pair<Integer, Integer> scaleSize(int width, int height, int maxSize) {
        double scale = maxSize / (double)Math.max(width, height);
        return Pair.of(
                width < 32 ? width : (int) Math.floor(width * scale),
                height < 32 ? height : (int) Math.floor(height * scale)
        );
    }

    public static BufferedImage scaleImage(BufferedImage image, int maxSize) {
        Pair<Integer, Integer> size = scaleSize(image.getWidth(), image.getHeight(), maxSize);
        int x = size.getLeft();
        int y = size.getRight();
        BufferedImage target = new BufferedImage(x, y, image.getType());
        Graphics2D g = target.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(image, 0, 0, x, y, 0, 0, image.getWidth(), image.getHeight(), null);
        return target;
    }


    public static byte[] toRGBA(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();

        boolean isFastOpaque = false;
        int[] pixels;
        DataBuffer buffer = image.getRaster().getDataBuffer();
        if ((image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB)
            && buffer instanceof DataBufferInt) {
            pixels = ((DataBufferInt) buffer).getData();
            isFastOpaque = image.getType() == BufferedImage.TYPE_INT_RGB;
        } else {
            pixels = new int[width * height];
            image.getRGB(0, 0, width, height, pixels, 0, width);
        }

        // Big-endian ARGB int == bytes [R, G, B, A]
        byte[] rgba = new byte[width * height * 4];
        for (int i = 0, j = 0; i < pixels.length; i++, j += 4) {
            int c_argb = pixels[i];
            rgba[j] = (byte) (c_argb >> 16);
            rgba[j + 1] = (byte) (c_argb >> 8);
            rgba[j + 2] = (byte) c_argb;
            rgba[j + 3] = (byte) (isFastOpaque ? 255 : c_argb >> 24);
        }
        return rgba;
    }

    public static BufferedImage tint(BufferedImage image, Material material) {
        if (material.r == 1 && material.g == 1 && material.b == 1 && material.a == 1) {
            return image;
        }
        //Fast path
        if (image.getType() == BufferedImage.TYPE_INT_ARGB) {
            return new RescaleOp(new float[]{material.r, material.g, material.b, material.a},
                                 new float[]{0, 0, 0, 0}, null).filter(image, null);
        }
        if (image.getType() == BufferedImage.TYPE_INT_RGB && material.a == 1) {
            return new RescaleOp(new float[]{material.r, material.g, material.b},
                                 new float[]{0, 0, 0}, null).filter(image, null);
        }
        //Convert to ARGB then draw
        BufferedImage argb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = argb.createGraphics();
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return new RescaleOp(new float[]{material.r, material.g, material.b, material.a},
                new float[]{0, 0, 0, 0}, null).filter(argb, null);
    }
}
