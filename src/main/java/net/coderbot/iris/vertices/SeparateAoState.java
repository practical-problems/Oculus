package net.coderbot.iris.vertices;

/**
 * Implemented by BufferBuilder through {@code MixinBufferBuilder_SeparateAo}: whether that mixin is about to replace the
 * alpha argument of the next vertex(14 args) calls (putBulkData with separate AO). Item 17's whole-vertex writer declines
 * then, so it never depends on the order in which the two mixins' hooks on vertex(14 args) run.
 */
public interface SeparateAoState {
	boolean iris$separateAoPending();
}
