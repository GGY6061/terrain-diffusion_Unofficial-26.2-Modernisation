package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The weather where a player stands, sent by the server about once a second.
 *
 * @param rain        rain or snow, 0..1
 * @param thunder     thunderstorm, 0..1
 * @param cloud       cloud cover, 0..1
 * @param tempShift   shift of the Minecraft temperature (moves the snow line)
 * @param windU       regional wind towards +x (east), m/s: moves the clouds
 * @param windV       regional wind towards +z (south), m/s
 * @param localU      mean wind at the player towards +x, m/s, as the land around shapes it
 * @param localV      mean wind at the player towards +z, m/s
 * @param gustiness   spread of gusts and lulls relative to the mean wind
 * @param temperature air temperature at the player, degC
 * @param humidity    relative humidity at the player, 0..1
 * @param elevation   height of the player's eye above sea level, m (the wind sounds howl more on high ground)
 */
public record WeatherPayload(float rain, float thunder, float cloud, float tempShift, float windU, float windV,
                             float localU, float localV, float gustiness, float temperature, float humidity,
                             float elevation)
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
                buf.writeFloat(p.localU);
                buf.writeFloat(p.localV);
                buf.writeFloat(p.gustiness);
                buf.writeFloat(p.temperature);
                buf.writeFloat(p.humidity);
                buf.writeFloat(p.elevation);
            },
            buf -> new WeatherPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
