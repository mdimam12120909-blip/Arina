package com.arina.assistant.entrix

import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * High quality effects drawn by a small GPU shader (Android 13 and newer): swirling energy with noise,
 * glowing plasma, flames and a fibrous iris. If the shader cannot be built the plain drawing is used.
 */
internal object Fx3d {
    @Volatile var broken = false
    /** Off while a photo is composed on a software canvas. */
    @Volatile var hq = true
    val ok get() = Build.VERSION.SDK_INT >= 33 && !broken && hq
    private val pool = HashMap<String, Any>()

    private const val SRC = """
uniform float2 uCenter;
uniform float uR;
uniform float uTime;
uniform float3 uColor;
uniform float uStyle;
uniform float uGrow;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float noise(float2 p) {
  float2 i = floor(p);
  float2 f = fract(p);
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
             mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x), f.y);
}
float fbm(float2 p) {
  float v = 0.0;
  float a = 0.5;
  for (int i = 0; i < 5; i++) {
    v += a * noise(p);
    p = p * 2.03 + float2(1.7, 9.2);
    a *= 0.5;
  }
  return v;
}

half4 main(float2 fc) {
  float2 p = (fc - uCenter) / uR;
  float d = length(p);
  if (d > 1.7) return half4(0.0);
  float ang = atan(p.y, p.x);
  float t = uTime;
  float3 hot = mix(uColor, float3(1.0), 0.65);
  float inten = 0.0;
  float3 col = uColor;
  if (uStyle < 0.5) {
    float swirl = ang * 3.0 + d * 7.0 - t * 3.0;
    float n = fbm(float2(swirl * 0.4 + t * 0.3, d * 3.5 - t * 0.8));
    float arms = pow(0.5 + 0.5 * sin(swirl + n * 2.5), 2.5) * smoothstep(1.0, 0.15, d) * (0.5 + n);
    float core = smoothstep(0.6, 0.0, d);
    float rim = smoothstep(0.1, 0.0, abs(d - 0.82 - 0.03 * sin(t * 5.0 + ang * 4.0)));
    float halo = exp(-d * d * 2.2) * 0.55;
    inten = arms * 1.1 + core * 1.2 + rim * 0.9 + halo;
    col = uColor * (arms + rim + halo) + hot * core * 1.6;
  } else if (uStyle < 1.5) {
    float2 q = p * 2.2;
    float n1 = fbm(q + float2(t * 0.9, -t * 0.6));
    float n2 = fbm(q * 1.7 - float2(t * 0.7, t * 0.5) + n1 * 2.0);
    float bolt = min(0.02 / (abs(n2 - 0.5) + 0.004), 3.0);
    float mask = smoothstep(1.05, 0.5, d);
    float core = smoothstep(0.5, 0.0, d);
    float halo = exp(-d * d * 2.0);
    inten = bolt * mask * 0.7 + core * 0.9 + halo * 0.45;
    col = uColor * (bolt * mask * 0.7 + halo * 0.6) + hot * core * 1.4;
  } else if (uStyle < 2.5) {
    float2 q = float2(p.x * 1.4, p.y + t * 1.8);
    float n = fbm(q * 2.0);
    float shape = smoothstep(1.0, 0.0, length(float2(p.x, p.y * 0.8 + 0.25)));
    float flame = clamp(n * 1.6 * shape + shape * 0.35 - (p.y + 0.2) * 0.35, 0.0, 1.4);
    col = mix(uColor * 0.8, float3(1.0, 0.92, 0.55), flame * flame) * flame * 1.4;
    inten = flame;
  } else if (uStyle > 3.5) {
    float edge = abs(d - 1.0);
    float n = fbm(float2(ang * 2.0 + t * 0.4, d * 3.0 - t * 1.4));
    float flow = exp(-edge * edge * 9.0) * (0.35 + 1.1 * n);
    float outer = exp(-max(d - 1.0, 0.0) * 2.6) * smoothstep(0.7, 1.0, d) * 0.5 * (0.5 + n);
    inten = flow + outer;
    col = uColor * (flow + outer) + hot * flow * flow * 0.8;
  } else {
    float fiber = fbm(float2(ang * 6.0, d * 5.0 - t * 0.15));
    float fib2 = noise(float2(ang * 22.0, d * 3.0));
    float irisMask = smoothstep(1.0, 0.92, d);
    float pupil = smoothstep(0.30, 0.38, d);
    float limbal = smoothstep(0.6, 1.0, d);
    float ring = smoothstep(0.07, 0.0, abs(d - 0.55)) * 0.6;
    float3 base = uColor * (0.45 + 0.9 * fiber) + hot * 0.35 * fib2;
    base = base * (1.0 - 0.55 * limbal) + uColor * ring;
    float gl = exp(-pow(max(d - 0.9, 0.0) * 3.0, 2.0)) * 0.7;
    float hl = smoothstep(0.2, 0.0, length(p - float2(-0.35, -0.38)));
    float a = clamp(irisMask * pupil + gl * 0.6 + hl * 0.5, 0.0, 1.0);
    float3 c3 = base * irisMask * pupil + uColor * gl * 0.7 + float3(1.0) * hl * 0.8;
    return half4(half3(clamp(c3, 0.0, 1.0) * uGrow), half(a * uGrow));
  }
  inten = clamp(inten, 0.0, 1.0) * uGrow;
  return half4(half3(clamp(col, 0.0, 1.5) * uGrow), half(inten));
}
"""

    /** Draws one shaded square around [c]. Style 0 swirl orb, 1 plasma, 2 flame, 3 iris. Returns false if it could not. */
    fun DrawScope.shade(key: String, c: Offset, r: Float, style: Float, col: Color, t: Float, grow: Float, additive: Boolean): Boolean {
        if (!ok) return false
        return try {
            shadeApi33(key, c, r, style, col, t, grow, additive)
            true
        } catch (_: Throwable) {
            broken = true
            false
        }
    }

    @androidx.annotation.RequiresApi(33)
    private fun DrawScope.shadeApi33(key: String, c: Offset, r: Float, style: Float, col: Color, t: Float, grow: Float, additive: Boolean) {
        val sh = pool.getOrPut(key) { android.graphics.RuntimeShader(SRC) } as android.graphics.RuntimeShader
        sh.setFloatUniform("uCenter", c.x, c.y)
        sh.setFloatUniform("uR", r)
        sh.setFloatUniform("uTime", t)
        sh.setFloatUniform("uColor", col.red, col.green, col.blue)
        sh.setFloatUniform("uStyle", style)
        sh.setFloatUniform("uGrow", grow)
        val big = r * 1.7f
        drawRect(ShaderBrush(sh), Offset(c.x - big, c.y - big), Size(big * 2f, big * 2f), blendMode = if (additive) BlendMode.Plus else BlendMode.SrcOver)
    }
}
