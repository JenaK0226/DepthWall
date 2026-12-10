#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uAlbedoMap;
uniform sampler2D uDepthMap;
uniform sampler2D uNormalMap;

uniform int uHasNormalMap;
uniform int uInvertDepth;
uniform vec2 uTexelSize;
uniform vec2 uTilt;
uniform float uParallaxScale;

uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientColor;
uniform float uSunIntensity;
uniform float uRelightStrength;

float sampleHeight(vec2 uv) {
    vec3 c = texture(uDepthMap, clamp(uv, 0.001, 0.999)).rgb;
    float d = dot(c, vec3(0.299, 0.587, 0.114));
    return (uInvertDepth == 1) ? (1.0 - d) : d;
}

vec2 parallaxUv(vec2 uv, vec2 tilt) {
    const int STEPS = 10;
    vec2 baseUv = (uv - 0.5) * (1.0 - uParallaxScale * 2.2) + 0.5;
    vec2 shift = vec2(tilt.x, tilt.y) * uParallaxScale;

    float layerStep = 1.0 / float(STEPS);
    float currentLayer = 1.0;
    vec2 deltaUv = shift / float(STEPS);
    vec2 curUv = baseUv + shift * 0.5;

    float curHeight = sampleHeight(curUv);
    for (int i = 0; i < STEPS; i++) {
        if (curHeight >= currentLayer) break;
        curUv -= deltaUv;
        curHeight = sampleHeight(curUv);
        currentLayer -= layerStep;
    }

    vec2 prevUv = curUv + deltaUv;
    float afterD = curHeight - currentLayer;
    float beforeD = sampleHeight(prevUv) - (currentLayer + layerStep);
    float weight = clamp(afterD / (afterD - beforeD + 0.0001), 0.0, 1.0);
    return mix(curUv, prevUv, weight);
}

vec3 estimateNormalFromDepth(vec2 uv) {
    float hL = sampleHeight(uv - vec2(uTexelSize.x * 2.0, 0.0));
    float hR = sampleHeight(uv + vec2(uTexelSize.x * 2.0, 0.0));
    float hU = sampleHeight(uv - vec2(0.0, uTexelSize.y * 2.0));
    float hD = sampleHeight(uv + vec2(0.0, uTexelSize.y * 2.0));
    float bumpStrength = 6.5;
    return normalize(vec3((hL - hR) * bumpStrength, (hD - hU) * bumpStrength, 1.0));
}

float computeSoftShadow(vec2 uv, float startHeight, vec3 sunDir) {
    const int SHADOW_STEPS = 14;
    // 이미지 UV는 y가 아래로 증가하므로 태양(+Y) 쪽으로 가려면 -sunDir.y
    vec2 rayStep = vec2(sunDir.x, -sunDir.y) * 0.008;
    float heightStep = max(sunDir.z, 0.15) * 0.045;

    vec2 curUv = uv;
    float rayH = startHeight + 0.015;
    float shadow = 1.0;

    for (int i = 1; i <= SHADOW_STEPS; i++) {
        curUv += rayStep;
        rayH += heightStep;
        if (curUv.x < 0.0 || curUv.x > 1.0 || curUv.y < 0.0 || curUv.y > 1.0) break;
        float occH = sampleHeight(curUv);
        if (occH > rayH) {
            float penumbra = clamp((occH - rayH) * 6.0, 0.0, 1.0);
            shadow = min(shadow, 1.0 - penumbra * 0.65);
        }
    }
    return shadow;
}

void main() {
    vec2 uv = parallaxUv(vUv, uTilt);
    vec3 albedo = texture(uAlbedoMap, clamp(uv, 0.0, 1.0)).rgb;
    float height = sampleHeight(uv);

    vec3 normal = (uHasNormalMap == 1)
        ? normalize(texture(uNormalMap, clamp(uv, 0.0, 1.0)).rgb * 2.0 - 1.0)
        : estimateNormalFromDepth(uv);

    vec3 L = normalize(uSunDir);
    vec3 V = normalize(vec3(-uTilt.x * 0.4, uTilt.y * 0.4, 1.0));
    vec3 H = normalize(L + V);

    float diff = max(dot(normal, L), 0.0);
    float spec = pow(max(dot(normal, H), 0.0), 24.0) * 0.18;
    float shadow = computeSoftShadow(uv, height, L);

    vec3 directLight = uSunColor * (diff * shadow * uSunIntensity);
    vec3 specLight = uSunColor * (spec * shadow * uSunIntensity);
    vec3 litColor = albedo * (uAmbientColor + directLight) + specLight;

    vec3 finalColor = mix(albedo, litColor, uRelightStrength);
    finalColor = finalColor / (finalColor + vec3(0.15)) * 1.15;
    fragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
}
