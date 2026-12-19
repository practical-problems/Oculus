package net.coderbot.iris.vertices;

/**
 * Implemented by BufferBuilder (through {@code MixinBufferBuilder}): which Iris-extended format the builder is writing,
 * for {@link VertexPathStats}. Read-only; never changes how vertices are written.
 */
public interface VertexPathSource {
	/** One of {@link VertexPathStats#KIND_NONE}, {@code KIND_TERRAIN}, {@code KIND_ENTITY}, {@code KIND_TEXT}. */
	int iris$vertexPathKind();
}
