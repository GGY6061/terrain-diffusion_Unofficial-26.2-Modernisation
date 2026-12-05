package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The weather where a player stands, sent by the server about once a second.
 *
 * @param rain      rain or snow, 0..1
 * @param thunder   thunderstorm, 0..1
 * @param cloud     cloud cover, 0..1
 * @param tempShift shift of the Minecraft temperature (moves the snow line)
 * @param windU     wind towards +x (east), m/s
 * @param windV     wind towards +z (south), m/s
 */
public record WeatherPayload(float rain, float thunder, float cloud, float tempShift, float windU, float windV)
        implements CustomPacketPayload {
    public static final Type<WeatherPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(TerrainDiffusionMc.MOD_ID, "weather"));

    public static final StreamCodec<FriendlyByteBuf, WeatherPayload> CODEC = CustomPacketPayload.codec(
            (p, buf) -> {
                buf.writeFloat(p.rain);
                buf.writeFloat(p.thunder);
                buf.writeFloat(p.cloud);
                buf.writeFloat(p.tempShift);
                buf.writeFloat(p.windU);
                buf.writeFloat(p.windV);
            },
            buf -> new WeatherPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
