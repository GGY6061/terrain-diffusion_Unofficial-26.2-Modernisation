package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The regional weather on a square grid around a player, for shader packs that draw distant
 * clouds, storms and rain shafts and for the weather layers on a map. Sent every few seconds,
 * only to clients that asked for it ({@link WeatherGridRequest}). Values are quantised to bytes,
 * cell by cell, rows along z.
 *
 * @param gameTime   game tick the weather was sampled at
 * @param originX    block x of the grid's west edge
 * @param originZ    block z of the grid's north edge
 * @param cellBlocks width of a cell in blocks
 * @param size       cells per side
 * @param metresPerBlock horizontal and vertical size of a block in metres (the world scale)
 * @param seaLevel   sea level of the world (block y)
 * @param driftX     how fast the weather moves over the ground, blocks per tick towards +x
 * @param driftZ     the same towards +z
 * @param cloud      cloud cover, 0..255
 * @param rain       rain or snow, 0..255
 * @param thunder    thunderstorm, 0..255
 * @param temperature air temperature at the ground, (degC + 50) * 2.55, 0..255
 * @param windU      wind towards +x (east), half metres per second, signed
 * @param windV      wind towards +z (south), half metres per second, signed
 * @param form       the low cloud's form, 0 heaped .. 1 layered (see {@link WeatherModel.Sample#form})
 * @param mid        cover of the middle cloud layer, 0..255
 * @param high       cover of the high cloud layer, 0..255
 * @param lens       likelihood of wave clouds, 0..255
 * @param streets    cloud streets (rolls along the wind), 0..255
 * @param open       open-cell convection, 0..255
 * @param waves      lee waves in the low cloud, 0..255
 * @param page       {@link #NEAR}: the fine grid around the player; {@link #FAR}: the coarse one
 *                   reaching as far as the weather is simulated ({@link WeatherSim#RADIUS_M})
 */
public record WeatherGridPayload(int page, long gameTime, int originX, int originZ, int cellBlocks, int size,
                                 float metresPerBlock, int seaLevel, float driftX, float driftZ,
                                 byte[] cloud, byte[] rain, byte[] thunder, byte[] temperature,
                                 byte[] windU, byte[] windV, byte[] form, byte[] mid, byte[] high, byte[] lens,
                                 byte[] streets, byte[] open, byte[] waves)
        implements CustomPacketPayload {
    public static final int NEAR = 0, FAR = 1;
    public static final int MAX_SIZE = 128;

    public static final Type<WeatherGridPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(TerrainDiffusionMc.MOD_ID, "weather_grid4"));

    public static final StreamCodec<FriendlyByteBuf, WeatherGridPayload> CODEC = CustomPacketPayload.codec(
            (p, buf) -> {
                buf.writeByte(p.page);
                buf.writeLong(p.gameTime);
                buf.writeInt(p.originX);
                buf.writeInt(p.originZ);
                buf.writeVarInt(p.cellBlocks);
                buf.writeVarInt(p.size);
                buf.writeFloat(p.metresPerBlock);
                buf.writeInt(p.seaLevel);
                buf.writeFloat(p.driftX);
                buf.writeFloat(p.driftZ);
                buf.writeByteArray(p.cloud);
                buf.writeByteArray(p.rain);
                buf.writeByteArray(p.thunder);
                buf.writeByteArray(p.temperature);
                buf.writeByteArray(p.windU);
                buf.writeByteArray(p.windV);
                buf.writeByteArray(p.form);
                buf.writeByteArray(p.mid);
                buf.writeByteArray(p.high);
                buf.writeByteArray(p.lens);
                buf.writeByteArray(p.streets);
                buf.writeByteArray(p.open);
                buf.writeByteArray(p.waves);
            },
            buf -> {
                int page = buf.readByte();
                if (page != NEAR && page != FAR) throw new IllegalArgumentException("bad weather grid page");
                long t = buf.readLong();
                int ox = buf.readInt(), oz = buf.readInt();
                int cell = buf.readVarInt(), size = buf.readVarInt();
                if (size < 1 || size > MAX_SIZE || cell < 1) throw new IllegalArgumentException("bad weather grid");
                float mpb = buf.readFloat();
                int sea = buf.readInt();
                float dx = buf.readFloat(), dz = buf.readFloat();
                int n = size * size;
                return new WeatherGridPayload(page, t, ox, oz, cell, size, mpb, sea, dx, dz,
                        field(buf, n), field(buf, n), field(buf, n), field(buf, n),
                        field(buf, n), field(buf, n),
                        field(buf, n), field(buf, n), field(buf, n), field(buf, n),
                        field(buf, n), field(buf, n), field(buf, n));
            });

    /** One field of {@code n} cells; a shorter one would break the client's indexing. */
    private static byte[] field(FriendlyByteBuf buf, int n) {
        byte[] b = buf.readByteArray(n);
        if (b.length != n) throw new IllegalArgumentException("bad weather grid field");
        return b;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** A 0..1 value from its byte. */
    public static float unit(byte b) {
        return (b & 0xff) / 255f;
    }

    /** Temperature (degC) from its byte. */
    public static float celsius(byte b) {
        return (b & 0xff) / 2.55f - 50f;
    }

    /** A wind component (m/s) from its byte. */
    public static float wind(byte b) {
        return b * 0.5f;
    }

    /** The byte of a wind component (m/s). */
    public static byte wind(float metresPerSecond) {
        return (byte) Math.max(-127, Math.min(127, Math.round(metresPerSecond * 2f)));
    }
}
