package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The world's calendar offset ({@link Season#offsetDays()}), sent to a player when they join and to everyone when
 * {@code /td-date} changes it, so the calendar display, the sun and the seasons on the client match the server.
 */
public record CalendarPayload(long offsetDays) implements CustomPacketPayload {
    public static final Type<CalendarPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(TerrainDiffusionMc.MOD_ID, "calendar"));

    public static final StreamCodec<FriendlyByteBuf, CalendarPayload> CODEC = CustomPacketPayload.codec(
            (p, buf) -> buf.writeLong(p.offsetDays),
            buf -> new CalendarPayload(buf.readLong()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
