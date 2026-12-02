#version 330

// The world effects of the Fallendor caves, after the V13 jar (MinerWorldPostRenderer, world.fsh):
// the scan that reveals a stratum on arrival, the washed-out view of a cave death and its red
// marker, the flash and shock wave of a collapsing end wall, and the ambience of each stratum
// (light shafts, heat haze, water caustics, bloom, grade, vignette, mist and the danger edge).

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
    vec4 Ambience;
    vec4 Ambience2;
    vec4 Weather;
    vec4 GradeTint;
    vec4 RaysColor;
    vec4 EdgeColor;
    vec4 CausticsColor;
    vec4 MistColor;
    vec4 Camera;
    vec4 Shaft[6];
    vec4 ShaftY[6];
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

// A point of the scene seen from the camera; the sky (nothing drawn) is pushed to the far distance.
vec3 sceneAt(vec2 uv, float depth) {
    if (isSky(depth)) {
        return normalize(relativeAt(uv, 0.5)) * Scan.z;
    }
    return relativeAt(uv, depth);
}

// The water caustics of the V13 (a few turns of a classic water pattern).
float caustic(vec2 position, float time) {
    vec2 point = mod(position, 6.28318) - 250.0;
    vec2 iterate = point;
    float sum = 1.0;
    for (int index = 0; index < 4; index++) {
        float phase = time * (1.0 - 3.5 / float(index + 1));
        iterate = point + vec2(cos(phase - iterate.x) + sin(phase + iterate.y),
                sin(phase - iterate.y) + cos(phase + iterate.x));
        sum += 1.0 / length(vec2(point.x / (sin(iterate.x + phase) / 0.005),
                point.y / (cos(iterate.y + phase) / 0.005)));
    }
    sum /= 4.0;
    sum = 1.17 - pow(sum, 1.4);
    return pow(abs(sum), 8.0);
}

// The light shafts of the V13 (MinerLightShafts): soft columns of light from the floor to the
// ceiling, marched in twelve slices where the view ray crosses them, and the pool they light on the
// floor. Returns the light in the air (x) and on the floor (y).
vec2 shafts(vec3 direction, float scene, vec3 relative) {
    vec3 origin = vec3(0.0);
    float light = 0.0;
    float pool = 0.0;
    float planar = dot(direction.xz, direction.xz);
    for (int index = 0; index < 6; index++) {
        vec4 shaft = Shaft[index];
        if (shaft.w > 0.0) {
            float floorY = ShaftY[index].x;
            float ceilingY = ShaftY[index].y;
            float radius = shaft.z;
            float span = max(ceilingY - floorY, 1.0);
            vec2 offset = origin.xz - shaft.xy;
            float bound = radius * 3.2;
            float outside = dot(offset, offset) - bound * bound;
            float enter = 0.0;
            float leave = outside > 0.0 ? 0.0 : scene;
            if (planar > 0.000001) {
                float middle = dot(offset, direction.xz);
                float reach = middle * middle - planar * outside;
                float root = sqrt(max(reach, 0.0));
                enter = max(enter, (-middle - root) / planar);
                leave = reach > 0.0 ? min(scene, (root - middle) / planar) : 0.0;
            }
            if (abs(direction.y) > 0.000001) {
                float low = (floorY - origin.y) / direction.y;
                float high = (ceilingY - origin.y) / direction.y;
                enter = max(enter, min(low, high));
                leave = min(leave, max(low, high));
            } else if (origin.y < floorY || origin.y > ceilingY) {
                leave = 0.0;
            }
            if (leave > enter) {
                float stride = (leave - enter) / 12.0;
                float density = 0.0;
                for (int slice = 0; slice < 12; slice++) {
                    vec3 point = origin + direction * (enter + (float(slice) + 0.5) * stride);
                    float height = clamp((point.y - floorY) / span, 0.0, 1.0);
                    float width = radius * (1.15 - 0.3 * height);
                    vec2 spread = point.xz - shaft.xy;
                    float fade = smoothstep(0.0, 1.5, point.y - floorY)
                            * (1.0 - smoothstep(ceilingY - 1.2, ceilingY + 0.2, point.y));
                    density += exp(-dot(spread, spread) / (width * width)) * fade * (0.45 + 0.55 * height);
                }
                light += density * stride * shaft.w;
            }
            float ground = length(relative.xz - shaft.xy);
            float onFloor = 1.0 - smoothstep(0.15, 1.1, abs(relative.y - floorY));
            pool += exp(-ground * ground / (radius * radius * 1.5)) * onFloor * shaft.w;
        }
    }
    return vec2(light * 0.75 / (1.0 + light * 0.75), pool);
}

// The ambience of the V13 (world.fsh, ambience): caustics, light shafts, bloom, grade, vignette and
// the beating danger edge.
vec3 ambience(vec3 color, vec2 uv, float depth, float time, float aspect) {
    float rays = Ambience.x;
    float edgeStrength = Ambience.z;
    float grade = Ambience.w;
    float caustics = Ambience2.x;
    float vignette = Ambience2.y;
    float bloom = Ambience2.z;
    float luminance = dot(color, vec3(0.299, 0.587, 0.114));
    vec3 relative = sceneAt(uv, depth);
    vec3 direction = normalize(relativeAt(uv, 0.5));
    float scene = isSky(depth) ? Scan.z : length(relative);

    if (caustics > 0.0 && scene < Scan.z * 0.98) {
        vec3 world = Camera.xyz + relative;
        float pattern = min(caustic(world.xz * 0.45 + vec2(world.y * 0.25), time * 0.5), 1.0);
        float near = 1.0 - smoothstep(8.0, 28.0, scene);
        color += CausticsColor.rgb * pattern * caustics * near * (0.25 + 0.5 * luminance) * 0.6;
    }

    if (rays > 0.0) {
        vec2 shaft = shafts(direction, scene, relative);
        vec3 lit = RaysColor.rgb * (shaft.x * 0.6 + shaft.y * 0.4) * rays;
        color += lit / (1.0 + max(max(lit.r, lit.g), lit.b));
    }

    if (bloom > 0.0) {
        vec3 glow = vec3(0.0);
        vec3 halo = vec3(0.0);
        float total = 0.0;
        for (int tap = 0; tap < 8; tap++) {
            float angle = float(tap) * 0.785398 + 0.2;
            vec3 around = texture(SceneSampler, uv + vec2(cos(angle) / aspect, sin(angle)) * 0.045).rgb;
            halo += around * smoothstep(0.84, 1.0, dot(around, vec3(0.299, 0.587, 0.114)));
        }
        color += halo / 8.0 * mix(vec3(1.0), RaysColor.rgb, 0.5) * bloom * 0.4 * (1.0 - 0.8 * luminance);
        for (int ring = 1; ring <= 3; ring++) {
            float weight = 1.0 / float(ring);
            for (int tap = 0; tap < 8; tap++) {
                float angle = (float(tap) + float(ring) * 0.5) * 0.785398;
                vec3 around = texture(SceneSampler, uv + vec2(cos(angle) / aspect, sin(angle))
                        * float(ring) * 0.0055).rgb;
                glow += around * smoothstep(0.78, 1.0, dot(around, vec3(0.299, 0.587, 0.114))) * weight;
                total += weight;
            }
        }
        glow /= total;
        color += glow * bloom * (1.0 - 0.6 * luminance) * 1.6;
    }

    vec3 graded = color * (0.55 + GradeTint.rgb * 0.75) + GradeTint.rgb * 0.035 * (1.0 - luminance);
    color = mix(color, graded, grade);
    float edgeDistance = length((uv - 0.5) * vec2(aspect, 1.0));
    color *= 1.0 - vignette * smoothstep(0.45, 1.15, edgeDistance);
    if (edgeStrength > 0.0) {
        float beat = 0.45 + 0.55 * pow(0.5 + 0.5 * sin(time * 4.2), 2.0);
        float rim = smoothstep(0.12, 0.9, edgeDistance + 0.08 * sin(atan(uv.y - 0.5, uv.x - 0.5) * 7.0
                + time * 1.5));
        color *= 1.0 - 0.55 * rim * edgeStrength * beat;
        color = mix(color, EdgeColor.rgb * (0.6 + 0.6 * luminance), clamp(rim * edgeStrength * beat, 0.0, 0.85));
    }
    return color;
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
    float ambient = Weather.w;
    float haze = Ambience.y;
    if (haze > 0.0 && ambient > 0.0) {
        // the heat haze of the V13: the far image shimmers, rising with time
        vec3 world = Camera.xyz + sceneAt(texCoord, depthHere);
        float shimmer = haze * ambient * clamp((dist - Weather.y) / 18.0, 0.0, 1.0) * 0.0025;
        float rise = world.y * 2.2 - time * 2.6 * Weather.x;
        uv += vec2(sin(rise + world.x * 1.3 + world.z * 0.7), cos(rise * 1.3 + world.z * 1.1)) * shimmer;
    }
    vec3 color = texture(SceneSampler, uv).rgb;
    if (wave >= 0.0) {
        color = vec3(texture(SceneSampler, uv + chroma).r, color.g, texture(SceneSampler, uv - chroma).b);
    }
    float danger = Ambience.z;
    if (danger > 0.0) {
        // the danger edge splits and drains the image as it beats
        float beat = pow(0.5 + 0.5 * sin(time * 4.2), 3.0);
        vec2 split = (uv - 0.5) * (0.008 + 0.014 * beat) * danger;
        color = vec3(texture(SceneSampler, uv + split).r, texture(SceneSampler, uv).g,
                texture(SceneSampler, uv - split).b);
        float gray = dot(color, vec3(0.299, 0.587, 0.114));
        color = mix(color, vec3(gray), 0.45 * danger);
    }
    float mist = Ambience2.w;
    if (mist > 0.0) {
        // the mist of the V13 (GL_EXP fog, density per stratum), toward the color of the stratum
        float fog = 1.0 - exp(-Weather.z * dist);
        color = mix(color, MistColor.rgb, fog * mist);
    }
    if (ambient > 0.0) {
        color = mix(color, ambience(color, texCoord, depthHere, time, aspect), ambient);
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
