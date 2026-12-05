package net.coderbot.iris.compat.flywheel.mixin;

import net.coderbot.iris.compat.flywheel.FlwCompatStatus;
import net.minecraftforge.fml.loading.FMLLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Decides whether the built-in Oculus Flywheel Compat mixins apply: only when Flywheel is installed, the standalone
 * Oculus Flywheel Compat mod ({@code irisflw}) is not, and the kill switch {@code -Dspectacles.flywheel=false} is not set
 * (a diagnostic switch to isolate a suspected integration problem, not a performance setting).
 * Everything here runs during mixin bootstrap, so it must not load Spectacles or Minecraft classes.
 */
public class IrisFlwCompatMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LogManager.getLogger("Spectacles");

	public static boolean isActive;

	@Override
	public void onLoad(String mixinPackage) {
		boolean flywheel = FMLLoader.getLoadingModList().getModFileById("flywheel") != null;
		boolean standalone = FMLLoader.getLoadingModList().getModFileById("irisflw") != null;
		boolean killSwitch = "false".equalsIgnoreCase(System.getProperty("spectacles.flywheel"));

		isActive = flywheel && !standalone && !killSwitch;

		if (!flywheel) {
			FlwCompatStatus.status = "not installed";
			LOGGER.info("Flywheel not installed; built-in Flywheel compat off.");
		} else if (standalone) {
			FlwCompatStatus.status = "standalone mod";
			LOGGER.info("Standalone Oculus Flywheel Compat (irisflw) is installed; using it, built-in Flywheel compat off.");
		} else if (killSwitch) {
			FlwCompatStatus.status = "off (kill switch)";
			LOGGER.info("Built-in Flywheel compat turned off by -Dspectacles.flywheel=false (diagnostic switch, not a performance setting).");
		} else {
			FlwCompatStatus.status = "built-in";
			LOGGER.info("Built-in Flywheel compat active (Flywheel instancing with shader packs).");
		}
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return isActive;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
