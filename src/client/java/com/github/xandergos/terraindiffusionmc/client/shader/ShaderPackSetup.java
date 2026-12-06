package com.github.xandergos.terraindiffusionmc.client.shader;

import com.github.xandergos.terraindiffusionmc.client.ClientSettings;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the {@link ShaderPackInstaller} for this game: at start-up (so the packs are there before
 * Iris loads one), when a world with another scale is joined (Photon's cloud scale follows it),
 * and from the settings screen. Only with Iris installed, and only while the setting is on (or
 * when asked from the settings screen).
 */
public final class ShaderPackSetup {
    private static final Logger LOG = LoggerFactory.getLogger(ShaderPackSetup.class);
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    private ShaderPackSetup() {
    }

    static Path shaderpacks() {
        return FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
    }

    /** At start-up, on the client thread: quick when everything is already up to date. */
    public static void atStartup() {
        if (!FabricLoader.getInstance().isModLoaded("iris") || !ClientSettings.autoPatchPhoton()) return;
        try {
            report(ShaderPackInstaller.installAll(shaderpacks(), ClientSettings.packScale(),
                    ClientSettings.packSeaLevel(), LOG::warn), false);
        } catch (Throwable t) {
            LOG.warn("Could not install the Terrain Diffusion shader packs", t);
        }
    }

    /** A world's grid arrived: if its scale differs from the one Photon was patched for, patch again. */
    static void worldScale(float metresPerBlock, int seaLevel) {
        if (Math.abs(metresPerBlock - ClientSettings.packScale()) < 1e-3 && seaLevel == ClientSettings.packSeaLevel()) return;
        ClientSettings.setPackWorld(metresPerBlock, seaLevel);
        if (ClientSettings.autoPatchPhoton()) runInBackground(true);
    }

    /** From the settings screen, or after a change of scale: installs and patches on a worker thread. */
    public static void runInBackground(boolean announce) {
        if (!RUNNING.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                List<ShaderPackInstaller.Result> results = ShaderPackInstaller.installAll(shaderpacks(),
                        ClientSettings.packScale(), ClientSettings.packSeaLevel(), LOG::warn);
                Minecraft.getInstance().execute(() -> report(results, announce));
            } catch (Throwable e) {
                LOG.warn("Could not install the Terrain Diffusion shader packs", e);
                if (announce) Minecraft.getInstance().execute(() -> toast(
                        Component.translatable("terrain-diffusion-mc.shaders.failed"), Component.literal(String.valueOf(e.getMessage()))));
            } finally {
                RUNNING.set(false);
            }
        }, "Terrain Diffusion shader packs");
        t.setDaemon(true);
        t.start();
    }

    private static void report(List<ShaderPackInstaller.Result> results, boolean announce) {
        List<String> written = new ArrayList<>();
        for (ShaderPackInstaller.Result r : results) {
            LOG.info("Shader pack {}: {}{}{}", r.pack(), r.status(), r.output() == null ? "" : " -> " + r.output(),
                    r.skipped().isEmpty() ? "" : " (not patched: " + String.join(", ", r.skipped()) + ")");
            if (!r.status().equals("up to date") && r.output() != null) written.add(r.output());
        }
        if (!announce) return;
        if (written.isEmpty()) {
            toast(Component.translatable("terrain-diffusion-mc.shaders.up_to_date"),
                    Component.translatable("terrain-diffusion-mc.shaders.where"));
        } else {
            toast(Component.translatable("terrain-diffusion-mc.shaders.written", String.join(", ", written)),
                    Component.translatable("terrain-diffusion-mc.shaders.where"));
        }
    }

    private static void toast(Component title, Component body) {
        Minecraft mc = Minecraft.getInstance();
        SystemToast.addOrUpdate(mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, body);
    }
}
