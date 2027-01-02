package cam72cam.mod.serialization;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.util.Facing;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SerializerTest {
    @TagField
    private boolean booleanF;
    @TagField
    private Boolean booleanO;

    @Test
    public void booleans() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertFalse(t.booleanF);
        Assertions.assertNull(t.booleanO);

        t.booleanF = true;
        t.booleanO = true;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getBoolean("booleanF"), t.booleanF, data.toString());
        Assertions.assertEquals(data.getBoolean("booleanO"), t.booleanO, data.toString());

        t.booleanO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getBoolean("booleanF"), t.booleanF, data.toString());
        Assertions.assertEquals(data.getBoolean("booleanO"), t.booleanO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(t.booleanF, data.getBoolean("booleanF"), data.toString());
        Assertions.assertEquals(t.booleanO, data.getBoolean("booleanO"), data.toString());
    }

    @TagField
    private byte byteF;
    @TagField
    private Byte byteO;

    @Test
    public void bytes() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0, t.byteF);
        Assertions.assertNull(t.byteO);

        t.byteF = 1;
        t.byteO = 10;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getByte("byteF"), (Byte)t.byteF, data.toString());
        Assertions.assertEquals(data.getByte("byteO"), t.byteO, data.toString());

        t.byteO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getByte("byteF"), (Byte)t.byteF, data.toString());
        Assertions.assertEquals(data.getByte("byteO"), t.byteO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals((Byte)t.byteF, data.getByte("byteF"), data.toString());
        Assertions.assertEquals(t.byteO, data.getByte("byteO"), data.toString());
    }

    @TagField
    private byte[] byteArrayO;

    @Test
    public void byteArrays() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.byteArrayO);

        t.byteArrayO = new byte[]{1, 2, -1, Byte.MIN_VALUE, Byte.MAX_VALUE};
        TagSerializer.serialize(data, t);
        Assertions.assertArrayEquals(t.byteArrayO, data.getByteArray("byteArrayO"), data.toString());

        SerializerTest o = new SerializerTest();
        TagSerializer.deserialize(data, o);
        Assertions.assertArrayEquals(t.byteArrayO, o.byteArrayO);

        t.byteArrayO = new byte[0];
        TagSerializer.serialize(data, t);
        Assertions.assertArrayEquals(t.byteArrayO, data.getByteArray("byteArrayO"));
        o = new SerializerTest();
        TagSerializer.deserialize(data, o);
        Assertions.assertArrayEquals(t.byteArrayO, o.byteArrayO);

        t.byteArrayO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertFalse(data.hasKey("byteArrayO"));
        Assertions.assertNull(data.getByteArray("byteArrayO"));
    }

    @TagField
    private int intF;
    @TagField
    private Integer intO;

    @Test
    public void ints() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0, t.intF);
        Assertions.assertNull(t.intO);

        t.intF = 1;
        t.intO = 10;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getInteger("intF"), (Integer)t.intF, data.toString());
        Assertions.assertEquals(data.getInteger("intO"), t.intO, data.toString());

        t.intO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getInteger("intF"), (Integer)t.intF, data.toString());
        Assertions.assertEquals(data.getInteger("intO"), t.intO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals((Integer)t.intF, data.getInteger("intF"), data.toString());
        Assertions.assertEquals(t.intO, data.getInteger("intO"), data.toString());
    }

    @TagField
    private int[] intArrayO;

    @Test
    public void intArrays() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.intArrayO);

        t.intArrayO = new int[]{1, 2, -1, Integer.MIN_VALUE, Integer.MAX_VALUE};
        TagSerializer.serialize(data, t);
        Assertions.assertArrayEquals(t.intArrayO, data.getIntArray("intArrayO"), data.toString());

        SerializerTest o = new SerializerTest();
        TagSerializer.deserialize(data, o);
        Assertions.assertArrayEquals(t.intArrayO, o.intArrayO);

        t.intArrayO = new int[0];
        TagSerializer.serialize(data, t);
        Assertions.assertArrayEquals(t.intArrayO, data.getIntArray("intArrayO"));
        o = new SerializerTest();
        TagSerializer.deserialize(data, o);
        Assertions.assertArrayEquals(t.intArrayO, o.intArrayO);

        t.intArrayO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertFalse(data.hasKey("intArrayO"));
        Assertions.assertNull(data.getIntArray("intArrayO"));
    }

    @TagField
    private long longF;
    @TagField
    private Long longO;

    @Test
    public void longs() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0, t.longF);
        Assertions.assertNull(t.longO);

        t.longF = 1;
        t.longO = 10L;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getLong("longF"), (Long)t.longF, data.toString());
        Assertions.assertEquals(data.getLong("longO"), t.longO, data.toString());

        t.longO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getLong("longF"), (Long)t.longF, data.toString());
        Assertions.assertEquals(data.getLong("longO"), t.longO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals((Long)t.longF, data.getLong("longF"), data.toString());
        Assertions.assertEquals(t.longO, data.getLong("longO"), data.toString());
    }

    @TagField
    private float floatF;
    @TagField
    private Float floatO;

    @Test
    public void floats() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0f, t.floatF, 0f);
        Assertions.assertNull(t.floatO);

        t.floatF = 1;
        t.floatO = 10f;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getFloat("floatF"), (Float)t.floatF, data.toString());
        Assertions.assertEquals(data.getFloat("floatO"), t.floatO, data.toString());

        t.floatO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getFloat("floatF"), (Float)t.floatF, data.toString());
        Assertions.assertEquals(data.getFloat("floatO"), t.floatO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals((Float)t.floatF, data.getFloat("floatF"), data.toString());
        Assertions.assertEquals(t.floatO, data.getFloat("floatO"), data.toString());
    }

    @TagField
    private double doubleF;
    @TagField
    private Double doubleO;

    @Test
    public void doubles() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0, t.doubleF, 0.0);
        Assertions.assertNull(t.doubleO);

        t.doubleF = 1;
        t.doubleO = 10.0;

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getDouble("doubleF"), (Double)t.doubleF, data.toString());
        Assertions.assertEquals(data.getDouble("doubleO"), t.doubleO, data.toString());

        t.doubleO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getDouble("doubleF"), (Double)t.doubleF, data.toString());
        Assertions.assertEquals(data.getDouble("doubleO"), t.doubleO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals((Double)t.doubleF, data.getDouble("doubleF"), data.toString());
        Assertions.assertEquals(t.doubleO, data.getDouble("doubleO"), data.toString());
    }

    @TagField
    private String stringO;

    @Test
    public void strings() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.stringO);

        t.stringO = "10";

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getString("stringO"), t.stringO, data.toString());

        t.stringO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getString("stringO"), t.stringO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(t.stringO, data.getString("stringO"), data.toString());
    }

    @TagField
    private UUID uuidO;

    @Test
    public void uuids() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.uuidO);

        t.uuidO = UUID.randomUUID();

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getUUID("uuidO"), t.uuidO, data.toString());

        t.uuidO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getUUID("uuidO"), t.uuidO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(t.uuidO, data.getUUID("uuidO"), data.toString());

        data = new TagCompound();
        t.uuidO = UUID.randomUUID();
        data.internal.setUniqueId("uuidO", t.uuidO);
        Assertions.assertEquals(t.uuidO, data.getUUID("uuidO"), data.toString());
    }

    @TagField
    private Vec3i Vec3iO;

    @Test
    public void Vec3is() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.Vec3iO);

        t.Vec3iO = new Vec3i(10,20,30);

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getVec3i("Vec3iO"), t.Vec3iO, data.toString());

        t.Vec3iO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getVec3i("Vec3iO"), t.Vec3iO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(t.Vec3iO, data.getVec3i("Vec3iO"), data.toString());

        t.Vec3iO = new Vec3i(40, 50, 60);
        data.internal.setLong("Vec3iO", t.Vec3iO.toLong());
        Assertions.assertEquals(t.Vec3iO, data.getVec3i("Vec3iO"), data.toString());
    }

    @TagField
    private Vec3d Vec3dO;

    @Test
    public void Vec3ds() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.Vec3dO);

        t.Vec3dO = new Vec3d(10,20,30);

        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getVec3d("Vec3dO"), t.Vec3dO, data.toString());

        t.Vec3dO = null;
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(data.getVec3d("Vec3dO"), t.Vec3dO, data.toString());

        data = new TagCompound();
        TagSerializer.serialize(data, t);
        Assertions.assertEquals(t.Vec3dO, data.getVec3d("Vec3dO"), data.toString());
    }

    @TagField
    private Facing facing;

    @Test
    public void facing() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.facing);

        data.setEnum("facing", Facing.EAST);
        TagSerializer.deserialize(data, t);
        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(Facing.EAST, t.facing);
    }

    @TagField(typeHint=Facing.class)
    public List<Facing> facingList;

    @Test
    public void facingList() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        Assertions.assertThrows(SerializationException.class, () -> TagSerializer.deserialize(data, new SerializerTest() {
            @TagField
            public List<Facing> badEnum;
        }));

        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.facingList);

        t.facingList = new ArrayList<>();
        TagSerializer.deserialize(data, t);
        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(t.facingList, data.getEnumList("facingList", Facing.class));

        t.facingList.add(Facing.NORTH);
        t.facingList.add(Facing.WEST);
        TagSerializer.serialize(data, t);
        t = new SerializerTest();
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(t.facingList, data.getEnumList("facingList", Facing.class));
        Assertions.assertEquals(Facing.NORTH, t.facingList.get(0));
        Assertions.assertEquals(Facing.WEST, t.facingList.get(1));
    }

    @TagField(mapper=IntListMapper.class)
    public List<Integer> genList;

    private static class IntListMapper implements TagMapper<List<Integer>> {
        @Override
        public TagAccessor<List<Integer>> apply(Class<List<Integer>> type, String fieldName, TagField tag) {
            return new TagAccessor<>(
                (d, o) -> d.setList(fieldName, o, v -> new TagCompound().setInteger("value", v)),
                d -> d.getList(fieldName, c -> c.getInteger("value"))
            );
        }
    }

    @Test
    public void genList() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        Assertions.assertThrows(SerializationException.class, () -> TagSerializer.deserialize(data, new SerializerTest() {
            @TagField
            public List<Integer> badgeneric;
        }));

        Assertions.assertThrows(SerializationException.class, () -> TagSerializer.deserialize(data, new SerializerTest() {
            @TagField(typeHint = Integer.class)
            public List<Integer> badgeneric;
        }));

        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertNull(t.genList);

        t.genList = new ArrayList<>();
        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(0, t.genList.size(), data.toString());

        t.genList.add(53);
        t.genList.add(683);
        TagSerializer.serialize(data, t);
        t = new SerializerTest();
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(Integer.valueOf(53), t.genList.get(0));
        Assertions.assertEquals(Integer.valueOf(683), t.genList.get(1));
    }

    @TagField("sub")
    SerializerTest subObject;

    @Test
    public void testSubObjects() throws SerializationException {
        TagCompound data = new TagCompound();

        SerializerTest t = new SerializerTest();
        t.subObject = t;

        Assertions.assertThrows(SerializationException.class, () -> TagSerializer.serialize(data, t));

        t.facing = Facing.EAST;
        t.subObject = new SerializerTest();
        t.subObject.facing = Facing.NORTH;

        TagSerializer.serialize(data, t);

        SerializerTest o = new SerializerTest();

        TagSerializer.deserialize(data, o);

        Assertions.assertEquals(t.facing, o.facing);
        Assertions.assertEquals(t.subObject.facing, o.subObject.facing);
    }

    @TagField
    private Integer hidden = 0;

    @Test
    public void testHidden() throws SerializationException {
        TagCompound data = new TagCompound();
        SerializerTest t = new SerializerTest();

        data.setInteger("hidden", 55);

        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(Integer.valueOf(55), t.hidden);
    }

    private static class CustomMapper implements TagMapper<CustomClass> {
        @Override
        public TagAccessor<CustomClass> apply(Class<CustomClass> type, String fieldName, TagField tag) {
            return new TagAccessor<>(
                    (d, o) -> {
                        if (o != null) {
                            d.setInteger(fieldName, o.field * 10);
                        }
                    },
                    d -> new CustomClass(d.getInteger(fieldName))
            );
        }
    }

    @TagMapped(CustomMapper.class)
    public static class CustomClass {
        private Integer field;

        public CustomClass(Integer integer) {
            this.field = integer;
        }
    }

    @TagField
    CustomClass cc;

    @Test
    public void customMapped() throws SerializationException {
        TagCompound data = new TagCompound();

        SerializerTest t = new SerializerTest();
        t.cc = new CustomClass(1);
        TagSerializer.serialize(data, t);
        TagSerializer.deserialize(data, t);
        Assertions.assertEquals(Integer.valueOf(10), t.cc.field);

    }

}
