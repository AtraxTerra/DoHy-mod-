#version 330

// Les cristaux du Grand cristal d'arcanium : des veines de lumiere qui les parcourent (le shader
// "crystal/glow" du jar Yggdrasil). Le sommet porte la couleur de la lumiere et sa force (l'alpha,
// la moitie de la force : elle va jusqu'a 1,6). Les veines suivent la position dans le monde,
// comme dans le jar ; la camera est a l'origine des sommets.
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:globals.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec3 worldPosition;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color;
    texCoord0 = UV0;
    // La camera est a CameraBlockPos - CameraOffset (voir terrain.vsh).
    worldPosition = Position + vec3(CameraBlockPos) - CameraOffset;
}
