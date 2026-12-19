package net.coderbot.iris.vertices;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.config.ExperimentalConfig;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;

/**
 * Developer tool for batch 2 (items 16-18): proves that the fast vertex paths write exactly what the original
 * per-element path writes. Off by default (Experimental page > Timing > "Vertex self-check", applies at once).
 *
 * <p>While on, every polygon an Iris-extended BufferBuilder finishes on the render thread is recorded: per vertex either
 * the arguments of a {@code vertex(14 args)} call, or the bytes the caller wrote element by element before Iris's
 * endVertex hook ran, plus the captured entity/block-entity/item IDs and the terrain block, render type and local
 * position. Once per frame the recorded polygons are replayed into two isolated scratch builders (zero-filled, never the
 * real buffers): "old" with every fast path off, and "new" with the paths currently enabled on the Experimental page.
 * They are compared after every vertex (buffer position, element index and element, BufferBuilder's vertex count, Iris's
 * polygon counter, extending / injectNormalAndUV1, capacity) and after the polygon (every byte, including the computed
 * mid-UV, tangent and normal). The live bytes are also compared with the replay that used the live builder's own paths,
 * which validates the recorder itself (with every option off this is the old-vs-old check). Padding bytes are skipped
 * only in that live comparison: the old path leaves them as whatever was in memory, and PADDING elements are never bound
 * as vertex attributes, so no shader reads them. Item 18's raw reads are bounds-checked while this is on.
 *
 * <p>The first mismatch is logged with the format, vertex, field and both values, then the check switches itself off
 * (turn the option off and on to re-arm). A summary is logged every 10 s while it runs.
 */
public final class VertexSelfCheck {
	private static final Logger LOGGER = LogManager.getLogger("Spectacles");

	public static final int INPUT_WHOLE_VERTEX = 1; // vertex(14 args)
	public static final int INPUT_ELEMENTS = 2;     // element calls, then endVertex()

	private static final int MAX_PER_FRAME = 1024;
	private static final long SUMMARY_NS = 10_000_000_000L;

	/** Hot-path flag: option on and not switched off by a mismatch. */
	public static boolean active;
	/** True while scratch builders replay: nothing is recorded or counted then. */
	public static boolean replaying;
	private static boolean stoppedByMismatch;

	private static final ArrayDeque<Sample> pending = new ArrayDeque<>();
	private static BufferBuilder scratchOld;
	private static BufferBuilder scratchNew;
	private static long lastSummaryNs;

	// Summary counters (render thread only).
	private static long polygons, wholeVertices, elementVertices, liveCompared, liveSkipped, paddingIgnored, rawReads;
	private static long dropped, notOnRenderThread, skippedNoExtension, newPathTaken;
	private static final long[] perKind = new long[4];

	private VertexSelfCheck() {
	}

	/** ExperimentalConfig.apply(). */
	public static void setEnabled(boolean enabled) {
		boolean was = active;
		if (enabled && !was && !stoppedByMismatch) {
			resetCounters();
			LOGGER.info("Vertex self-check on: replaying recorded polygons through the old path and the enabled fast paths. Layouts: "
				+ ExtendedVertexLayout.describe());
		}
		if (!enabled) {
			if (was) {
				logSummary("stopped");
			}
			stoppedByMismatch = false;
			pending.clear();
		}
		active = enabled && !stoppedByMismatch;
	}

	private static void resetCounters() {
		polygons = wholeVertices = elementVertices = liveCompared = liveSkipped = paddingIgnored = rawReads = 0;
		dropped = notOnRenderThread = skippedNoExtension = newPathTaken = 0;
		java.util.Arrays.fill(perKind, 0);
		lastSummaryNs = System.nanoTime();
	}

	/** Recording happens on the render thread only (scratch replays and CapturedRenderingState are render-thread state). */
	public static boolean canRecord(VertexFormat.Mode mode) {
		if (replaying) {
			return false;
		}
		if (mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLES) {
			return false;
		}
		if (!RenderSystem.isOnRenderThread()) {
			notOnRenderThread++;
			return false;
		}
		return true;
	}

	static final class Vertex {
		int type;
		float x, y, z, red, green, blue, alpha, u, v, normalX, normalY, normalZ;
		int overlay, light;
		byte[] prefix;
		int entity, blockEntity, item;
		short block, renderType;
		int localX, localY, localZ;
	}

	static final class Sample {
		int kind;
		VertexFormat.Mode mode;
		Vertex[] vertices;
		byte[] live;
		int liveMask;
	}

	/** Per live builder; created lazily by MixinBufferBuilder while the check is on. */
	public static final class Recorder {
		private final Vertex[] vertices = new Vertex[4];
		private int count;
		private boolean poisoned;
		private int kind;
		private VertexFormat.Mode mode;

		public void reset() {
			count = 0;
			poisoned = false;
		}

		private Vertex next(int kind, VertexFormat.Mode mode, short block, short renderType, int localX, int localY, int localZ) {
			if (count == 0) {
				this.kind = kind;
				this.mode = mode;
			} else if (this.kind != kind || this.mode != mode) {
				poisoned = true;
			}
			if (count >= vertices.length) {
				poisoned = true;
				return null;
			}
			Vertex vertex = new Vertex();
			CapturedRenderingState state = CapturedRenderingState.INSTANCE;
			vertex.entity = state.getCurrentRenderedEntity();
			vertex.blockEntity = state.getCurrentRenderedBlockEntity();
			vertex.item = state.getCurrentRenderedItem();
			vertex.block = block;
			vertex.renderType = renderType;
			vertex.localX = localX;
			vertex.localY = localY;
			vertex.localZ = localZ;
			vertices[count++] = vertex;
			return vertex;
		}

		public void recordWholeVertex(int kind, VertexFormat.Mode mode, short block, short renderType, int localX, int localY, int localZ,
									  float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
									  int overlay, int light, float normalX, float normalY, float normalZ) {
			Vertex vertex = next(kind, mode, block, renderType, localX, localY, localZ);
			if (vertex == null) {
				return;
			}
			vertex.type = INPUT_WHOLE_VERTEX;
			vertex.x = x;
			vertex.y = y;
			vertex.z = z;
			vertex.red = red;
			vertex.green = green;
			vertex.blue = blue;
			vertex.alpha = alpha;
			vertex.u = u;
			vertex.v = v;
			vertex.overlay = overlay;
			vertex.light = light;
			vertex.normalX = normalX;
			vertex.normalY = normalY;
			vertex.normalZ = normalZ;
		}

		/** Bytes [start, start + length) were written element by element; Iris's endVertex hook is about to run. */
		public void recordElements(int kind, VertexFormat.Mode mode, short block, short renderType, int localX, int localY, int localZ,
								   ByteBuffer buffer, int start, int length) {
			Vertex vertex = next(kind, mode, block, renderType, localX, localY, localZ);
			if (vertex == null) {
				return;
			}
			vertex.type = INPUT_ELEMENTS;
			vertex.prefix = new byte[length];
			for (int i = 0; i < length; i++) {
				vertex.prefix[i] = buffer.get(start + i);
			}
		}

		/** A vertex of the current polygon could not be recorded faithfully: drop the polygon. */
		public void markUnrecordable() {
			poisoned = true;
		}

		/** Iris finished a polygon ending at {@code end}; queue it for replay if every vertex was recorded. */
		public void polygonDone(ByteBuffer buffer, int end, int stride, int vertexAmount, int liveMask) {
			if (active && !poisoned && count == vertexAmount && end - stride * vertexAmount >= 0) {
				if (pending.size() >= MAX_PER_FRAME) {
					dropped++;
				} else {
					Sample sample = new Sample();
					sample.kind = kind;
					sample.mode = mode;
					sample.vertices = java.util.Arrays.copyOf(vertices, count);
					sample.live = new byte[stride * vertexAmount];
					int from = end - stride * vertexAmount;
					for (int i = 0; i < sample.live.length; i++) {
						sample.live[i] = buffer.get(from + i);
					}
					sample.liveMask = liveMask;
					pending.add(sample);
				}
			} else if (active && count > 0) {
				dropped++;
			}
			java.util.Arrays.fill(vertices, null);
			reset();
		}
	}

	private static final class Result {
		byte[] bytes;
		int[] nextElementByte, elementIndex, vertices, polygonCount, capacity;
		VertexFormatElement[] element;
		boolean[] extending, injects;
	}

	/** Render thread, once per frame (PassTiming's render tick). Replays and compares the recorded polygons. */
	public static void endFrame() {
		if (!active) {
			if (!pending.isEmpty()) {
				pending.clear();
			}
			return;
		}
		if (!pending.isEmpty()) {
			if (!BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat()) {
				skippedNoExtension += pending.size();
				pending.clear();
			} else {
				int testMask = ExperimentalConfig.vertexPathMask;
				CapturedRenderingState state = CapturedRenderingState.INSTANCE;
				int savedEntity = state.getCurrentRenderedEntity();
				int savedBlockEntity = state.getCurrentRenderedBlockEntity();
				int savedItem = state.getCurrentRenderedItem();
				replaying = true;
				try {
					Sample sample;
					while (active && (sample = pending.poll()) != null) {
						check(sample, testMask);
					}
				} catch (Throwable t) {
					LOGGER.error("Vertex self-check: a replay failed; switching the check off", t);
					stop();
					scratchOld = null;
					scratchNew = null;
				} finally {
					replaying = false;
					state.setCurrentEntity(savedEntity);
					state.setCurrentBlockEntity(savedBlockEntity);
					state.setCurrentRenderedItem(savedItem);
					pending.clear();
				}
			}
		}
		long now = System.nanoTime();
		if (active && now - lastSummaryNs >= SUMMARY_NS) {
			lastSummaryNs = now;
			logSummary("running");
		}
	}

	private static void stop() {
		stoppedByMismatch = true;
		active = false;
		pending.clear();
	}

	private static VertexFormat vanillaFormat(int kind) {
		return kind == VertexPathStats.KIND_TERRAIN ? DefaultVertexFormat.BLOCK
			: kind == VertexPathStats.KIND_TEXT ? DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP : DefaultVertexFormat.NEW_ENTITY;
	}

	private static void check(Sample sample, int testMask) {
		ExtendedVertexLayout layout = ExtendedVertexLayout.forKind(sample.kind);
		if (layout == null || !layout.valid) {
			dropped++;
			return;
		}
		if (scratchOld == null) {
			scratchOld = new BufferBuilder(512);
			scratchNew = new BufferBuilder(512);
		}
		Result old = replay(scratchOld, 0, sample, layout);
		Result now = replay(scratchNew, testMask, sample, layout);
		if (old == null || now == null) {
			return;
		}

		polygons++;
		perKind[sample.kind]++;
		for (Vertex vertex : sample.vertices) {
			if (vertex.type == INPUT_WHOLE_VERTEX) {
				wholeVertices++;
			} else {
				elementVertices++;
			}
		}
		if (testMask != 0) {
			newPathTaken++;
		}

		String what = "old path vs paths " + maskName(testMask);
		if (!compareState(sample, layout, old, now, what) || !compareBytes(sample, layout, old.bytes, now.bytes, what, false)) {
			return;
		}

		Result sameAsLive = sample.liveMask == 0 ? old : sample.liveMask == testMask ? now : null;
		if (sameAsLive == null) {
			liveSkipped++;
			return;
		}
		liveCompared++;
		compareBytes(sample, layout, sameAsLive.bytes, sample.live, "replay (paths " + maskName(sample.liveMask) + ") vs live buffer", true);
	}

	private static Result replay(BufferBuilder builder, int mask, Sample sample, ExtendedVertexLayout layout) {
		VertexPathControl control = (VertexPathControl) builder;
		control.iris$setPathMask(mask);
		builder.begin(sample.mode, vanillaFormat(sample.kind));
		try {
			if (control.iris$vertexPathKind() != sample.kind) {
				skippedNoExtension++;
				return null;
			}
			ByteBuffer buffer = control.iris$buffer();
			MemoryUtil.memSet(MemoryUtil.memAddress(buffer, 0), 0, buffer.capacity());

			int n = sample.vertices.length;
			Result result = new Result();
			result.nextElementByte = new int[n];
			result.elementIndex = new int[n];
			result.vertices = new int[n];
			result.polygonCount = new int[n];
			result.capacity = new int[n];
			result.element = new VertexFormatElement[n];
			result.extending = new boolean[n];
			result.injects = new boolean[n];

			CapturedRenderingState state = CapturedRenderingState.INSTANCE;
			BlockSensitiveBufferBuilder blockSensitive = (BlockSensitiveBufferBuilder) builder;
			for (int i = 0; i < n; i++) {
				Vertex vertex = sample.vertices[i];
				state.setCurrentEntity(vertex.entity);
				state.setCurrentBlockEntity(vertex.blockEntity);
				state.setCurrentRenderedItem(vertex.item);
				blockSensitive.beginBlock(vertex.block, vertex.renderType, vertex.localX, vertex.localY, vertex.localZ);
				if (vertex.type == INPUT_WHOLE_VERTEX) {
					builder.vertex(vertex.x, vertex.y, vertex.z, vertex.red, vertex.green, vertex.blue, vertex.alpha, vertex.u, vertex.v,
						vertex.overlay, vertex.light, vertex.normalX, vertex.normalY, vertex.normalZ);
				} else {
					ByteBuffer target = control.iris$buffer();
					int at = control.iris$nextElementByte();
					for (int b = 0; b < vertex.prefix.length; b++) {
						target.put(at + b, vertex.prefix[b]);
					}
					for (int call = 0; call < layout.prefixCalls; call++) {
						builder.nextElement();
					}
					builder.endVertex();
				}
				result.nextElementByte[i] = control.iris$nextElementByte();
				result.elementIndex[i] = control.iris$elementIndex();
				result.element[i] = control.iris$currentElement();
				result.vertices[i] = control.iris$vertices();
				result.polygonCount[i] = control.iris$polygonVertexCount();
				result.capacity[i] = control.iris$buffer().capacity();
				result.extending[i] = control.iris$extending();
				result.injects[i] = control.iris$injectsNormalAndUV1();
			}
			blockSensitive.endBlock();

			int length = layout.vertexSize * n;
			ByteBuffer finished = control.iris$buffer();
			result.bytes = new byte[length];
			for (int b = 0; b < length && b < finished.capacity(); b++) {
				result.bytes[b] = finished.get(b);
			}
			return result;
		} finally {
			builder.end();
			builder.discard();
			control.iris$setPathMask(-1);
		}
	}

	private static boolean compareState(Sample sample, ExtendedVertexLayout layout, Result old, Result now, String what) {
		for (int i = 0; i < sample.vertices.length; i++) {
			String field = null;
			String a = null, b = null;
			if (old.nextElementByte[i] != now.nextElementByte[i]) {
				field = "buffer position (nextElementByte)";
				a = "" + old.nextElementByte[i];
				b = "" + now.nextElementByte[i];
			} else if (old.elementIndex[i] != now.elementIndex[i] || old.element[i] != now.element[i]) {
				field = "element state (elementIndex/currentElement)";
				a = old.elementIndex[i] + "/" + old.element[i];
				b = now.elementIndex[i] + "/" + now.element[i];
			} else if (old.vertices[i] != now.vertices[i]) {
				field = "BufferBuilder vertex count";
				a = "" + old.vertices[i];
				b = "" + now.vertices[i];
			} else if (old.polygonCount[i] != now.polygonCount[i]) {
				field = "Iris polygon vertex counter";
				a = "" + old.polygonCount[i];
				b = "" + now.polygonCount[i];
			} else if (old.capacity[i] != now.capacity[i]) {
				field = "buffer capacity";
				a = "" + old.capacity[i];
				b = "" + now.capacity[i];
			} else if (old.extending[i] != now.extending[i] || old.injects[i] != now.injects[i]) {
				field = "extending/injectNormalAndUV1";
				a = old.extending[i] + "/" + old.injects[i];
				b = now.extending[i] + "/" + now.injects[i];
			}
			if (field != null) {
				mismatch(what, sample, layout, "after vertex " + i + ": " + field + ": old=" + a + ", new=" + b);
				return false;
			}
		}
		return true;
	}

	private static boolean compareBytes(Sample sample, ExtendedVertexLayout layout, byte[] expected, byte[] actual, String what, boolean skipPadding) {
		int stride = layout.vertexSize;
		int length = Math.min(expected.length, actual.length);
		if (expected.length != actual.length) {
			mismatch(what, sample, layout, "length " + expected.length + " vs " + actual.length);
			return false;
		}
		for (int i = 0; i < length; i++) {
			if (expected[i] == actual[i]) {
				continue;
			}
			int inVertex = i % stride;
			if (skipPadding && layout.isPadding(inVertex)) {
				paddingIgnored++;
				continue;
			}
			int vertex = i / stride;
			int start = vertex * stride + layout.elementStart(inVertex);
			int size = layout.elementSize(inVertex);
			mismatch(what, sample, layout, "vertex " + vertex + " field " + layout.fieldName(inVertex) + " (byte " + inVertex + "): first="
				+ describe(expected, start, size) + ", second=" + describe(actual, start, size));
			return false;
		}
		return true;
	}

	private static String describe(byte[] bytes, int start, int size) {
		StringBuilder hex = new StringBuilder("0x");
		long value = 0;
		for (int i = size - 1; i >= 0; i--) {
			int b = start + i < bytes.length ? bytes[start + i] & 0xFF : 0;
			hex.append(String.format("%02x", b));
			value = (value << 8) | b;
		}
		if (size == 4) {
			return hex + " (int " + (int) value + ", float " + Float.intBitsToFloat((int) value) + ")";
		}
		return hex.toString();
	}

	private static void mismatch(String what, Sample sample, ExtendedVertexLayout layout, String detail) {
		StringBuilder inputs = new StringBuilder();
		for (Vertex vertex : sample.vertices) {
			inputs.append(vertex.type == INPUT_WHOLE_VERTEX ? 'W' : 'E');
		}
		LOGGER.warn("Vertex self-check MISMATCH, " + what + ": " + detail + ". Polygon: " + kindName(sample.kind) + " ("
			+ layout.vertexSize + "-byte format), " + sample.mode + ", " + sample.vertices.length + " vertices, inputs " + inputs
			+ " (W = vertex(14 args), E = element calls). Check switched off; turn the option off and on to re-arm.");
		logSummary("at mismatch");
		stop();
	}

	/** Item 18 (raw polygon reads) found a read outside the polygon or the buffer while the check is on. */
	public static void rawReadOutOfBounds(String detail) {
		if (!active) {
			return; // already reported (the rest of that polygon's reads would repeat it)
		}
		LOGGER.warn("Vertex self-check MISMATCH, raw polygon read (item 18): " + detail + ". Check switched off; turn the option off and on to re-arm.");
		stop();
	}

	public static void countRawReads(int reads) {
		rawReads += reads;
	}

	private static String kindName(int kind) {
		return kind == VertexPathStats.KIND_TERRAIN ? "terrain" : kind == VertexPathStats.KIND_TEXT ? "text" : "entity";
	}

	public static String maskName(int mask) {
		if (mask == 0) {
			return "none (old path)";
		}
		StringBuilder name = new StringBuilder();
		if ((mask & ExtendedVertexLayout.PATH_DIRECT_ATTRIBUTES) != 0) name.append("16");
		if ((mask & ExtendedVertexLayout.PATH_WHOLE_ENTITY_VERTEX) != 0) name.append(name.length() > 0 ? "+" : "").append("17");
		if ((mask & ExtendedVertexLayout.PATH_RAW_POLYGON_READS) != 0) name.append(name.length() > 0 ? "+" : "").append("18");
		return name.toString();
	}

	private static void logSummary(String when) {
		LOGGER.info("Vertex self-check (" + when + ", testing paths " + maskName(ExperimentalConfig.vertexPathMask) + "): polygons checked="
			+ polygons + " (terrain " + perKind[VertexPathStats.KIND_TERRAIN] + ", entity " + perKind[VertexPathStats.KIND_ENTITY]
			+ ", text " + perKind[VertexPathStats.KIND_TEXT] + "; vertices from vertex(14 args) " + wholeVertices + ", from element calls "
			+ elementVertices + "), live buffer compared=" + liveCompared + " (padding bytes ignored " + paddingIgnored + ", skipped "
			+ liveSkipped + " recorded under other options), raw reads checked=" + rawReads + ", not recorded: off render thread "
			+ notOnRenderThread + ", dropped " + dropped + ", no extension " + skippedNoExtension + (stoppedByMismatch ? " | STOPPED BY MISMATCH" : ""));
	}
}
