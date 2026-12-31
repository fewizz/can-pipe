// Copy-pasted from vanilla terrain vertex shader

#include minecraft:terrainglobals.glsl

struct VertexData {
    vec3 position;
    vec4 color;
    vec2 UV0;
    vec2 UV2;
    float canpipe_ao;
    vec3 canpipe_normal;
    vec4 canpipe_tangent;
    int canpipe_materialIndexAndFlags;
    int canpipe_spriteIndex;
};

vec3 unpackPosition(int packed) {
    return vec3((packed & 0xFF) - 7, ((packed >> 8) & 0xFF) - 7, ((packed >> 16) & 0xFF) - 7) / 15.0f;
}

vec4 unpackUnorm(uint packed) {
    return vec4((packed & 0xFFu), ((packed >> 8u) & 0xFFu), ((packed >> 16u) & 0xFFu), ((packed >> 24u) & 0xFFu)) / 255.0f;
}

VertexData decodeVertex(usamplerBuffer vertexBuffer, ivec2 vertexBufferOffsets, int vertexID) {
    int faceID = vertexID >> 2; // gl_VertexIndex / 4
    int cornerID = vertexID & 3; // gl_VertexIndex % 4

    int startOffset = vertexBufferOffsets.x + faceID * PER_FACE_INCREMENT;

    uvec4 packedData1 = texelFetch(vertexBuffer, startOffset);
    uvec4 packedData2 = texelFetch(vertexBuffer, startOffset + 1);

    int posPacked = int(packedData1.x);
    uint colorPacked = packedData1.y;
    int bakedQuadIndex = int(packedData2.y);

    uint brightnessPacked = packedData1.z;
    uint brightnessShiftVal = 8u * uint(cornerID);
    uint brightnessUint = (brightnessPacked >> brightnessShiftVal) & 0xFFu;
    float brightness = brightnessUint / 255.0;

    int lightCoordIndex = startOffset + 3 + (cornerID >> 1);
    uint lightCoord01 = packedData1.w;
    uint lightCoord23 = packedData2.r;
    uint lightCoordUint = ((cornerID >> 1) == 1) ? lightCoord23 : lightCoord01;

    uint shiftVal = 16u * (uint(cornerID) & 1u);
    lightCoordUint = (lightCoordUint >> shiftVal) & 0xFFFFu;
    vec2 UV2 = unpackUnorm(lightCoordUint).xy;

    int bakedQuadBufferIndex = vertexBufferOffsets.y + (bakedQuadIndex * PER_BAKED_FACE_INCREMENT) + cornerID * PER_BAKED_FACE_VERTEX_INCREMENT;

    uvec4 packedVertexData1 = texelFetch(vertexBuffer, bakedQuadBufferIndex);
    uvec4 packedVertexData2 = texelFetch(vertexBuffer, bakedQuadBufferIndex + 1);

    vec4 bakedPackedData1 = uintBitsToFloat(packedVertexData1);
    float uv0V = uintBitsToFloat(packedVertexData2.x);

    vec3 position = unpackPosition(posPacked) + vec3(bakedPackedData1.x, bakedPackedData1.y, bakedPackedData1.z);
    vec4 unpackedColor = unpackUnorm(colorPacked);

    // NeoForge:
    // https://github.com/neoforged/NeoForge/pull/3748/changes/2a1d9abc737157dcc0ff1611daec0445e8a338f4
    // https://github.com/neoforged/NeoForge/blob/2833c1f3de3470aa1c658c4a464b90314c9ad7bd/src/main/resources/assets/minecraft/shaders/core/terrain.vsh
    // and Fabric:
    // https://github.com/FabricMC/fabric-api/pull/5723/changes#diff-e062403cfd955093e8305fa87d8cd53d5fd1aa40af25db4b07b8a2ba59c75df3R85
    #if defined C_EXTENDED_TERRAIN_VERTEX_COLORS
        vec4 color = vec4(unpackedColor.yzw, unpackedColor.x) * unpackUnorm(packedVertexData2.y);
    #else
        vec4 color = vec4(unpackedColor.yzw, 1.0f);
    #endif

    vec2 UV0 = vec2(bakedPackedData1.w, uv0V);

    vec3 normal = vec3((packedVertexData2.z & 0xFFu), ((packedVertexData2.z >> 8u) & 0xFFu), ((packedVertexData2.z >> 16u) & 0xFFu));
    normal *= 1.0/127.5;
    normal -= 1.0;

    vec4 tangent = vec4((packedVertexData2.w & 0xFFu), ((packedVertexData2.w >> 8u) & 0xFFu), ((packedVertexData2.w >> 16u) & 0xFFu), ((packedVertexData2.w >> 24u) & 0xFFu));
    tangent *= 1.0/127.5;
    tangent -= 1.0;

    return VertexData(
        position, color, UV0, UV2,
        brightness,
        normal, tangent,
        int(packedData2.z), int(packedData2.w)
    );
}