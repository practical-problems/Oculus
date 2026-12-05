// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.flywheel;

public class RenderLayerEventStateManager {
    private static boolean skip = true;

    private static boolean renderingShadow = false;

    public static boolean isSkip() {
        return skip;
    }

    public static void setSkip(boolean skip) {
        RenderLayerEventStateManager.skip = skip;
    }

    public static boolean isRenderingShadow() {
        return renderingShadow;
    }

    public static void setRenderingShadow(boolean renderingShadow) {
        RenderLayerEventStateManager.renderingShadow = renderingShadow;
    }
}
