package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A client's request for the regional weather grid ({@link WeatherGridPayload}): how far around
 * the player it should reach, in blocks (its view distance, Distant Horizons' included). Zero
 * stops the grids (no shader pack in use).
 */
public record WeatherGridRequest(int radiusBlocks) implements CustomPacketPayload {
    public static final Type<WeatherGridRequest> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(TerrainDiffusionMc.MOD_ID, "weather_grid_request"));

    public static final StreamCodec<FriendlyByteBuf, WeatherGridRequest> CODEC = CustomPacketPayload.codec(
            (p, buf) -> buf.writeVarInt(p.radiusBlocks),
            buf -> new WeatherGridRequest(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
