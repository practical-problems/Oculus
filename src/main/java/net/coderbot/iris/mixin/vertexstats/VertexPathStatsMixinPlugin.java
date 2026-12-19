package net.coderbot.iris.mixin.vertexstats;

import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Applies the vertex path counting mixins (Embeddium's fallback writers; the vertex(14 args) classification lives in
 * MixinBufferBuilder behind VertexPathStats.ENABLED) only when the developer option "Vertex path stats" was on at startup
 * ({@code vertexPathStats=true} in config/oculus-experimental.properties, or {@code -Dspectacles.vertexPathStats=true}).
 * Off (the default) means these mixins do not exist at all. When on, it sets the system property that
 * {@code VertexPathStats.ENABLED} reads, so the counting in our own classes matches the mixins applied.
 * Runs during mixin bootstrap: must not load Spectacles or Minecraft classes.
 */
public class VertexPathStatsMixinPlugin implements IMixinConfigPlugin {
	// Same value as VertexPathStats.ACTIVE_PROPERTY (not referenced, so that class is not loaded here).
	private static final String ACTIVE_PROPERTY = "spectacles.vertexPathStats.active";

	private boolean enabled;
	private boolean embeddium;

	@Override
	public void onLoad(String mixinPackage) {
		enabled = Boolean.getBoolean("spectacles.vertexPathStats") || readOption();
		embeddium = FMLLoader.getLoadingModList().getModFileById("rubidium") != null;
		if (enabled) {
			System.setProperty(ACTIVE_PROPERTY, "true");
			LogManager.getLogger("Spectacles").info("Vertex path stats requested: counting mixins applied for this session"
				+ (embeddium ? " (with Embeddium writer hooks)" : " (Embeddium not found)") + ". Keep it off for performance measurements.");
		}
	}

	private static boolean readOption() {
		try {
			Path path = FMLPaths.CONFIGDIR.get().resolve("oculus-experimental.properties");
			if (!Files.exists(path)) {
				return false;
			}
			Properties properties = new Properties();
			try (InputStream in = Files.newInputStream(path)) {
				properties.load(in);
			}
			return "true".equalsIgnoreCase(properties.getProperty("vertexPathStats", "false").trim());
		} catch (Exception e) {
			LogManager.getLogger("Spectacles").warn("Could not read the vertex path stats option; leaving it off", e);
			return false;
		}
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (!enabled) {
			return false;
		}
		return !mixinClassName.contains(".sodium.") || embeddium;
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
