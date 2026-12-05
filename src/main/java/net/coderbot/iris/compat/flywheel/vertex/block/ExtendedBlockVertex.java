// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.vertex.block;

import com.jozufozu.flywheel.core.layout.BufferLayout;
import com.jozufozu.flywheel.core.layout.CommonItems;
import com.jozufozu.flywheel.core.vertex.BlockVertex;
import com.jozufozu.flywheel.core.vertex.BlockVertexListUnsafe;
import com.jozufozu.flywheel.core.vertex.BlockWriterUnsafe;
import org.jetbrains.annotations.NotNull;
import net.coderbot.iris.compat.flywheel.IrisFlw;
import net.coderbot.iris.compat.flywheel.vertex.ExtendedLayoutItems;
import net.coderbot.iris.compat.flywheel.vertex.IrisBlockVertexListUnsafe;
import net.coderbot.iris.vertices.IrisVertexFormats;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;

/**
 * A vertex format for the extended vertex format. It will replace the block vertex format used by Flywheel.
 */
public class ExtendedBlockVertex extends BlockVertex {
    public static final BufferLayout FORMAT = BufferLayout.builder()
            .addItems(CommonItems.VEC3,
                    CommonItems.RGBA,
                    CommonItems.UV,
                    CommonItems.LIGHT_SHORT,
                    CommonItems.NORMAL,
                    CommonItems.PADDING_BYTE)
            .build();


    // Same as IrisVertexFormats.TERRAIN
    public static final BufferLayout IRIS_FORMAT = BufferLayout.builder()
            .addItems(CommonItems.VEC3,         //POSITION  3xFLOAT = 12
                    CommonItems.RGBA,           //COLOR     4xBYTE  = 4
                    CommonItems.UV,             //UV        2xFLOAT = 8
                    CommonItems.LIGHT_SHORT,    //UV2 - LIGHT_SHORT 2xSHORT = 4
                    CommonItems.NORMAL,         //NORMAL    3xBYTE  = 3
                    CommonItems.PADDING_BYTE,   //PADDING   1xBYTE  = 1     ^^^DEFAULT-VERTEX-FORMAT 32 BYTES
                    CommonItems.LIGHT_SHORT,    //ENTITY_ELEMENT
                    CommonItems.VEC4,           //MID_TEXTURE_ELEMENT 4xFLOAT = 16
                    CommonItems.RGBA,            //TANGENT_ELEMENT   4xBYTE  = 4
                    CommonItems.RGB,            //MID_BLOCK_ELEMENT  3xBYTE  = 3
                    CommonItems.PADDING_BYTE    //PADDING_SHORT 1xBYTE  = 1
                    // Total: 52
            )
            .build();

    public static final BufferLayout EXTEND_FORMAT = BufferLayout.builder()
            .addItems(CommonItems.VEC3,         //POSITION  3xFLOAT = 12
                    CommonItems.RGBA,           //COLOR     4xBYTE  = 4
                    CommonItems.UV,             //UV        2xFLOAT = 8
                    CommonItems.LIGHT_SHORT,    //UV2 - LIGHT_SHORT 2xSHORT = 4
                    CommonItems.NORMAL,         //NORMAL    3xBYTE  = 3
                    CommonItems.PADDING_BYTE,   //PADDING   1xBYTE  = 1     ^^^DEFAULT-VERTEX-FORMAT 32 BYTES
                    CommonItems.VEC4,           //EXTEND_DATA 4xFLOAT = 16  xy:midTexCoord, z:tangent w:midBlock
                    ExtendedLayoutItems.SHORT2  //MC_ENTITY 2xSHORT = 4
                    // Total: 52
            )
            .build();


    @Override
    public @NotNull BufferLayout getLayout() {
        if (IrisFlw.isUsingExtendedVertexFormat()) {
            return EXTEND_FORMAT;
        }
        return super.getLayout();
    }

    @Override
    public @NotNull BlockWriterUnsafe createWriter(@NotNull ByteBuffer buffer) {
        if (IrisFlw.isUsingExtendedVertexFormat()) {
            // When using the extended vertex format, we need to use our custom writer.
            // This writer will write the extended vertex data to the buffer.
            return new ExtendedBlockWriterUnsafe(this, buffer);
        }
        return super.createWriter(buffer);
    }

    @Override
    public @NotNull BlockVertexListUnsafe createReader(@NotNull ByteBuffer buffer, int vertexCount) {
        // Spectacles: reader chosen from the data, not the live shader state (see holdsIrisData).
        if (holdsIrisData()) {
            // This is used to read the extended vertex format used by Iris.
            return new IrisBlockVertexListUnsafe(buffer, vertexCount);
        }
        return super.createReader(buffer, vertexCount);
    }

    public BlockVertexListUnsafe.@NotNull Shaded createReader(ByteBuffer buffer, int vertexCount, int unshadedStartVertex) {
        // Spectacles: reader chosen from the data, not the live shader state (see holdsIrisData).
        if (holdsIrisData()) {
            // This is used to read the extended vertex format used by Iris.
            return new IrisBlockVertexListUnsafe.Shaded(buffer, vertexCount, unshadedStartVertex);
        }
        return super.createReader(buffer, vertexCount, unshadedStartVertex);
    }

    // Spectacles safety net for the shader-toggle crash: model data built in one format and read in the other made the
    // 52-byte Iris reader run past the end of 32-byte data. BlockModel's constructor checks drawState.format(), the real
    // VertexFormat of its data, right before it creates the reader; MixinBlockModel records that format here and the
    // reader is chosen from it (TERRAIN = Iris data, BLOCK = plain). Readers created anywhere else keep the live state.
    // A mismatch with the live state then draws that model without the extra Iris data (or ignores it) instead of crashing.
    private static final ThreadLocal<VertexFormat> MODEL_FORMAT = new ThreadLocal<>();
    private static boolean warnedMismatch;

    /** Called by MixinBlockModel with the format the model's data was built in (BLOCK or TERRAIN only). */
    public static void setModelFormat(VertexFormat format) {
        MODEL_FORMAT.set(format);
    }

    private static boolean holdsIrisData() {
        boolean live = IrisFlw.isUsingExtendedVertexFormat();
        VertexFormat built = MODEL_FORMAT.get();
        if (built == null) {
            return live;
        }
        MODEL_FORMAT.remove();
        boolean iris = built == IrisVertexFormats.TERRAIN;
        if (iris != live && !warnedMismatch) {
            warnedMismatch = true;
            IrisFlw.LOGGER.warn("Flywheel compat: a block model was built " + (iris ? "with" : "without")
                    + " the shader vertex format but is used with shaders " + (live ? "on" : "off")
                    + "; reading it in the format it was built in (logged once).");
        }
        return iris;
    }

    @Override
    public @NotNull String getShaderHeader() {
        if (IrisFlw.isUsingExtendedVertexFormat()) {
            return """
                    layout (location = 0) in vec3 _flw_v_pos;
                    layout (location = 1) in vec4 _flw_v_color;
                    layout (location = 2) in vec2 _flw_v_texCoords;
                    layout (location = 3) in vec2 _flw_v_light;
                    layout (location = 4) in vec3 _flw_v_normal;
                    layout (location = 5) in vec4 _flw_v_packed_extended;  // x:midTexCoord, z:tangent, w:midBlock
                    layout (location = 6) in vec4 _flw_v_mc_Entity;        // x:entityId or blockId, y:render type

                    Vertex FLWCreateVertex() {
                    	Vertex v;
                    	v.pos = _flw_v_pos;
                    	v.color = _flw_v_color;
                    	v.texCoords = _flw_v_texCoords;
                    	v.light = _flw_v_light;
                    	v.normal = _flw_v_normal;
                    	return v;
                    }
                    """;
        }
        return super.getShaderHeader();
    }
}
