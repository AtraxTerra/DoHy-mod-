#version 330

// Helios motion blur (Helios 9.31, motionblur.fsh): the new frame is blended into the previous one.
// Accumulation and aggressive: each pixel moves toward the new frame by a share of the gap, at
// least one step. Phosphor: bright pixels fade slowly, the new frame is kept where brighter.

uniform sampler2D CurrentSampler;
uniform sampler2D PreviousSampler;

layout(std140) uniform HeliosMotionBlur {
    vec4 Blur;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 now = texture(CurrentSampler, texCoord).rgb;
    vec3 last = texture(PreviousSampler, texCoord).rgb;
    float blend = Blur.x;
    if (Blur.z > 0.5) {
        vec3 trail = last - max(last * (1.0 - blend), vec3(Blur.y));
        fragColor = vec4(max(now, trail), 1.0);
    } else {
        vec3 difference = now - last;
        vec3 move = min(abs(difference), max(abs(difference) * (1.0 - blend), vec3(Blur.y)));
        fragColor = vec4(last + sign(difference) * move, 1.0);
    }
}
