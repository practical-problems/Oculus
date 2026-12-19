package net.coderbot.iris.vertices;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import org.apache.logging.log4j.LogManager;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;

/**
 * Developer tool for batch 2 (vertex writing, items 16-18): counts how many vertices take each write path, so we can
 * see whether the per-element BufferBuilder path carries enough traffic in a real pack to be worth a fast path.
 *
 * <p>Off by default. It is switched on for a whole session by the Experimental page option "Vertex path stats"
 * (key {@code vertexPathStats} in {@code config/oculus-experimental.properties}), read once at startup by
 * {@code VertexPathStatsMixinPlugin}, which then applies the counting mixins and sets {@link #ACTIVE_PROPERTY}.
 * {@link #ENABLED} is a static final read of that property, so with the tool off the counting calls in our own code
 * compile away and no counting mixin exists. Nothing here changes which path a vertex takes or what is written.
 *
 * <p>Counters are {@link LongAdder}s because BufferBuilders are also filled off the render thread (Flywheel model
 * building, mods' worker threads). The render thread folds them into per-window totals once per frame; frames with a
 * menu open are dropped, like the pass timing does. Results are reported per gameplay frame by {@code PassTiming}.
 */
public final class VertexPathStats {
	/** System property set by the mixin plugin when the counting mixins were applied. */
	public static final String ACTIVE_PROPERTY = "spectacles.vertexPathStats.active";

	public static final boolean ENABLED = Boolean.getBoolean(ACTIVE_PROPERTY);

	// What an Iris-extended BufferBuilder is writing (VertexPathSource).
	public static final int KIND_NONE = 0;
	public static final int KIND_TERRAIN = 1; // BLOCK widened to IrisVertexFormats.TERRAIN
	public static final int KIND_ENTITY = 2;  // NEW_ENTITY widened to IrisVertexFormats.ENTITY
	public static final int KIND_TEXT = 3;    // POSITION_COLOR_TEX_LIGHTMAP widened to ENTITY (normal and UV1 injected)

	// Per vertex finished on the per-element BufferBuilder path (Iris's endVertex hook), by kind.
	public static final int SLOW_TERRAIN = 0;
	public static final int SLOW_ENTITY = 1;
	public static final int SLOW_TEXT = 2;
	/** Subset of the three above: draw mode other than QUADS/TRIANGLES, so no polygon data (mid-UV, tangent) is filled. */
	public static final int SLOW_NO_POLYGON = 3;
	// Polygons whose mid-UV/normal/tangent Iris computed through BufferBuilderPolygonView (item 18's work).
	public static final int POLY_QUAD = 4;
	public static final int POLY_TRI = 5;
	// BufferBuilder.vertex(14 args) calls (item 17's entry point), by whether a 56-byte fast path could take them.
	public static final int V14_CANDIDATE = 6;
	public static final int V14_TERRAIN = 7;
	public static final int V14_OTHER_FORMAT = 8;
	public static final int V14_TEXT_BUILDER = 9;
	public static final int V14_LAYOUT = 10;
	public static final int V14_DEFAULT_COLOR = 11;
	public static final int V14_MID_VERTEX = 12;
	public static final int V14_MODE = 13;
	public static final int V14_CAPACITY = 14;
	// Embeddium's sinks: vertices our direct writers produced (already fast, never on the per-element path).
	public static final int EMB_ENTITY = 15;
	public static final int EMB_TEXT = 16;
	// Embeddium's fallback writers feeding an Iris-extended BufferBuilder (these vertices are also counted as SLOW_*).
	public static final int FALLBACK_QUAD = 17;
	public static final int FALLBACK_GLYPH = 18;
	// Batch 2 fast paths actually taken (items 16-18) and their declines.
	public static final int FAST16 = 19;          // vertices finished with direct attribute stores
	public static final int FAST16_DECLINED = 20; // layout/format/element check failed: old path ran
	public static final int FAST17 = 21;          // whole entity vertices written in one go
	public static final int FAST18 = 22;          // polygons whose data was computed from raw reads
	public static final int V14_SEPARATE_AO = 23; // vertex(14 args) declined: separate-AO alpha pending

	private static final int COUNT = 24;

	private static final LongAdder[] ADDERS = new LongAdder[COUNT];
	private static final long[] lastSum = new long[COUNT];
	private static final long[] overlayAcc = new long[COUNT];
	private static final long[] logAcc = new long[COUNT];
	private static long overlayFrames;
	private static long logFrames;

	/**
	 * Whether IrisVertexFormats.ENTITY has the 56-byte layout the whole-vertex writer (item 17) writes: normal at 32,
	 * entity IDs at 36, mid-UV at 42, tangent at 50, on a little-endian machine. Checked once; if false every candidate
	 * counts as {@link #V14_LAYOUT} and item 17 never runs.
	 */
	public static final boolean ENTITY_FAST_LAYOUT;
	private static final String LAYOUT_DESCRIPTION;

	static {
		for (int i = 0; i < COUNT; i++) {
			ADDERS[i] = new LongAdder();
		}

		VertexFormat entity = IrisVertexFormats.ENTITY;
		int offset = 0;
		int normal = -1, id = -1, midTexture = -1, tangent = -1;
		List<VertexFormatElement> elements = entity.getElements();
		for (VertexFormatElement element : elements) {
			if (element == DefaultVertexFormat.ELEMENT_NORMAL) {
				normal = offset;
			} else if (element == IrisVertexFormats.ENTITY_ID_ELEMENT) {
				id = offset;
			} else if (element == IrisVertexFormats.MID_TEXTURE_ELEMENT) {
				midTexture = offset;
			} else if (element == IrisVertexFormats.TANGENT_ELEMENT) {
				tangent = offset;
			}
			offset += element.getByteSize();
		}
		ENTITY_FAST_LAYOUT = entity.getVertexSize() == 56 && offset == 56 && normal == 32 && id == 36 && midTexture == 42 && tangent == 50
			&& ExtendedVertexLayout.ENTITY.valid && ExtendedVertexLayout.LITTLE_ENDIAN;
		LAYOUT_DESCRIPTION = "size " + entity.getVertexSize() + ", normal@" + normal + ", ids@" + id + ", midUV@" + midTexture + ", tangent@" + tangent;

		if (ENABLED) {
			LogManager.getLogger("Spectacles").info("Vertex path stats on (developer tool; reported by the timing log and overlay). "
				+ "Entity vertex layout " + (ENTITY_FAST_LAYOUT ? "matches" : "does NOT match") + " the 56-byte fast-path layout (" + LAYOUT_DESCRIPTION + ").");
		}
	}

	private VertexPathStats() {
	}

	public static void add(int counter) {
		ADDERS[counter].increment();
	}

	/** Iris's endVertex hook, once per vertex on an extended builder. */
	public static void slowVertex(int kind, boolean polygonMode) {
		ADDERS[kind == KIND_TERRAIN ? SLOW_TERRAIN : kind == KIND_TEXT ? SLOW_TEXT : SLOW_ENTITY].increment();
		if (!polygonMode) {
			ADDERS[SLOW_NO_POLYGON].increment();
		}
	}

	/**
	 * BufferBuilder.vertex(14 args), at its start. Classifies the call by the first reason a whole-vertex fast path
	 * (Emberlens's MixinBufferBuilder_FastEntityVertex, adapted) would have to decline it; only reads state.
	 */
	public static int classify(int kind, VertexFormat format, VertexFormat.Mode mode, boolean defaultColorSet,
							   int elementIndex, int nextElementByte, int capacity, boolean separateAoPending) {
		int counter;
		if (kind == KIND_TERRAIN) {
			counter = V14_TERRAIN;
		} else if (kind != KIND_ENTITY && kind != KIND_TEXT || format != IrisVertexFormats.ENTITY) {
			counter = V14_OTHER_FORMAT; // not a builder Iris widened to its entity format (vanilla formats, Flywheel's, ...)
		} else if (kind == KIND_TEXT) {
			counter = V14_TEXT_BUILDER;
		} else if (!ENTITY_FAST_LAYOUT) {
			counter = V14_LAYOUT;
		} else if (separateAoPending) {
			counter = V14_SEPARATE_AO;
		} else if (defaultColorSet) {
			counter = V14_DEFAULT_COLOR;
		} else if (elementIndex != 0) {
			counter = V14_MID_VERTEX;
		} else if (mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLES) {
			counter = V14_MODE;
		} else if (nextElementByte + 56 > capacity) {
			counter = V14_CAPACITY;
		} else {
			counter = V14_CANDIDATE;
		}
		return counter;
	}

	/** Counts a classified vertex(14 args) call. */
	public static void vertexCall(int counter) {
		ADDERS[counter].increment();
	}

	/** Embeddium fallback writer, once per vertex; counted only when it feeds an Iris-extended BufferBuilder. */
	public static void fallbackVertex(VertexConsumer consumer, int counter) {
		if (consumer instanceof VertexPathSource && ((VertexPathSource) consumer).iris$vertexPathKind() != KIND_NONE) {
			ADDERS[counter].increment();
		}
	}

	/** Render thread, once per rendered frame. Gameplay frames go into both windows; other frames' counts are dropped. */
	public static void endFrame(boolean gameplay) {
		for (int i = 0; i < COUNT; i++) {
			long sum = ADDERS[i].sum();
			long delta = sum - lastSum[i];
			lastSum[i] = sum;
			if (gameplay) {
				overlayAcc[i] += delta;
				logAcc[i] += delta;
			}
		}
		if (gameplay) {
			overlayFrames++;
			logFrames++;
		}
	}

	/** Timing turned off: forget partial windows so the next report starts clean. */
	public static void resetWindows() {
		java.util.Arrays.fill(overlayAcc, 0);
		java.util.Arrays.fill(logAcc, 0);
		overlayFrames = 0;
		logFrames = 0;
	}

	private static String perFrame(long count, long frames) {
		double value = count / (double) frames;
		return value >= 100 ? String.format("%.0f", value) : String.format("%.1f", value);
	}

	/** One log line for the last log window, per gameplay frame; resets the window. Null if there were no frames. */
	public static String logLineAndReset(int seconds) {
		long[] c = logAcc;
		long f = logFrames;
		String line = null;
		if (f > 0) {
			long v14Entity = c[V14_CANDIDATE] + c[V14_TEXT_BUILDER] + c[V14_LAYOUT] + c[V14_DEFAULT_COLOR] + c[V14_MID_VERTEX]
				+ c[V14_MODE] + c[V14_CAPACITY] + c[V14_SEPARATE_AO];
			line = "Vertex paths, last " + seconds + " s, per frame (" + f + " frames):"
				+ " per-element BufferBuilder path entity=" + perFrame(c[SLOW_ENTITY], f)
				+ " text=" + perFrame(c[SLOW_TEXT], f)
				+ " terrain=" + perFrame(c[SLOW_TERRAIN], f)
				+ " (no polygon data=" + perFrame(c[SLOW_NO_POLYGON], f) + ")"
				+ ", polygons quads=" + perFrame(c[POLY_QUAD], f) + " tris=" + perFrame(c[POLY_TRI], f)
				+ " | vertex(14 args) on entity builders=" + perFrame(v14Entity, f)
				+ ": fast-path candidates=" + perFrame(c[V14_CANDIDATE], f)
				+ ", declined: text builder=" + perFrame(c[V14_TEXT_BUILDER], f)
				+ " default color=" + perFrame(c[V14_DEFAULT_COLOR], f)
				+ " mid-vertex=" + perFrame(c[V14_MID_VERTEX], f)
				+ " mode=" + perFrame(c[V14_MODE], f)
				+ " capacity=" + perFrame(c[V14_CAPACITY], f)
				+ " layout=" + perFrame(c[V14_LAYOUT], f)
				+ "; on terrain builders=" + perFrame(c[V14_TERRAIN], f)
				+ ", other formats=" + perFrame(c[V14_OTHER_FORMAT], f)
				+ " | Embeddium fast writers entity=" + perFrame(c[EMB_ENTITY], f) + " text=" + perFrame(c[EMB_TEXT], f)
				+ " | Embeddium fallback into Iris builders quads=" + perFrame(c[FALLBACK_QUAD], f)
				+ " glyphs=" + perFrame(c[FALLBACK_GLYPH], f)
				+ " | fast paths taken: 16 direct attributes=" + perFrame(c[FAST16], f) + " (declined " + perFrame(c[FAST16_DECLINED], f) + ")"
				+ ", 17 whole vertices=" + perFrame(c[FAST17], f) + " (declined for separate AO " + perFrame(c[V14_SEPARATE_AO], f) + ")"
				+ ", 18 raw-read polygons=" + perFrame(c[FAST18], f);
		}
		java.util.Arrays.fill(logAcc, 0);
		logFrames = 0;
		return line;
	}

	/** Overlay rows {label, value, value} for the last overlay window; resets the window. Empty if no frames. */
	public static List<String[]> overlayRowsAndReset() {
		long[] c = overlayAcc;
		long f = overlayFrames;
		List<String[]> rows = new java.util.ArrayList<>();
		if (f > 0) {
			long v14Entity = c[V14_CANDIDATE] + c[V14_TEXT_BUILDER] + c[V14_LAYOUT] + c[V14_DEFAULT_COLOR] + c[V14_MID_VERTEX]
				+ c[V14_MODE] + c[V14_CAPACITY] + c[V14_SEPARATE_AO];
			rows.add(new String[] {"vertices per frame", "", ""});
			rows.add(new String[] {"  slow entity / text", perFrame(c[SLOW_ENTITY], f), perFrame(c[SLOW_TEXT], f)});
			rows.add(new String[] {"  slow terrain / polygons", perFrame(c[SLOW_TERRAIN], f), perFrame(c[POLY_QUAD] + c[POLY_TRI], f)});
			rows.add(new String[] {"  vertex(14): candidates / all", perFrame(c[V14_CANDIDATE], f), perFrame(v14Entity, f)});
			rows.add(new String[] {"  Embeddium entity / text", perFrame(c[EMB_ENTITY], f), perFrame(c[EMB_TEXT], f)});
			rows.add(new String[] {"  fallback quads / glyphs", perFrame(c[FALLBACK_QUAD], f), perFrame(c[FALLBACK_GLYPH], f)});
			rows.add(new String[] {"  fast 16 / 17", perFrame(c[FAST16], f), perFrame(c[FAST17], f)});
			rows.add(new String[] {"  fast 18 polygons", perFrame(c[FAST18], f), ""});
		}
		java.util.Arrays.fill(overlayAcc, 0);
		overlayFrames = 0;
		return rows;
	}
}
