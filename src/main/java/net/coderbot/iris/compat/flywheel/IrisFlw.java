// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel;

import net.coderbot.iris.Iris;
import net.coderbot.iris.IrisLogging;
import net.irisshaders.iris.api.v0.IrisApi;

/**
 * Built-in Oculus Flywheel Compat (ported from leon-o/iris-flw-compat, MIT; see LICENSE-iris-flw-compat.txt).
 * Spectacles: no own mod entry point; logs through Spectacles' logger.
 */
public final class IrisFlw {
    /** Mod ID of the standalone Oculus Flywheel Compat mod; the built-in copy stays off while it is installed. */
    public static final String MOD_ID = "irisflw";
    public static final IrisLogging LOGGER = Iris.logger;

    public static boolean isShaderPackInUse() {
        return IrisApi.getInstance().isShaderPackInUse();
    }

    public static boolean isUsingExtendedVertexFormat() {
        // Currently, there is no other choice but to extend the vertex format when shaders are enabled.
        return isShaderPackInUse();
    }
}
