package net.coderbot.iris.pipeline;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.flywheel.FlwCompatStatus;
import net.coderbot.iris.config.ExperimentalConfig;
import net.coderbot.iris.vertices.VertexPathStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.util.ArrayList;
import java.util.List;

/**
 * CPU and GPU time per render pass, in milliseconds. Idea from Emberlens's PassTimers (GPU only, logged every 2000
 * frames); this version also measures CPU time and uses GL timestamp queries, which may nest (DH LODs inside the
 * gbuffers passes). Results are read {@link #RING} frames later and only if available, so the CPU never waits for the GPU.
 * Does nothing unless the timing overlay or the timing log is on.
 *
 * <p>Also measures whole frames (average FPS, average frame time and the 1% low), every frame in a world, with or
 * without a shader pack. Frames with a menu open (pause menu, settings) are not counted, for passes or frames, so a
 * trip through the menus does not distort the averages.
 */
public final class PassTiming {
	public enum Pass {
		WORLD("world total"),
		SHADOW("shadow"),
		DH_SHADOW("  dh_shadow"),
		OPAQUE("gbuffers opaque"),
		DH_LODS("  dh lods"),
		DEFERRED("deferred"),
		TRANSLUCENT("gbuffers transl."),
		COMPOSITE("composite"),
		FINAL("final");

		final String label;

		Pass(String label) {
			this.label = label;
		}
	}

	private static final int RING = 4;
	private static final int MAX_PER_FRAME = 8;
	private static final long OVERLAY_WINDOW_NS = 1_000_000_000L;

	private static final Timer[] TIMERS = new Timer[Pass.values().length];
	private static int frame;
	private static boolean inFrame;
	private static boolean gpuDisabled;
	private static boolean gpuChecked;

	private static long overlayWindowStart;
	/** Rows of {label, cpu ms, gpu ms}; row 0 is the header. */
	private static List<String[]> overlayRows = new ArrayList<>();
	private static long logWindowStart;
	// Last "Timing config" line written, so a new one is logged when logging starts or the configuration changes.
	private static String lastLoggedConfig;
	private static String jarVersion;

	/** Whole-frame times in ns for the overlay and log windows, measured between consecutive render ticks. */
	private static final FrameTimes overlayFrames = new FrameTimes();
	private static final FrameTimes logFrames = new FrameTimes();
	private static long lastFrameNs;
	/** Overlay row for whole frames, or null before the first window. */
	private static String[] overlayFrameRow;
	/** A gap longer than this between frames is a stall without rendering (loading, alt-tab), not a frame. */
	private static final long MAX_FRAME_NS = 1_000_000_000L;

	static {
		for (int i = 0; i < TIMERS.length; i++) {
			TIMERS[i] = new Timer();
		}
	}

	private PassTiming() {
	}

	private static final class Timer {
		int[][] startQueries;
		int[][] endQueries;
		final int[] used = new int[RING];
		final long[] cpuNs = new long[RING];
		long cpuStart;
		boolean open;
		int openSlot;
		// Accumulators: overlay window and log window
		long overlayCpu, overlayGpu;
		int overlayCpuCount, overlayGpuCount;
		long logCpu, logGpu;
		int logCpuCount, logGpuCount;
		// Last overlay averages, in ns
		double shownCpu = -1, shownGpu = -1;

		void ensureQueries() {
			if (startQueries == null) {
				startQueries = new int[RING][MAX_PER_FRAME];
				endQueries = new int[RING][MAX_PER_FRAME];
				for (int i = 0; i < RING; i++) {
					GL15C.glGenQueries(startQueries[i]);
					GL15C.glGenQueries(endQueries[i]);
				}
			}
		}
	}

	/** Start of a shader-pipeline world frame. */
	public static void frameStart() {
		if (!ExperimentalConfig.timingActive() || Minecraft.getInstance().screen != null) {
			inFrame = false;
			return;
		}

		frame++;
		int slot = frame % RING;

		// Collect the frame that used this slot RING frames ago, then free the slot.
		for (Timer timer : TIMERS) {
			int count = timer.used[slot];
			if (count > 0 || timer.cpuNs[slot] > 0) {
				timer.overlayCpu += timer.cpuNs[slot];
				timer.overlayCpuCount++;
				timer.logCpu += timer.cpuNs[slot];
				timer.logCpuCount++;
			}
			if (count > 0 && timer.startQueries != null && !gpuDisabled) {
				long gpu = 0;
				boolean available = true;
				for (int i = 0; i < count; i++) {
					if (GL15C.glGetQueryObjecti(timer.endQueries[slot][i], GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) {
						available = false;
						break;
					}
					long start = GL33C.glGetQueryObjecti64(timer.startQueries[slot][i], GL15C.GL_QUERY_RESULT);
					long end = GL33C.glGetQueryObjecti64(timer.endQueries[slot][i], GL15C.GL_QUERY_RESULT);
					gpu += Math.max(0, end - start);
				}
				if (available) {
					timer.overlayGpu += gpu;
					timer.overlayGpuCount++;
					timer.logGpu += gpu;
					timer.logGpuCount++;
				}
			}
			timer.used[slot] = 0;
			timer.cpuNs[slot] = 0;
			timer.open = false;
		}

		inFrame = true;
		begin(Pass.WORLD);
	}

	/** End of a shader-pipeline world frame. */
	public static void frameEnd() {
		if (!inFrame) {
			return;
		}
		end(Pass.WORLD);
		inFrame = false;
	}

	/**
	 * Forge RenderTickEvent listener: runs once per rendered frame, with or without a shader pack. Records the whole
	 * frame time and closes the overlay and log windows.
	 */
	public static void onRenderTick(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
		if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) {
			return;
		}
		net.coderbot.iris.vertices.VertexSelfCheck.endFrame();
		long now = System.nanoTime();
		Minecraft minecraft = Minecraft.getInstance();
		if (VertexPathStats.ENABLED) {
			// Vertex counts of this frame go into the windows only for gameplay frames with timing on.
			VertexPathStats.endFrame(ExperimentalConfig.timingActive() && minecraft.level != null && minecraft.screen == null);
		}
		if (!ExperimentalConfig.timingActive() || minecraft.level == null) {
			lastFrameNs = 0;
			logWindowStart = 0;
			if (VertexPathStats.ENABLED) {
				VertexPathStats.resetWindows();
			}
			return;
		}

		if (minecraft.screen != null) {
			// Menu open: not a gameplay frame. Restart the frame clock so the menu time is not counted either.
			lastFrameNs = 0;
		} else {
			if (lastFrameNs != 0) {
				long frameNs = now - lastFrameNs;
				if (frameNs > 0 && frameNs < MAX_FRAME_NS) {
					overlayFrames.add(frameNs);
					logFrames.add(frameNs);
				}
			}
			lastFrameNs = now;
		}

		if (now - overlayWindowStart >= OVERLAY_WINDOW_NS) {
			overlayWindowStart = now;
			updateOverlay();
		}

		int logSeconds = ExperimentalConfig.timingLogSeconds;
		if (logSeconds > 0) {
			if (logWindowStart == 0) {
				logWindowStart = now;
			} else if (now - logWindowStart >= logSeconds * 1_000_000_000L) {
				logWindowStart = now;
				writeLog(logSeconds);
			}
		} else {
			logWindowStart = 0;
			lastLoggedConfig = null;
		}
	}

	/** Frame times of one window. Summary: {average FPS, 1% low FPS, average frame ms}, or null if empty. */
	private static final class FrameTimes {
		private long[] ns = new long[1024];
		private int count;

		void add(long frameNs) {
			if (count == ns.length) {
				ns = java.util.Arrays.copyOf(ns, count * 2);
			}
			ns[count++] = frameNs;
		}

		double[] summarizeAndReset() {
			if (count == 0) {
				return null;
			}
			long total = 0;
			for (int i = 0; i < count; i++) {
				total += ns[i];
			}
			long[] sorted = java.util.Arrays.copyOf(ns, count);
			java.util.Arrays.sort(sorted);
			// 1% low: the average of the slowest 1% of frames (at least one), as FPS.
			int worst = Math.max(1, count / 100);
			long worstTotal = 0;
			for (int i = count - worst; i < count; i++) {
				worstTotal += sorted[i];
			}
			double avgMs = total / (double) count / 1_000_000.0;
			double lowMs = worstTotal / (double) worst / 1_000_000.0;
			count = 0;
			if (ns.length > 65536) {
				ns = new long[1024];
			}
			return new double[] {1000.0 / avgMs, 1000.0 / lowMs, avgMs};
		}
	}

	public static void begin(Pass pass) {
		if (!inFrame) {
			return;
		}
		Timer timer = TIMERS[pass.ordinal()];
		if (timer.open) {
			return;
		}
		int slot = frame % RING;
		timer.open = true;
		timer.openSlot = slot;
		timer.cpuStart = System.nanoTime();
		int i = timer.used[slot];
		if (i < MAX_PER_FRAME && gpuAvailable()) {
			try {
				timer.ensureQueries();
				GL33C.glQueryCounter(timer.startQueries[slot][i], GL33C.GL_TIMESTAMP);
			} catch (RuntimeException e) {
				disableAfterError(e);
			}
		}
	}

	public static void end(Pass pass) {
		Timer timer = TIMERS[pass.ordinal()];
		if (!timer.open) {
			return;
		}
		timer.open = false;
		int slot = timer.openSlot;
		timer.cpuNs[slot] += System.nanoTime() - timer.cpuStart;
		int i = timer.used[slot];
		if (i < MAX_PER_FRAME && timer.startQueries != null && !gpuDisabled) {
			GL33C.glQueryCounter(timer.endQueries[slot][i], GL33C.GL_TIMESTAMP);
			timer.used[slot] = i + 1;
		}
	}

	private static boolean gpuAvailable() {
		if (!gpuChecked) {
			gpuChecked = true;
			org.lwjgl.opengl.GLCapabilities caps = org.lwjgl.opengl.GL.getCapabilities();
			if (!(caps.OpenGL33 || caps.GL_ARB_timer_query)) {
				gpuDisabled = true;
				Iris.logger.warn("Pass timing: GPU timer queries are not supported; only CPU times will be shown");
			}
		}
		return !gpuDisabled;
	}

	private static void disableAfterError(RuntimeException e) {
		if (!gpuDisabled) {
			gpuDisabled = true;
			// Drop anything recorded so far, since some start queries may never have been issued.
			for (Timer timer : TIMERS) {
				java.util.Arrays.fill(timer.used, 0);
			}
			Iris.logger.warn("Pass timing: GPU timer queries failed; only CPU times will be shown", e);
		}
	}

	private static String ms(long totalNs, int count) {
		return count == 0 ? "-" : String.format("%.2f", totalNs / (double) count / 1_000_000.0);
	}

	private static void updateOverlay() {
		List<String[]> rows = new ArrayList<>();
		rows.add(new String[] {Iris.MODNAME + " timing (avg ms)", "CPU", "GPU"});
		boolean any = false;
		for (Pass pass : Pass.values()) {
			Timer t = TIMERS[pass.ordinal()];
			if (t.overlayCpuCount == 0 && t.overlayGpuCount == 0) {
				continue;
			}
			any = true;
			rows.add(new String[] {pass.label, ms(t.overlayCpu, t.overlayCpuCount), gpuDisabled ? "n/a" : ms(t.overlayGpu, t.overlayGpuCount)});
			t.overlayCpu = t.overlayGpu = 0;
			t.overlayCpuCount = t.overlayGpuCount = 0;
		}
		if (!any) {
			rows.add(new String[] {"no shader pack frames", "", ""});
		}
		double[] frames = overlayFrames.summarizeAndReset();
		if (frames != null) {
			rows.add(new String[] {"FPS avg / 1% low", String.format("%.0f", frames[0]), String.format("%.0f", frames[1])});
		}
		if (VertexPathStats.ENABLED) {
			rows.addAll(VertexPathStats.overlayRowsAndReset());
		}
		overlayRows = rows;
	}

	private static void writeLog(int seconds) {
		StringBuilder line = new StringBuilder("Pass timing, last ").append(seconds).append(" s (avg ms CPU/GPU):");
		boolean any = false;
		for (Pass pass : Pass.values()) {
			Timer t = TIMERS[pass.ordinal()];
			if (t.logCpuCount == 0 && t.logGpuCount == 0) {
				continue;
			}
			any = true;
			line.append(' ').append(pass.label.trim().replace(' ', '_')).append('=')
				.append(ms(t.logCpu, t.logCpuCount)).append('/').append(gpuDisabled ? "n/a" : ms(t.logGpu, t.logGpuCount));
			t.logCpu = t.logGpu = 0;
			t.logCpuCount = t.logGpuCount = 0;
		}
		double[] frames = logFrames.summarizeAndReset();
		if (frames != null) {
			String frameStats = String.format("fps=%.1f low1%%=%.1f frame_ms=%.2f", frames[0], frames[1], frames[2]);
			if (any) {
				line.append(" | ").append(frameStats);
			} else {
				// No pass was timed (shaders off): only the whole-frame numbers.
				line.setLength(0);
				line.append("Frame timing, last ").append(seconds).append(" s: ").append(frameStats);
			}
			any = true;
		}
		if (any) {
			String config = configLine();
			if (!config.equals(lastLoggedConfig)) {
				// Written when logging starts and whenever the setup changed since the last entry. An entry whose window
				// spans a change mixes both setups; the config line describes the state at its end.
				Iris.logger.info(config);
				lastLoggedConfig = config;
			}
			Iris.logger.info(line.toString());
		}
		if (VertexPathStats.ENABLED) {
			String vertices = VertexPathStats.logLineAndReset(seconds);
			if (vertices != null) {
				Iris.logger.info(vertices);
			}
		}
	}

	/** Which setup produced the following timing entries (separate launches, e.g. built-in vs standalone Flywheel compat). */
	private static String configLine() {
		StringBuilder options = new StringBuilder();
		for (ExperimentalConfig.Option option : ExperimentalConfig.OPTIONS) {
			if (!ExperimentalConfig.GROUP_TIMING.equals(option.group) && option.isOn()) {
				options.append(options.length() == 0 ? "" : ", ").append(option.name);
			}
		}
		return "Timing config: Spectacles " + jarVersion()
			+ " | shader pack: " + Iris.getCurrentPackName()
			+ " | Flywheel compat: " + FlwCompatStatus.status
			+ " | experimental options on: " + (options.length() == 0 ? "none" : options)
			+ (VertexPathStats.ENABLED ? " | vertex path stats: ON (adds CPU cost)" : "")
			+ (net.coderbot.iris.vertices.VertexSelfCheck.active ? " | vertex self-check: ON (heavy CPU cost)" : "");
	}

	private static String jarVersion() {
		if (jarVersion == null) {
			jarVersion = "unknown";
			try (java.io.InputStream in = PassTiming.class.getResourceAsStream("/spectacles-version.properties")) {
				if (in != null) {
					java.util.Properties properties = new java.util.Properties();
					properties.load(in);
					jarVersion = properties.getProperty("version", "unknown");
				}
			} catch (java.io.IOException ignored) {
			}
		}
		return jarVersion;
	}

	/** Forge RenderGuiEvent.Post listener. */
	public static void renderOverlay(RenderGuiEvent.Post event) {
		if (!ExperimentalConfig.timingOverlay) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.options.renderDebug) {
			return; // Don't draw over F3
		}
		List<String[]> rows = overlayRows;
		if (rows.isEmpty()) {
			rows = new ArrayList<>();
			rows.add(new String[] {Iris.MODNAME + " timing: waiting for shader pack frames", "", ""});
		}
		PoseStack poseStack = event.getPoseStack();
		Font font = minecraft.font;
		int labelWidth = 0;
		int numberWidth = font.width("000.00");
		for (String[] row : rows) {
			labelWidth = Math.max(labelWidth, font.width(row[0]));
			numberWidth = Math.max(numberWidth, Math.max(font.width(row[1]), font.width(row[2])));
		}
		int x = 2;
		int y = 2;
		int cpuRight = x + labelWidth + 8 + numberWidth;
		int gpuRight = cpuRight + 8 + numberWidth;
		GuiComponent.fill(poseStack, x - 1, y - 1, gpuRight + 2, y + rows.size() * 10, 0x90000000);
		RenderSystem.enableBlend();
		for (int i = 0; i < rows.size(); i++) {
			String[] row = rows.get(i);
			int color = i == 0 ? 0xFFFF55 : 0xFFFFFF;
			int rowY = y + i * 10;
			font.drawShadow(poseStack, row[0], x, rowY, color);
			font.drawShadow(poseStack, row[1], cpuRight - font.width(row[1]), rowY, color);
			font.drawShadow(poseStack, row[2], gpuRight - font.width(row[2]), rowY, color);
		}
	}
}
