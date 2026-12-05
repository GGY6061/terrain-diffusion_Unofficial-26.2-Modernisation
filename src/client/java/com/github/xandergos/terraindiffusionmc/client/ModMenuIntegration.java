package com.github.xandergos.terraindiffusionmc.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu's "Configure" button for Terrain Diffusion. Loaded only by Mod Menu, through the
 * {@code modmenu} entrypoint; without Mod Menu this class is never touched. Built against a copy
 * of Mod Menu's two API interfaces (stubs/modmenu), which are not packaged.
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return TerrainDiffusionSettingsScreen::new;
    }
}
