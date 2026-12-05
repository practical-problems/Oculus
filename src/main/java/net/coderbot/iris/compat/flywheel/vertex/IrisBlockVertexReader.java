// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.vertex;

public interface IrisBlockVertexReader {
    short getEntityX(int index);

    short getEntityY(int index);

    float getMidTexU(int index);
    float getMidTexV(int index);

    int getTangent(int index);
    int getMidBlock(int index);
    int copyTo(long dst, int index);
}
