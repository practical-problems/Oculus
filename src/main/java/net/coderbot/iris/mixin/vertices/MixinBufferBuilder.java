package net.coderbot.iris.mixin.vertices;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferVertexConsumer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.config.ExperimentalConfig;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.coderbot.iris.vertices.NormI8;
import org.jetbrains.annotations.NotNull;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.vertices.BlockSensitiveBufferBuilder;
import net.coderbot.iris.vertices.BufferBuilderPolygonView;
import net.coderbot.iris.vertices.ExtendedDataHelper;
import net.coderbot.iris.vertices.ExtendedVertexLayout;
import net.coderbot.iris.vertices.ExtendingBufferBuilder;
import net.coderbot.iris.vertices.IrisVertexFormats;
import net.coderbot.iris.vertices.NormalHelper;
import net.coderbot.iris.vertices.SeparateAoState;
import net.coderbot.iris.vertices.VertexPathControl;
import net.coderbot.iris.vertices.VertexPathStats;
import net.coderbot.iris.vertices.VertexSelfCheck;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Dynamically and transparently extends the vanilla vertex formats with additional data
 */
@Mixin(BufferBuilder.class)
public abstract class MixinBufferBuilder extends DefaultedVertexConsumer implements BufferVertexConsumer, BlockSensitiveBufferBuilder, ExtendingBufferBuilder, VertexPathControl {
	@Unique
	private boolean extending;

	@Unique
	private boolean iris$shouldNotExtend = false;

	@Unique
	private boolean iris$isTerrain = false;

	@Unique
	private int vertexCount;

	@Unique
	private final BufferBuilderPolygonView polygon = new BufferBuilderPolygonView();

	@Unique
	private final Vector3f normal = new Vector3f();

	@Unique
	private boolean injectNormalAndUV1;

	@Unique
	private short currentBlock;

	@Unique
	private short currentRenderType;

	@Unique
	private int currentLocalPosX;

	@Unique
	private int currentLocalPosY;

	@Unique
	private int currentLocalPosZ;

	/** Batch 2: byte layout of the format Iris widened this builder to (null when not extending). */
	@Unique
	private ExtendedVertexLayout iris$layout;

	/** Batch 2: -1 = follow the Experimental page; self-check scratch builders set a fixed path mask. */
	@Unique
	private int iris$pathMask = -1;

	/** Vertex self-check (developer tool): inputs of the polygon being written, render thread only. */
	@Unique
	private VertexSelfCheck.Recorder iris$recorder;

	@Unique
	private boolean iris$wholeVertexRecorded;

	/** Item 17 finished the vertex (including Iris's part) before calling endVertex(); Iris's endVertex hook skips it. */
	@Unique
	private boolean iris$skipEndVertexHook;

	@Shadow
	private boolean fastFormat;

	@Shadow
	private boolean fullFormat;

	@Shadow
	private ByteBuffer buffer;

	@Shadow
	private VertexFormat.Mode mode;

	@Shadow
	private VertexFormat format;

	@Shadow
	private int nextElementByte;

	@Shadow
	private @Nullable VertexFormatElement currentElement;

	@Shadow
	private int elementIndex;

	@Shadow
	private int vertices;

	@Shadow
	public abstract void begin(VertexFormat.Mode drawMode, VertexFormat vertexFormat);

	@Shadow
	public abstract void putShort(int i, short s);

	@Shadow
	protected abstract void switchFormat(VertexFormat arg);

	@Shadow
	public abstract void nextElement();

	@Override
	public void iris$beginWithoutExtending(VertexFormat.Mode drawMode, VertexFormat vertexFormat) {
		iris$shouldNotExtend = true;
		begin(drawMode, vertexFormat);
		iris$shouldNotExtend = false;
	}

	@Inject(method = "begin", at = @At("HEAD"))
	private void iris$onBegin(VertexFormat.Mode drawMode, VertexFormat format, CallbackInfo ci) {
		boolean shouldExtend = (!iris$shouldNotExtend) && BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat();
		extending = shouldExtend && (format == DefaultVertexFormat.BLOCK || format == DefaultVertexFormat.NEW_ENTITY
			|| format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
		vertexCount = 0;

		if (extending) {
			injectNormalAndUV1 = format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP;
		}

		iris$layout = null;
		iris$wholeVertexRecorded = false;
		iris$skipEndVertexHook = false;
		if (iris$recorder != null) {
			iris$recorder.reset();
		}
	}

	@Inject(method = "begin", at = @At("RETURN"))
	private void iris$afterBegin(VertexFormat.Mode drawMode, VertexFormat format, CallbackInfo ci) {
		if (extending) {
			if (format == DefaultVertexFormat.BLOCK) {
				this.switchFormat(IrisVertexFormats.TERRAIN);
				this.iris$isTerrain = true;
			} else {
				this.switchFormat(IrisVertexFormats.ENTITY);
				this.iris$isTerrain = false;
			}
			this.currentElement = this.format.getElements().get(0);
			this.iris$layout = this.iris$isTerrain ? ExtendedVertexLayout.TERRAIN
				: this.injectNormalAndUV1 ? ExtendedVertexLayout.TEXT : ExtendedVertexLayout.ENTITY;
		}
	}

	/**
	 * Batch 2 entry for whole vertices. With every option off this only reads static flags and the vanilla method runs.
	 * Classifies the call for the vertex path counters, records it for the vertex self-check, and with item 17 on
	 * writes the whole vertex itself and cancels the vanilla method.
	 */
	@Inject(method = "vertex(FFFFFFFFFIIFFF)V", at = @At("HEAD"), cancellable = true)
	private void iris$onWholeVertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
									int overlay, int light, float normalX, float normalY, float normalZ, CallbackInfo ci) {
		if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
			VertexPathStats.vertexCall(iris$classifyWholeVertex());
		}
		if (VertexSelfCheck.active && extending) {
			iris$recordWholeVertex(x, y, z, red, green, blue, alpha, u, v, overlay, light, normalX, normalY, normalZ);
		}
		if ((iris$effectivePathMask() & ExtendedVertexLayout.PATH_WHOLE_ENTITY_VERTEX) != 0
			&& iris$writeWholeEntityVertex(x, y, z, red, green, blue, alpha, u, v, overlay, light, normalX, normalY, normalZ)) {
			ci.cancel();
		}
	}

	/** Which VertexPathStats.V14_* case this call is; V14_CANDIDATE means item 17 may write it. Reads state only. */
	@Unique
	private int iris$classifyWholeVertex() {
		return VertexPathStats.classify(iris$vertexPathKind(), this.format, this.mode, this.defaultColorSet, this.elementIndex,
			this.nextElementByte, this.buffer.capacity(), ((SeparateAoState) (Object) this).iris$separateAoPending());
	}

	/**
	 * Item 17 (after Emberlens's MixinBufferBuilder_FastEntityVertex): writes a whole 56-byte Iris entity vertex with
	 * direct memory stores. Only for a builder Iris widened from NEW_ENTITY to exactly IrisVertexFormats.ENTITY, at the
	 * start of a vertex, without a default colour or pending separate-AO alpha, in QUADS/TRIANGLES, with room for the
	 * vertex, on a little-endian machine (VertexPathStats.classify). Writes the same bytes as vanilla's element calls
	 * plus Iris's endVertex hook (the normal's padding byte and the trailing padding stay untouched, as there), finishes
	 * the polygon at the same point, then runs endVertex() for vanilla and other mods with Iris's hook skipped.
	 */
	@Unique
	private boolean iris$writeWholeEntityVertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
												int overlay, int light, float normalX, float normalY, float normalZ) {
		if (iris$classifyWholeVertex() != VertexPathStats.V14_CANDIDATE) {
			return false;
		}
		long vertex = MemoryUtil.memAddress(this.buffer, 0) + this.nextElementByte;
		MemoryUtil.memPutFloat(vertex, x);
		MemoryUtil.memPutFloat(vertex + 4, y);
		MemoryUtil.memPutFloat(vertex + 8, z);
		MemoryUtil.memPutInt(vertex + 12, ((int) (red * 255.0F) & 0xFF) | ((int) (green * 255.0F) & 0xFF) << 8
			| ((int) (blue * 255.0F) & 0xFF) << 16 | ((int) (alpha * 255.0F) & 0xFF) << 24);
		MemoryUtil.memPutFloat(vertex + 16, u);
		MemoryUtil.memPutFloat(vertex + 20, v);
		MemoryUtil.memPutInt(vertex + 24, overlay);
		MemoryUtil.memPutInt(vertex + 28, light);
		MemoryUtil.memPutByte(vertex + 32, BufferVertexConsumer.normalIntValue(normalX));
		MemoryUtil.memPutByte(vertex + 33, BufferVertexConsumer.normalIntValue(normalY));
		MemoryUtil.memPutByte(vertex + 34, BufferVertexConsumer.normalIntValue(normalZ));
		CapturedRenderingState state = CapturedRenderingState.INSTANCE;
		MemoryUtil.memPutShort(vertex + 36, (short) state.getCurrentRenderedEntity());
		MemoryUtil.memPutShort(vertex + 38, (short) state.getCurrentRenderedBlockEntity());
		MemoryUtil.memPutShort(vertex + 40, (short) state.getCurrentRenderedItem());
		MemoryUtil.memPutLong(vertex + 42, 0L);
		MemoryUtil.memPutInt(vertex + 50, 0);
		this.nextElementByte += 56;
		iris$wholeVertexRecorded = false; // Iris's endVertex hook (which consumes this flag) is skipped below

		vertexCount++;
		if (mode == VertexFormat.Mode.QUADS && vertexCount == 4 || mode == VertexFormat.Mode.TRIANGLES && vertexCount == 3) {
			if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
				VertexPathStats.add(vertexCount == 4 ? VertexPathStats.POLY_QUAD : VertexPathStats.POLY_TRI);
			}
			fillExtendedData(vertexCount);
		}
		if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
			VertexPathStats.add(VertexPathStats.FAST17);
		}

		iris$skipEndVertexHook = true;
		this.endVertex();
		return true;
	}

	@Unique
	private void iris$recordWholeVertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
										int overlay, int light, float normalX, float normalY, float normalZ) {
		if (!VertexSelfCheck.canRecord(mode)) {
			return;
		}
		if (iris$recorder == null) {
			iris$recorder = new VertexSelfCheck.Recorder();
		}
		if (elementIndex != 0 || defaultColorSet) {
			// A call in the middle of a vertex, or with a default colour, cannot be replayed faithfully.
			iris$recorder.markUnrecordable();
			return;
		}
		iris$recorder.recordWholeVertex(iris$vertexPathKind(), mode, currentBlock, currentRenderType, currentLocalPosX, currentLocalPosY,
			currentLocalPosZ, x, y, z, red, green, blue, alpha, u, v, overlay, light, normalX, normalY, normalZ);
		iris$wholeVertexRecorded = true;
	}

	/** Self-check: the element bytes written so far for this vertex, just before Iris's endVertex hook adds its own. */
	@Unique
	private void iris$recordElements() {
		if (iris$wholeVertexRecorded) {
			iris$wholeVertexRecorded = false;
			return;
		}
		if (!VertexSelfCheck.canRecord(mode)) {
			return;
		}
		if (iris$recorder == null) {
			iris$recorder = new VertexSelfCheck.Recorder();
		}
		ExtendedVertexLayout layout = iris$layout;
		if (layout == null || !layout.valid || format != layout.format || elementIndex != layout.pendingElement) {
			iris$recorder.markUnrecordable();
			return;
		}
		iris$recorder.recordElements(iris$vertexPathKind(), mode, currentBlock, currentRenderType, currentLocalPosX, currentLocalPosY,
			currentLocalPosZ, buffer, nextElementByte - layout.pendingOffset, layout.pendingOffset);
	}

	/** Paths in effect for this builder: its own mask (self-check scratch builders) or the Experimental page's. */
	@Unique
	private int iris$effectivePathMask() {
		int mask = iris$pathMask;
		return mask >= 0 ? mask : ExperimentalConfig.vertexPathMask;
	}

	@Override
	public @NotNull VertexConsumer uv2(int pBufferVertexConsumer0, int pInt1) {
		if (injectNormalAndUV1 && currentElement == DefaultVertexFormat.ELEMENT_UV1) {
			this.putShort(0, (short) 0);
			this.putShort(2, (short) 10);
			this.nextElement();
		}
		return BufferVertexConsumer.super.uv2(pBufferVertexConsumer0, pInt1);
	}

	@ModifyArg(method = "begin", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;switchFormat(Lcom/mojang/blaze3d/vertex/VertexFormat;)V"))
	private VertexFormat iris$afterBeginSwitchFormat(VertexFormat arg) {
		if (extending) {
			if (format == DefaultVertexFormat.NEW_ENTITY) {
				return IrisVertexFormats.ENTITY;
			} else {
				return IrisVertexFormats.TERRAIN;
			}
		}
		return arg;
	}


	@Inject(method = "discard()V", at = @At("HEAD"))
	private void iris$onDiscard(CallbackInfo ci) {
		extending = false;
		injectNormalAndUV1 = false;
		vertexCount = 0;
		iris$layout = null;
		iris$wholeVertexRecorded = false;
		iris$skipEndVertexHook = false;
		if (iris$recorder != null) {
			iris$recorder.reset();
		}
	}

	@Inject(method = "switchFormat", at = @At("RETURN"))
	private void iris$preventHardcodedVertexWriting(VertexFormat format, CallbackInfo ci) {
		if (!extending) {
			return;
		}

		fastFormat = false;
		fullFormat = false;
	}

	@Inject(method = "endVertex", at = @At("HEAD"))
	private void iris$beforeNext(CallbackInfo ci) {
		if (iris$skipEndVertexHook) {
			iris$skipEndVertexHook = false;
			return;
		}

		if (!extending) {
			return;
		}

		if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
			// Developer counter (Experimental page > Vertex path stats); a static final, so this is gone when off.
			VertexPathStats.slowVertex(iris$vertexPathKind(), mode == VertexFormat.Mode.QUADS || mode == VertexFormat.Mode.TRIANGLES);
		}

		if (VertexSelfCheck.active) {
			iris$recordElements();
		}

		// Item 16 (Experimental page > Direct extended attributes): same bytes and element moves, fewer calls.
		boolean direct = (iris$effectivePathMask() & ExtendedVertexLayout.PATH_DIRECT_ATTRIBUTES) != 0 && iris$finishAttributesDirect();

		if (!direct) {
			if (injectNormalAndUV1 && currentElement == DefaultVertexFormat.ELEMENT_NORMAL) {
				this.putInt(0, 0);
				this.nextElement();
			}

			if (iris$isTerrain) {
				// ENTITY_ELEMENT
				this.putShort(0, currentBlock);
				this.putShort(2, currentRenderType);
			} else {
				// ENTITY_ELEMENT
				this.putShort(0, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity());
				this.putShort(2, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity());
				this.putShort(4, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem());
			}

			this.nextElement();

			// MID_TEXTURE_ELEMENT
			this.putFloat(0, 0);
			this.putFloat(4, 0);
			this.nextElement();
			// TANGENT_ELEMENT
			this.putInt(0, 0);
			this.nextElement();
			if (iris$isTerrain) {
				// MID_BLOCK_ELEMENT
				int posIndex = this.nextElementByte - 48;
				float x = buffer.getFloat(posIndex);
				float y = buffer.getFloat(posIndex + 4);
				float z = buffer.getFloat(posIndex + 8);
				this.putInt(0, ExtendedDataHelper.computeMidBlock(x, y, z, currentLocalPosX, currentLocalPosY, currentLocalPosZ));
				this.nextElement();
			}
		}

		vertexCount++;

		if (mode == VertexFormat.Mode.QUADS && vertexCount == 4 || mode == VertexFormat.Mode.TRIANGLES && vertexCount == 3) {
			if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
				VertexPathStats.add(vertexCount == 4 ? VertexPathStats.POLY_QUAD : VertexPathStats.POLY_TRI);
			}
			fillExtendedData(vertexCount);
		}
	}

	/**
	 * Item 16 (after Emberlens's ExtendedVertexLayout): writes every attribute Iris adds to a vertex with direct buffer
	 * stores at offsets computed once per format, instead of one putShort/putFloat/putInt call per element. The
	 * nextElement() calls stay, the same number as the old path: Embeddium replaces nextElement and keeps its own copy of
	 * the current element, so the element state may only move through it. Declines (the old path runs) unless the builder
	 * holds exactly the Iris format of its layout and stands on the element the old path expects.
	 */
	@Unique
	private boolean iris$finishAttributesDirect() {
		ExtendedVertexLayout layout = iris$layout;
		if (layout == null || !layout.valid || format != layout.format || elementIndex != layout.pendingElement) {
			if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
				VertexPathStats.add(VertexPathStats.FAST16_DECLINED);
			}
			return false;
		}
		ByteBuffer buffer = this.buffer;
		int start = this.nextElementByte - layout.pendingOffset;
		if (layout.kind == ExtendedVertexLayout.KIND_TEXT) {
			buffer.putInt(start + layout.normalOffset, 0);
		}
		int ids = start + layout.idOffset;
		if (layout.kind == ExtendedVertexLayout.KIND_TERRAIN) {
			buffer.putShort(ids, currentBlock);
			buffer.putShort(ids + 2, currentRenderType);
		} else {
			CapturedRenderingState state = CapturedRenderingState.INSTANCE;
			buffer.putShort(ids, (short) state.getCurrentRenderedEntity());
			buffer.putShort(ids + 2, (short) state.getCurrentRenderedBlockEntity());
			buffer.putShort(ids + 4, (short) state.getCurrentRenderedItem());
		}
		buffer.putFloat(start + layout.midTextureOffset, 0);
		buffer.putFloat(start + layout.midTextureOffset + 4, 0);
		buffer.putInt(start + layout.tangentOffset, 0);
		if (layout.midBlockOffset >= 0) {
			buffer.putInt(start + layout.midBlockOffset, ExtendedDataHelper.computeMidBlock(buffer.getFloat(start), buffer.getFloat(start + 4),
				buffer.getFloat(start + 8), currentLocalPosX, currentLocalPosY, currentLocalPosZ));
		}
		for (int calls = layout.remainingCalls; calls > 0; calls--) {
			this.nextElement();
		}
		if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
			VertexPathStats.add(VertexPathStats.FAST16);
		}
		return true;
	}

	@Unique
	private void fillExtendedData(int vertexAmount) {
		vertexCount = 0;

		int stride = format.getVertexSize();

		// Item 18 (Experimental page > Raw polygon reads): same values, read straight from memory. Only for exactly the
		// Iris format of this builder's layout, whose position and UV0 sit at 0 and 16.
		ExtendedVertexLayout layout = iris$layout;
		if ((iris$effectivePathMask() & ExtendedVertexLayout.PATH_RAW_POLYGON_READS) != 0 && layout != null && layout.valid
			&& layout.polygonReadsOk && format == layout.format && stride == layout.vertexSize) {
			polygon.setupRaw(buffer, nextElementByte, stride, vertexAmount);
			if (VertexPathStats.ENABLED && !VertexSelfCheck.replaying) {
				VertexPathStats.add(VertexPathStats.FAST18);
			}
		} else {
			polygon.setup(buffer, nextElementByte, stride, vertexAmount);
		}

		float midU = 0;
		float midV = 0;

		for (int vertex = 0; vertex < vertexAmount; vertex++) {
			midU += polygon.u(vertex);
			midV += polygon.v(vertex);
		}

		midU /= vertexAmount;
		midV /= vertexAmount;

		int midUOffset;
		int midVOffset;
		int normalOffset;
		int tangentOffset;
		if (iris$isTerrain) {
			midUOffset = 16;
			midVOffset = 12;
			normalOffset = 24;
			tangentOffset = 8;
		} else {
			midUOffset = 14;
			midVOffset = 10;
			normalOffset = 24;
			tangentOffset = 6;
		}

		if (vertexAmount == 3) {
			// NormalHelper.computeFaceNormalTri(normal, polygon);	// Removed to enable smooth shaded triangles. Mods rendering triangles with bad normals need to recalculate their normals manually or otherwise shading might be inconsistent.

			for (int vertex = 0; vertex < vertexAmount; vertex++) {
				int packedNormal = buffer.getInt(nextElementByte - normalOffset - stride * vertex); // retrieve per-vertex normal

				int tangent = NormalHelper.computeTangentSmooth(NormI8.unpackX(packedNormal), NormI8.unpackY(packedNormal), NormI8.unpackZ(packedNormal), polygon);

				buffer.putFloat(nextElementByte - midUOffset - stride * vertex, midU);
				buffer.putFloat(nextElementByte - midVOffset - stride * vertex, midV);
				buffer.putInt(nextElementByte - tangentOffset - stride * vertex, tangent);
			}
		} else {
			NormalHelper.computeFaceNormal(normal, polygon);
			int packedNormal = NormI8.pack(normal.x, normal.y, normal.z, 0.0f);
			int tangent = NormalHelper.computeTangent(normal.x, normal.y, normal.z, polygon);

			for (int vertex = 0; vertex < vertexAmount; vertex++) {
				buffer.putFloat(nextElementByte - midUOffset - stride * vertex, midU);
				buffer.putFloat(nextElementByte - midVOffset - stride * vertex, midV);
				buffer.putInt(nextElementByte - normalOffset - stride * vertex, packedNormal);
				buffer.putInt(nextElementByte - tangentOffset - stride * vertex, tangent);
			}
		}

		if (iris$recorder != null) {
			iris$recorder.polygonDone(buffer, nextElementByte, stride, vertexAmount, iris$effectivePathMask());
		}
	}

	@Override
	public void iris$setPathMask(int mask) {
		this.iris$pathMask = mask;
	}

	@Override
	public ByteBuffer iris$buffer() {
		return this.buffer;
	}

	@Override
	public int iris$nextElementByte() {
		return this.nextElementByte;
	}

	@Override
	public int iris$elementIndex() {
		return this.elementIndex;
	}

	@Override
	public VertexFormatElement iris$currentElement() {
		return this.currentElement;
	}

	@Override
	public int iris$vertices() {
		return this.vertices;
	}

	@Override
	public int iris$polygonVertexCount() {
		return this.vertexCount;
	}

	@Override
	public boolean iris$extending() {
		return this.extending;
	}

	@Override
	public boolean iris$injectsNormalAndUV1() {
		return this.injectNormalAndUV1;
	}

	@Override
	public int iris$vertexPathKind() {
		if (!extending) {
			return VertexPathStats.KIND_NONE;
		}
		return iris$isTerrain ? VertexPathStats.KIND_TERRAIN : injectNormalAndUV1 ? VertexPathStats.KIND_TEXT : VertexPathStats.KIND_ENTITY;
	}

	@Override
	public void beginBlock(short block, short renderType, int localPosX, int localPosY, int localPosZ) {
		this.currentBlock = block;
		this.currentRenderType = renderType;
		this.currentLocalPosX = localPosX;
		this.currentLocalPosY = localPosY;
		this.currentLocalPosZ = localPosZ;
	}

	@Override
	public void endBlock() {
		this.currentBlock = -1;
		this.currentRenderType = -1;
		this.currentLocalPosX = 0;
		this.currentLocalPosY = 0;
		this.currentLocalPosZ = 0;
	}

	@Unique
	private void putInt(int i, int value) {
		this.buffer.putInt(this.nextElementByte + i, value);
	}
}
