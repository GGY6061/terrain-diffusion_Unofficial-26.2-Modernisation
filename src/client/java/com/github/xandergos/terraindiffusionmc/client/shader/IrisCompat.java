package com.github.xandergos.terraindiffusionmc.client.shader;

import net.irisshaders.iris.api.v0.IrisApi;

/** Whether Iris draws with a shader pack now. Touched only when Iris is installed. */
final class IrisCompat {
    private IrisCompat() {
    }

    static boolean shaderPackInUse() {
        return IrisApi.getInstance().isShaderPackInUse();
    }
}
