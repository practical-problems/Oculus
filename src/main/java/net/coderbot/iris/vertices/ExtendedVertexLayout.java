package net.coderbot.iris.vertices;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import java.nio.ByteOrder;
import java.util.List;

/**
 * Byte layout of the three ways Iris widens a vanilla vertex format (batch 2, items 16-18, after Emberlens's
 * ExtendedVertexLayout). Computed once from {@link IrisVertexFormats} and checked against the offsets the original
 * per-element code hardcodes; a layout that does not match is {@link #valid} = false and no fast path uses it.
 *
 * <ul>
 *   <li>{@link #TERRAIN}: BLOCK widened to IrisVertexFormats.TERRAIN (52 bytes); Iris writes from mc_Entity on.</li>
 *   <li>{@link #ENTITY}: NEW_ENTITY widened to IrisVertexFormats.ENTITY (56 bytes); Iris writes from iris_Entity on.</li>
 *   <li>{@link #TEXT}: POSITION_COLOR_TEX_LIGHTMAP widened to ENTITY; Iris writes the normal (0) and UV1 itself.</li>
 * </ul>
 *
 * Plain data, no Minecraft state: also used by the vertex self-check to name fields and skip padding.
 */
public final class ExtendedVertexLayout {
	/** Path bits (ExperimentalConfig.vertexPathMask, or a self-check scratch builder's own mask). */
	public static final int PATH_DIRECT_ATTRIBUTES = 1;   // item 16
	public static final int PATH_WHOLE_ENTITY_VERTEX = 2; // item 17
	public static final int PATH_RAW_POLYGON_READS = 4;   // item 18

	public static final int KIND_TERRAIN = VertexPathStats.KIND_TERRAIN;
	public static final int KIND_ENTITY = VertexPathStats.KIND_ENTITY;
	public static final int KIND_TEXT = VertexPathStats.KIND_TEXT;

	/** Item 17 writes ints and shorts that the old path writes as separate shorts/bytes; equal only on little-endian. */
	public static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;

	public static final ExtendedVertexLayout TERRAIN = new ExtendedVertexLayout(KIND_TERRAIN, IrisVertexFormats.TERRAIN,
		IrisVertexFormats.ENTITY_ELEMENT, 52, 28, 32, 36, 44, 48);
	public static final ExtendedVertexLayout ENTITY = new ExtendedVertexLayout(KIND_ENTITY, IrisVertexFormats.ENTITY,
		IrisVertexFormats.ENTITY_ID_ELEMENT, 56, 32, 36, 42, 50, -1);
	public static final ExtendedVertexLayout TEXT = new ExtendedVertexLayout(KIND_TEXT, IrisVertexFormats.ENTITY,
		DefaultVertexFormat.ELEMENT_NORMAL, 56, 32, 36, 42, 50, -1);

	public final int kind;
	public final VertexFormat format;
	public final int vertexSize;
	/** Element index the per-element path stands on when Iris's endVertex hook runs, and its byte offset. */
	public final int pendingElement;
	public final int pendingOffset;
	/** nextElement() calls from the pending element back to element 0 (padding is skipped inside nextElement). */
	public final int remainingCalls;
	/** nextElement() calls from element 0 to the pending element (self-check replay of element-written prefixes). */
	public final int prefixCalls;
	public final int normalOffset;
	public final int idOffset;
	public final int midTextureOffset;
	public final int tangentOffset;
	/** -1 unless TERRAIN. */
	public final int midBlockOffset;
	/** Position (3 floats) at 0 and UV0 (2 floats) at 16: what BufferBuilderPolygonView reads. */
	public final boolean polygonReadsOk;
	public final boolean valid;
	public final String problem;
	private final String[] fieldNames;
	private final boolean[] padding;
	private final int[] elementStart;
	private final int[] elementSize;

	private ExtendedVertexLayout(int kind, VertexFormat format, VertexFormatElement pending, int expectedSize, int expectedNormal,
								 int expectedId, int expectedMidTexture, int expectedTangent, int expectedMidBlock) {
		this.kind = kind;
		this.format = format;
		this.vertexSize = format.getVertexSize();
		this.fieldNames = new String[Math.max(vertexSize, 1)];
		this.padding = new boolean[Math.max(vertexSize, 1)];
		this.elementStart = new int[Math.max(vertexSize, 1)];
		this.elementSize = new int[Math.max(vertexSize, 1)];

		List<VertexFormatElement> elements = format.getElements();
		int offset = 0;
		int pendingIndex = -1, pendingAt = -1, normal = -1, id = -1, midTexture = -1, tangent = -1, midBlock = -1;
		int position = -1, uv0 = -1;
		VertexFormatElement idElement = kind == KIND_TERRAIN ? IrisVertexFormats.ENTITY_ELEMENT : IrisVertexFormats.ENTITY_ID_ELEMENT;
		for (int i = 0; i < elements.size(); i++) {
			VertexFormatElement element = elements.get(i);
			if (element == pending && pendingIndex < 0) {
				pendingIndex = i;
				pendingAt = offset;
			}
			if (element == DefaultVertexFormat.ELEMENT_NORMAL) {
				normal = offset;
			} else if (element == idElement) {
				id = offset;
			} else if (element == IrisVertexFormats.MID_TEXTURE_ELEMENT) {
				midTexture = offset;
			} else if (element == IrisVertexFormats.TANGENT_ELEMENT) {
				tangent = offset;
			} else if (element == IrisVertexFormats.MID_BLOCK_ELEMENT) {
				midBlock = offset;
			} else if (element == DefaultVertexFormat.ELEMENT_POSITION) {
				position = offset;
			} else if (element == DefaultVertexFormat.ELEMENT_UV0) {
				uv0 = offset;
			}
			String name = name(element);
			boolean isPadding = element.getUsage() == VertexFormatElement.Usage.PADDING;
			for (int b = 0; b < element.getByteSize() && offset + b < fieldNames.length; b++) {
				fieldNames[offset + b] = name + (element.getByteSize() > 1 ? "+" + b : "");
				padding[offset + b] = isPadding;
				elementStart[offset + b] = offset;
				elementSize[offset + b] = element.getByteSize();
			}
			offset += element.getByteSize();
		}

		int remaining = 0;
		int prefix = 0;
		for (int i = 0; i < elements.size(); i++) {
			if (elements.get(i).getUsage() == VertexFormatElement.Usage.PADDING) {
				continue;
			}
			if (i >= pendingIndex) {
				remaining++;
			} else {
				prefix++;
			}
		}

		this.pendingElement = pendingIndex;
		this.pendingOffset = pendingAt;
		this.remainingCalls = remaining;
		this.prefixCalls = prefix;
		this.normalOffset = normal;
		this.idOffset = id;
		this.midTextureOffset = midTexture;
		this.tangentOffset = tangent;
		this.midBlockOffset = midBlock;
		this.polygonReadsOk = position == 0 && uv0 == 16 && vertexSize >= 24;

		String problem = null;
		if (offset != vertexSize || vertexSize != expectedSize) {
			problem = "size " + vertexSize + " (expected " + expectedSize + ")";
		} else if (pendingIndex < 0) {
			problem = "pending element not found";
		} else if (normal != expectedNormal || id != expectedId || midTexture != expectedMidTexture || tangent != expectedTangent
			|| midBlock != expectedMidBlock) {
			problem = "offsets normal@" + normal + " ids@" + id + " midUV@" + midTexture + " tangent@" + tangent + " midBlock@" + midBlock;
		} else if (kind == KIND_TEXT ? pendingAt != expectedNormal : pendingAt != expectedId) {
			problem = "pending element @" + pendingAt;
		} else if (!polygonReadsOk) {
			problem = "position/UV0 not at 0/16";
		}
		this.problem = problem;
		this.valid = problem == null;
	}

	private static String name(VertexFormatElement element) {
		if (element == DefaultVertexFormat.ELEMENT_POSITION) return "Position";
		if (element == DefaultVertexFormat.ELEMENT_COLOR) return "Color";
		if (element == DefaultVertexFormat.ELEMENT_UV0) return "UV0";
		if (element == DefaultVertexFormat.ELEMENT_UV1) return "UV1 (overlay)";
		if (element == DefaultVertexFormat.ELEMENT_UV2) return "UV2 (light)";
		if (element == DefaultVertexFormat.ELEMENT_NORMAL) return "Normal";
		if (element == IrisVertexFormats.ENTITY_ELEMENT) return "mc_Entity";
		if (element == IrisVertexFormats.ENTITY_ID_ELEMENT) return "iris_Entity";
		if (element == IrisVertexFormats.MID_TEXTURE_ELEMENT) return "mc_midTexCoord";
		if (element == IrisVertexFormats.TANGENT_ELEMENT) return "at_tangent";
		if (element == IrisVertexFormats.MID_BLOCK_ELEMENT) return "at_midBlock";
		if (element.getUsage() == VertexFormatElement.Usage.PADDING) return "Padding";
		return String.valueOf(element);
	}

	/** Name of the field a byte belongs to, e.g. "mc_midTexCoord+4". */
	public String fieldName(int byteInVertex) {
		return byteInVertex >= 0 && byteInVertex < fieldNames.length && fieldNames[byteInVertex] != null ? fieldNames[byteInVertex] : "byte " + byteInVertex;
	}

	/** Byte belongs to a PADDING element (never bound as a vertex attribute, so never read by a shader). */
	public boolean isPadding(int byteInVertex) {
		return byteInVertex >= 0 && byteInVertex < padding.length && padding[byteInVertex];
	}

	/** Start (within the vertex) of the element a byte belongs to. */
	public int elementStart(int byteInVertex) {
		return byteInVertex >= 0 && byteInVertex < elementStart.length ? elementStart[byteInVertex] : byteInVertex;
	}

	public int elementSize(int byteInVertex) {
		return byteInVertex >= 0 && byteInVertex < elementSize.length ? Math.max(1, elementSize[byteInVertex]) : 1;
	}

	public static ExtendedVertexLayout forKind(int kind) {
		return kind == KIND_TERRAIN ? TERRAIN : kind == KIND_TEXT ? TEXT : kind == KIND_ENTITY ? ENTITY : null;
	}

	public static String describe() {
		return "terrain " + (TERRAIN.valid ? "ok" : TERRAIN.problem) + ", entity " + (ENTITY.valid ? "ok" : ENTITY.problem)
			+ ", text " + (TEXT.valid ? "ok" : TEXT.problem) + ", " + (LITTLE_ENDIAN ? "little-endian" : "big-endian");
	}
}
