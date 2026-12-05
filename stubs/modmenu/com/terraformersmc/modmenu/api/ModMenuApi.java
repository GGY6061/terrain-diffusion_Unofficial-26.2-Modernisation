package com.terraformersmc.modmenu.api;

/**
 * Compile-time copy of the part of Mod Menu's API this mod uses (Mod Menu 26.2 and later:
 * https://github.com/TerraformersMC/ModMenu, branch 26.2). Not packaged: at run time Mod Menu's own
 * interface is used.
 */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> null;
    }
}
