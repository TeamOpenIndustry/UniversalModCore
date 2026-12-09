package cam72cam.mod.model.common.material;

public class UVConverter {
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final int copiesU;
    private final int copiesV;
    private final int sheetWidth;
    private final int sheetHeight;

    public UVConverter(int x, int y, int width, int height, int copiesU, int copiesV, int sheetWidth, int sheetHeight) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.copiesU = copiesU;
        this.copiesV = copiesV;
        this.sheetWidth = sheetWidth;
        this.sheetHeight = sheetHeight;
    }

    public float convertU(float u) {
        float originU = x / (float) sheetWidth;
        float offsetU = u * (float) this.width / sheetWidth;
        return originU + offsetU;
    }

    public float convertV(float v) {
        //flipV
        float originV = 1 - ((y + height * copiesV) / (float) sheetHeight);
        float offsetV = v * ((float) this.height / sheetHeight);
        return 1 - (originV + offsetV);
    }
}
