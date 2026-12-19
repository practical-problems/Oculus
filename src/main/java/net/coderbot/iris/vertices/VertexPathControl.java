package net.coderbot.iris.vertices;

import com.mojang.blaze3d.vertex.VertexFormatElement;

import java.nio.ByteBuffer;

/**
 * Developer access to a BufferBuilder's vertex-writing state (implemented by {@code MixinBufferBuilder}), used by
 * {@link VertexSelfCheck} to drive its scratch builders and compare their state. Not for rendering code.
 */
public interface VertexPathControl extends VertexPathSource {
	/** -1 = follow the Experimental page (ExperimentalConfig.vertexPathMask); otherwise a fixed ExtendedVertexLayout.PATH_* mask. */
	void iris$setPathMask(int mask);

	ByteBuffer iris$buffer();

	int iris$nextElementByte();

	int iris$elementIndex();

	VertexFormatElement iris$currentElement();

	/** BufferBuilder's own vertex count. */
	int iris$vertices();

	/** Iris's vertex counter within the current polygon. */
	int iris$polygonVertexCount();

	boolean iris$extending();

	boolean iris$injectsNormalAndUV1();
}
