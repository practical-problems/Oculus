package net.coderbot.iris.vertices;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

public class BufferBuilderPolygonView implements QuadView {
	private ByteBuffer buffer;
	private int writePointer;
	private int stride = 48;
	private int vertexAmount;

	// Item 18 (raw polygon reads, after Emberlens): reads go straight to memory at base + stride * index + offset.
	private boolean raw;
	private long base;
	// Vertex self-check on (render thread only): every raw read is bounds-checked and compared with the ByteBuffer read.
	private boolean checked;

	public void setup(ByteBuffer buffer, int writePointer, int stride, int vertexAmount) {
		this.buffer = buffer;
		this.writePointer = writePointer;
		this.stride = stride;
		this.vertexAmount = vertexAmount;
		this.raw = false;
	}

	/**
	 * Item 18: like {@link #setup}, then x/y/z/u/v are read with raw memory loads. The caller guarantees that the format
	 * has the position (3 floats) at 0 and UV0 (2 floats) at 16 (ExtendedVertexLayout.polygonReadsOk) and that the
	 * polygon's vertices end at {@code writePointer} inside the buffer.
	 */
	public void setupRaw(ByteBuffer buffer, int writePointer, int stride, int vertexAmount) {
		setup(buffer, writePointer, stride, vertexAmount);
		this.base = MemoryUtil.memAddress(buffer, 0) + writePointer - (long) stride * vertexAmount;
		this.checked = VertexSelfCheck.active && RenderSystem.isOnRenderThread();
		this.raw = true;
	}

	@Override
	public float x(int index) {
		if (raw) {
			return rawFloat(index, 0);
		}
		return buffer.getFloat(writePointer - stride * (vertexAmount - index));
	}

	@Override
	public float y(int index) {
		if (raw) {
			return rawFloat(index, 4);
		}
		return buffer.getFloat(writePointer + 4 - stride * (vertexAmount - index));
	}

	@Override
	public float z(int index) {
		if (raw) {
			return rawFloat(index, 8);
		}
		return buffer.getFloat(writePointer + 8 - stride * (vertexAmount - index));
	}

	@Override
	public float u(int index) {
		if (raw) {
			return rawFloat(index, 16);
		}
		return buffer.getFloat(writePointer + 16 - stride * (vertexAmount - index));
	}

	@Override
	public float v(int index) {
		if (raw) {
			return rawFloat(index, 20);
		}
		return buffer.getFloat(writePointer + 20 - stride * (vertexAmount - index));
	}

	private float rawFloat(int index, int offset) {
		if (checked) {
			return checkedFloat(index, offset);
		}
		return MemoryUtil.memGetFloat(base + (long) stride * index + offset);
	}

	/**
	 * Self-check mode: the read must lie inside this polygon's vertices and the buffer, and match the ByteBuffer read.
	 * The polygon bounds come from the old path's own indexing (writePointer, stride, vertexAmount), not from {@code base}.
	 */
	private float checkedFloat(int index, int offset) {
		long address = base + (long) stride * index + offset;
		long bufferStart = MemoryUtil.memAddress(buffer, 0);
		long bufferEnd = bufferStart + buffer.capacity();
		long polygonStart = bufferStart + writePointer - (long) stride * vertexAmount;
		long polygonEnd = bufferStart + writePointer;
		if (index < 0 || index >= vertexAmount || offset < 0 || offset + 4 > stride || address < polygonStart || address + 4 > polygonEnd
			|| address < bufferStart || address + 4 > bufferEnd) {
			VertexSelfCheck.rawReadOutOfBounds("vertex " + index + " offset " + offset + " (stride " + stride + ", " + vertexAmount
				+ " vertices): address " + (address - bufferStart) + " outside polygon [" + (polygonStart - bufferStart) + ", "
				+ (polygonEnd - bufferStart) + ") or buffer [0, " + buffer.capacity() + ")");
			int fallback = writePointer + offset - stride * (vertexAmount - index);
			return fallback >= 0 && fallback + 4 <= buffer.capacity() ? buffer.getFloat(fallback) : 0.0F;
		}
		float value = MemoryUtil.memGetFloat(address);
		float expected = buffer.getFloat(writePointer + offset - stride * (vertexAmount - index));
		if (Float.floatToRawIntBits(value) != Float.floatToRawIntBits(expected)) {
			VertexSelfCheck.rawReadOutOfBounds("vertex " + index + " offset " + offset + ": raw read " + value + " but ByteBuffer read " + expected);
		}
		VertexSelfCheck.countRawReads(1);
		return value;
	}
}
