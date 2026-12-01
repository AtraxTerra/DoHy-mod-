#version 330

// The world effects of the Fallendor caves, after the V13 jar (MinerWorldPostRenderer, world.fsh):
// the scan that reveals a stratum on arrival, the washed-out view of a cave death and its red
// marker, and the flash and shock wave of a collapsing end wall.

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform FallendorWorld {
    mat4 InvProjView;
    vec4 Tint;
    vec4 BurstColor;
    vec4 Death;
    vec4 Marker;
    vec4 Scan;
    vec4 Effects;
    vec4 Texel;
};

in vec2 texCoord;

out vec4 fragColor;

const vec3 DEATH_TINT = vec3(0.69, 0.12, 0.19);
const vec3 PILLAR = vec3(1.0, 0.25, 0.18);
const vec3 RINGS = vec3(1.0, 0.3, 0.22);

float ndcDepth(float depth) {
    return Scan.w > 0.5 ? depth * 2.0 - 1.0 : depth;
}

// The depth buffer is cleared to 0: nothing was drawn there, the sky.
bool isSky(float depth) {
    return depth <= 0.0000001;
}

vec3 relativeAt(vec2 uv, float depth) {
    vec4 point = InvProjView * vec4(uv * 2.0 - 1.0, ndcDepth(depth), 1.0);
    return point.xyz / point.w;
}

float distanceAt(vec2 uv) {
    float depth = texture(DepthSampler, uv).r;
    if (isSky(depth)) {
        return Scan.z;
    }
    return length(relativeAt(uv, depth));
}

float edge(vec2 uv, float center) {
    float north = distanceAt(uv + vec2(0.0, Texel.y));
    float south = distanceAt(uv - vec2(0.0, Texel.y));
    float east = distanceAt(uv + vec2(Texel.x, 0.0));
    float west = distanceAt(uv - vec2(Texel.x, 0.0));
    float laplace = abs(north + south + east + west - 4.0 * center);
    return clamp(laplace * 6.0 / max(center, 1.0), 0.0, 1.0);
}

// The death marker of the V13: a red pillar of light rising from where the player fell, and two
// diamonds that widen and turn on the ground around it. Seen through the scene depth.
vec3 marker(vec2 uv, float scene) {
    float time = Marker.x;
    float appear = Marker.y;
    vec3 direction = normalize(relativeAt(uv, 0.5));
    vec3 origin = -Death.xyz;
    vec3 light = vec3(0.0);

    float radius = 0.18 + 0.04 * sin(time * 3.0);
    float height = 9.0 * appear;
    float a = dot(direction.xz, direction.xz);
    if (a > 0.0000001 && height > 0.0) {
        float b = 2.0 * dot(origin.xz, direction.xz);
        float c = dot(origin.xz, origin.xz) - radius * radius;
        float disc = b * b - 4.0 * a * c;
        if (disc > 0.0) {
            float root = sqrt(disc);
            for (int side = 0; side < 2; side++) {
                float s = (-b + (side == 0 ? -root : root)) / (2.0 * a);
                if (s > 0.0 && s < scene) {
                    float y = origin.y + direction.y * s - 0.02;
                    if (y >= 0.0 && y <= height) {
                        light += PILLAR * 0.55 * appear * (1.0 - y / height);
                    }
                }
            }
        }
    }

    if (abs(direction.y) > 0.000001) {
        float s = (0.02 - origin.y) / direction.y;
        if (s > 0.0 && s < scene) {
            vec3 hit = origin + direction * s;
            float turn = -radians(time * 40.0);
            vec2 local = vec2(hit.x * cos(turn) - hit.z * sin(turn), hit.x * sin(turn) + hit.z * cos(turn));
            float l1 = abs(local.x) + abs(local.y);
            float width = max(fwidth(l1) * 1.5, 0.001);
            for (int ring = 0; ring < 2; ring++) {
                float k = fract(time * 0.6 + float(ring) * 0.5);
                float size = (0.5 + k * 1.6) * appear;
                float line = 1.0 - smoothstep(0.0, width, abs(l1 - size));
                light += RINGS * (1.0 - k) * 0.8 * line;
            }
        }
    }
    return light;
}

void main() {
    float time = Effects.z;
    float aspect = Effects.w;
    float depthHere = texture(DepthSampler, texCoord).r;
    float dist = isSky(depthHere) ? Scan.z : length(relativeAt(texCoord, depthHere));

    vec2 uv = texCoord;
    vec2 chroma = vec2(0.0);
    float wave = Effects.y;
    if (wave >= 0.0) {
        vec2 offset = (uv - 0.5) * vec2(aspect, 1.0);
        float radius = length(offset);
        float ring = exp(-pow((radius - wave) / 0.09, 2.0)) * (1.0 - clamp(wave / 1.4, 0.0, 1.0));
        vec2 push = normalize(offset + vec2(0.0001)) / vec2(aspect, 1.0);
        uv -= push * ring * 0.045;
        chroma = push * (ring * 0.012 + 0.006 * (1.0 - clamp(wave / 0.6, 0.0, 1.0)));
    }
    vec3 color = texture(SceneSampler, uv).rgb;
    if (wave >= 0.0) {
        color = vec3(texture(SceneSampler, uv + chroma).r, color.g, texture(SceneSampler, uv - chroma).b);
    }

    float scan = Scan.x;
    if (scan > 0.0) {
        float lines = edge(texCoord, dist);
        float radius = Scan.y;
        float delta = dist - radius;
        float ring = exp(-pow(delta / 1.6, 2.0));
        float ahead = smoothstep(-0.5, 1.5, delta);
        float trail = clamp(1.0 - (radius - dist) / 14.0, 0.0, 1.0) * (1.0 - ahead);
        float grid = 0.5 + 0.5 * sin(dist * 3.14159 * 1.6 - time * 6.0);
        vec3 hidden = color * 0.03 + Tint.rgb * lines * 0.35 * smoothstep(radius + 48.0, radius, dist);
        vec3 revealed = color + Tint.rgb * (lines * 0.6 + grid * 0.05) * trail;
        vec3 scanned = mix(revealed, hidden, ahead) + Tint.rgb * ring * (0.45 + 0.35 * lines);
        color = mix(color, scanned, scan);
    }

    float death = Death.w;
    if (death > 0.0) {
        float gray = dot(color, vec3(0.299, 0.587, 0.114));
        vec3 washed = gray * vec3(0.55, 0.62, 0.85) * 0.8;
        float vignette = smoothstep(0.3, 1.05, length((texCoord - 0.5) * vec2(aspect, 1.0)));
        float pulse = 0.5 + 0.5 * sin(time * 1.8);
        color = mix(color, washed, death * 0.85);
        color = mix(color, DEATH_TINT, vignette * (0.7 + 0.1 * pulse) * death);
    }

    if (Marker.x >= 0.0) {
        color += marker(texCoord, dist);
    }

    float burst = Effects.x;
    if (burst > 0.0) {
        float radius = length((texCoord - 0.5) * vec2(aspect, 1.0));
        float core = exp(-radius * radius * 4.0);
        color += BurstColor.rgb * burst * (0.12 + 0.45 * core);
        color = mix(color, vec3(1.0), burst * burst * 0.12 * core);
    }

    fragColor = vec4(color, 1.0);
}
