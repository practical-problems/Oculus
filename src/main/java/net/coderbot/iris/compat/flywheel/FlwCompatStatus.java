package net.coderbot.iris.compat.flywheel;

/**
 * Which Flywheel compat is in use, set once by IrisFlwCompatMixinPlugin during mixin bootstrap. Kept in its own class with
 * no dependencies so the plugin can set it without loading Spectacles or Minecraft classes early. Read by the timing log.
 */
public final class FlwCompatStatus {
	/** "built-in", "standalone mod", "off (kill switch)" or "not installed". */
	public static String status = "not installed";

	private FlwCompatStatus() {
	}
}
