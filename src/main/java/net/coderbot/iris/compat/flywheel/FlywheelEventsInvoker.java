// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel;

import com.jozufozu.flywheel.event.RenderLayerEvent;
import net.minecraftforge.common.MinecraftForge;

public class FlywheelEventsInvoker {
    // Upstream used @ExpectPlatform; Spectacles is Forge only, so this is the Forge implementation.
    public static void InvokeRenderLayer(RenderLayerEvent renderLayerEvent){
        MinecraftForge.EVENT_BUS.post(renderLayerEvent);
    }
}
