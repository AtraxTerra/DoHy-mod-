#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec3 worldPosition;

out vec4 fragColor;

// Le shader "crystal/glow" du jar Yggdrasil : une large veine et une fine, qui montent le long du
// cristal en biais ; la couleur de la lumiere s'ajoute a la texture, avec un peu de la texture
// elle-meme. Une force nulle laisse la texture telle quelle (les liserets).
void main() {
    vec4 albedo = texture(Sampler0, texCoord0);
    if (albedo.a < 0.1) {
        discard;
    }
    // GameTime fait le tour d'un jour de jeu (24 000 ticks, 1 200 secondes).
    float time = GameTime * 1200.0;
    float phase = worldPosition.y * 1.1 + (worldPosition.x + worldPosition.z) * 0.7 - time * 1.8;
    float band = pow(0.5 + 0.5 * sin(phase), 8.0);
    float fine = pow(0.5 + 0.5 * sin(phase * 2.7 + 1.3), 14.0);
    float power = vertexColor.a * 2.0;
    float light = (0.1 + 0.55 * band + 0.3 * fine) * power;
    vec3 color = albedo.rgb + (albedo.rgb * 0.45 + vertexColor.rgb * 0.75) * clamp(light, 0.0, 1.0);
    fragColor = apply_fog(vec4(color * ColorModulator.rgb, 1.0), sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
