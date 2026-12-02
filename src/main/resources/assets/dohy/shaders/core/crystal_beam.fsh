#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

float noise(vec2 point) {
    vec2 cell = floor(point);
    vec2 part = fract(point);
    part = part * part * (3.0 - 2.0 * part);
    float a = fract(sin(dot(cell, vec2(127.1, 311.7))) * 43758.5453);
    float b = fract(sin(dot(cell + vec2(1.0, 0.0), vec2(127.1, 311.7))) * 43758.5453);
    float c = fract(sin(dot(cell + vec2(0.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    float d = fract(sin(dot(cell + vec2(1.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    return mix(mix(a, b, part.x), mix(c, d, part.x), part.y);
}

// Le shader "crystal/beam" du jar Yggdrasil : un coeur blanc, un halo de la couleur du sommet
// parcouru d'un courant qui monte, qui s'evase au pied et s'eteint vers le haut. La force est
// l'alpha du sommet (la moitie de la force). Le brouillard eteint le faisceau au lieu de le teinter.
void main() {
    float time = GameTime * 1200.0;
    float x = texCoord0.x;
    float y = texCoord0.y;
    float width = mix(0.55, 0.22, y);
    float across = x / width;
    float flow = noise(vec2(x * 7.0, y * 16.0 - time * 2.6)) * 0.6
            + noise(vec2(x * 15.0 + 3.0, y * 34.0 - time * 4.2)) * 0.4;
    float glow = exp(-across * across * 2.2);
    float core = exp(-across * across * 26.0);
    float envelope = smoothstep(0.0, 0.1, y) * pow(1.0 - y, 1.8);
    float light = (glow * (0.25 + 0.55 * flow) + core * 1.3) * envelope * vertexColor.a * 2.0;
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart,
            FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;
    vec3 color = mix(vertexColor.rgb, vec3(1.0), clamp(core * 0.8, 0.0, 1.0));
    fragColor = vec4(color * ColorModulator.rgb, clamp(light, 0.0, 1.0) * (1.0 - fog));
}
