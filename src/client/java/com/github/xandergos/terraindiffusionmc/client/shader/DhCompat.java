package com.github.xandergos.terraindiffusionmc.client.shader;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;

/** Distant Horizons' render distance. Touched only when Distant Horizons is installed. */
final class DhCompat {
    private DhCompat() {
    }

    /** How far Distant Horizons draws, in blocks, or 0 when it draws nothing (or is not ready yet). */
    static int renderDistanceBlocks() {
        IDhApiConfig configs = DhApi.Delayed.configs;
        if (configs == null) return 0;
        Boolean enabled = configs.graphics().renderingEnabled().getValue();
        if (enabled != null && !enabled) return 0;
        Integer chunks = configs.graphics().chunkRenderDistance().getValue();
        return chunks == null ? 0 : chunks * 16;
    }
}
