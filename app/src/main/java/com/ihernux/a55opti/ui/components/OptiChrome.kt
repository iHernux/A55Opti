package com.ihernux.a55opti.ui.components

import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ihernux.a55opti.ui.OptiIcons
import com.ihernux.a55opti.engine.AppLanguageMode
import com.ihernux.a55opti.ui.theme.LocalOptiDarkTheme
import com.ihernux.a55opti.ui.theme.LocalOptiPalette
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val OPTI_LIQUID_GLASS_AGSL = """
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRimWidth;
uniform float uRefractionStrength;
uniform float uSaturation;
uniform float uDarkMode;
uniform float3 uTintRgb;
uniform float uTintAlpha;
uniform shader content;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r, r);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 sdfNormal(float2 p, float2 b, float r) {
    float eps = 1.5;
    float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 0.0001 ? (g / len) : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float maxRadius = min(halfSize.x, halfSize.y);
    float radius = clamp(uCornerRadius, 1.0, maxRadius);
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, radius);
    if (d > 1.0) {
        return half4(0.0, 0.0, 0.0, 0.0);
    }

    float distInward = max(0.0, -d);
    float effRim = min(uRimWidth, maxRadius * 0.68);
    float2 n = sdfNormal(p, halfSize, radius);

    float rimT = clamp(1.0 - (distInward / max(effRim, 1.0)), 0.0, 1.0);
    float bevelCurve = rimT * rimT * (3.0 - 2.0 * rimT);
    float steepCurve = pow(rimT, 2.2);

    float refractOffset = bevelCurve * uRefractionStrength;
    float dispersion = steepCurve * 2.0;
    float2 centerCoord = clamp(fragCoord - n * refractOffset, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    float2 rCoord = clamp(centerCoord - n * dispersion, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    float2 bCoord = clamp(centerCoord + n * dispersion, float2(0.5, 0.5), uSize - float2(0.5, 0.5));

    half4 baseSample = content.eval(centerCoord);
    half rChan = content.eval(rCoord).r;
    half bChan = content.eval(bCoord).b;

    float sampleAlpha = max(float(baseSample.a), 0.001);
    float3 rgb = float3(float(rChan), float(baseSample.g), float(bChan)) / sampleAlpha;

    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    rgb = clamp(mix(float3(luma), rgb, uSaturation), 0.0, 1.0);

    float centerLift = uDarkMode > 0.5 ? uTintAlpha : mix(uTintAlpha * 0.78, uTintAlpha * 1.08, rimT);
    rgb = mix(rgb, uTintRgb, centerLift);

    float topLeftLight = max(0.0, dot(n, normalize(float2(-0.62, -0.78))));
    float bottomRightLight = max(0.0, dot(n, normalize(float2(0.60, 0.80))));
    float sharpRim = 1.0 - smoothstep(0.0, 2.4, distInward);
    float softRim = 1.0 - smoothstep(0.0, effRim * 0.55, distInward);

    float uvY = fragCoord.y / max(uSize.y, 1.0);
    float topSheen = (1.0 - smoothstep(0.04, 0.48, uvY)) * (uDarkMode > 0.5 ? 0.06 : 0.11);

    float specStrength = uDarkMode > 0.5
        ? (sharpRim * (0.08 + 0.22 * topLeftLight + 0.11 * bottomRightLight) + softRim * topLeftLight * 0.07)
        : (sharpRim * (0.14 + 0.34 * topLeftLight + 0.16 * bottomRightLight) + softRim * (0.08 * topLeftLight + 0.04 * bottomRightLight));

    rgb = clamp(rgb + float3(1.0, 1.0, 1.0) * (topSheen + specStrength), 0.0, 1.0);
    return half4(half(rgb.r), half(rgb.g), half(rgb.b), half(1.0));
}
"""

private class GlassEffectCache {
    var width = -1f
    var height = -1f
    var cornerPx = -1f
    var darkMode = false
    var effect: ComposeRenderEffect? = null
}

@Composable
fun OptiLiquidGlassSurface(
    hazeState: HazeState?,
    shape: Shape,
    modifier: Modifier = Modifier,
    cornerRadius: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    val density = LocalDensity.current

    val rimWidthPx = with(density) { 12.dp.toPx() }
    val refractionPx = with(density) { 11.dp.toPx() }
    val explicitCornerPx = cornerRadius?.let { with(density) { it.toPx() } }
    val saturation = if (darkTheme) 1.55f else 1.65f
    val tintColor = if (darkTheme) Color(0xFF151519) else Color(0xFFE9EEF5)
    val tintAlpha = if (darkTheme) 0.52f else 0.50f
    val tintArgb = tintColor.toArgb()

    val hazeStyle = remember(darkTheme, palette.canvas) {
        HazeStyle(
            backgroundColor = palette.canvas,
            tints = emptyList(),
            blurRadius = if (darkTheme) 10.dp else 9.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(if (darkTheme) Color(0xD81A1A1F) else Color(0xDCEAF0F7))
        )
    }

    val outerRim = remember(darkTheme) {
        Brush.linearGradient(
            if (darkTheme) {
                listOf(Color(0x3DFFFFFF), Color(0x10FFFFFF), Color(0x22FFFFFF))
            } else {
                listOf(Color(0xFFFFFFFF), Color(0x99FFFFFF), Color(0xE6FFFFFF))
            }
        )
    }

    val shader = remember(hazeState != null) {
        if (hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(OPTI_LIQUID_GLASS_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val cache = remember { GlassEffectCache() }

    Box(modifier = modifier.clip(shape)) {
        if (hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        this.shape = shape
                        val w = size.width
                        val h = size.height
                        if (w > 2f && h > 2f) {
                            val rPx = explicitCornerPx ?: (minOf(w, h) * 0.5f)
                            if (cache.width != w || cache.height != h || cache.cornerPx != rPx || cache.darkMode != darkTheme || cache.effect == null) {
                                cache.effect = runCatching {
                                    shader.setFloatUniform("uSize", w, h)
                                    shader.setFloatUniform("uCornerRadius", rPx)
                                    shader.setFloatUniform("uRimWidth", rimWidthPx)
                                    shader.setFloatUniform("uRefractionStrength", refractionPx)
                                    shader.setFloatUniform("uSaturation", saturation)
                                    shader.setFloatUniform("uDarkMode", if (darkTheme) 1f else 0f)
                                    shader.setFloatUniform(
                                        "uTintRgb",
                                        android.graphics.Color.red(tintArgb) / 255f,
                                        android.graphics.Color.green(tintArgb) / 255f,
                                        android.graphics.Color.blue(tintArgb) / 255f
                                    )
                                    shader.setFloatUniform("uTintAlpha", tintAlpha)
                                    PlatformRenderEffect.createRuntimeShaderEffect(shader, "content")
                                        .asComposeRenderEffect()
                                }.getOrNull()
                                cache.width = w
                                cache.height = h
                                cache.cornerPx = rPx
                                cache.darkMode = darkTheme
                            }
                            renderEffect = cache.effect
                        }
                    }
                    .hazeEffect(state = hazeState, style = hazeStyle)
            )
        } else {
            val fallbackMod = if (hazeState != null) {
                Modifier.hazeEffect(state = hazeState, style = hazeStyle)
            } else {
                Modifier.background(
                    Brush.verticalGradient(
                        if (darkTheme) listOf(Color(0xE0212127), Color(0xD215151A))
                        else listOf(Color(0xE6F2F5FA), Color(0xD8E7EDF5))
                    )
                )
            }
            Box(modifier = Modifier.matchParentSize().then(fallbackMod))
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .border(BorderStroke(1.dp, outerRim), shape)
        )
        content()
    }
}

data class OptiNavItem(
    val title: String,
    val icon: ImageVector
)

@Composable
fun OptiFloatingBottomBar(
    items: List<OptiNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val capsuleShadow = if (!darkTheme) {
            Modifier.shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = Color(0x1811151B),
                spotColor = Color(0x2811151B)
            )
        } else {
            Modifier
        }

        OptiLiquidGlassSurface(
            hazeState = hazeState,
            shape = CircleShape,
            cornerRadius = 31.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(capsuleShadow)
                .height(62.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val count = items.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * selectedIndex.coerceIn(0, count - 1),
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "navPillOffset"
                )

                val pillFill = if (darkTheme) Color(0x29FFFFFF) else Color(0xF5FFFFFF)
                val pillBorder = if (darkTheme) Color(0x26FFFFFF) else Color(0x1411151B)

                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(pillFill)
                        .border(0.75.dp, pillBorder, CircleShape)
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { idx, item ->
                        val selected = idx == selectedIndex
                        val tint by animateColorAsState(
                            targetValue = if (selected) palette.ink else palette.inkSecondary,
                            animationSpec = tween(180),
                            label = "navItemTint"
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(idx) }
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = tint,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = item.title,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                letterSpacing = (-0.15).sp,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OptiCard(
    modifier: Modifier = Modifier,
    tier1: Boolean = false,
    tintColor: Color? = null,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current

    val rimBrush = remember(darkTheme) {
        Brush.linearGradient(
            if (darkTheme) {
                listOf(Color(0x2CFFFFFF), Color(0x0AFFFFFF), Color(0x18FFFFFF))
            } else {
                listOf(Color(0xFFFFFFFF), Color(0x1211151B), Color(0xD8FFFFFF))
            }
        )
    }
    val faceBrush = remember(darkTheme, tier1, tintColor) {
        val wash = tintColor?.copy(alpha = 0.045f)
        val top = (if (tier1) palette.tier1Top else palette.surfaceTop).let { wash?.compositeOver(it) ?: it }
        val mid = (if (tier1) palette.tier1Mid else palette.surfaceMid).let { wash?.compositeOver(it) ?: it }
        val bottom = (if (tier1) palette.tier1Bottom else palette.surfaceBottom).let { wash?.compositeOver(it) ?: it }
        Brush.verticalGradient(0f to top, 0.36f to mid, 1f to bottom)
    }
    val shadowMod = if (!darkTheme) {
        Modifier.shadow(
            elevation = if (tier1) 8.dp else 4.dp,
            shape = shape,
            ambientColor = Color(0x0B11151B),
            spotColor = Color(0x1211151B)
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(shadowMod),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, rimBrush),
        shadowElevation = 0.dp
    ) {
        Box(modifier = Modifier.background(faceBrush)) {
            content()
        }
    }
}

@Composable
fun OptiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val palette = LocalOptiPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "primaryBtnScale"
    )
    val bgColor = if (enabled) palette.ctaBg else palette.ink.copy(alpha = 0.10f).compositeOver(palette.canvas)
    val fgColor = if (enabled) palette.ctaInk else palette.ink.copy(alpha = 0.38f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bgColor)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = fgColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OptiSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    highlightAmber: Boolean = false
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "secondaryBtnScale"
    )
    val bgColor = when {
        highlightAmber -> palette.amberSoft
        darkTheme -> Color(0xFF1C1C21)
        else -> Color(0xFFFFFFFF)
    }
    val borderColor = when {
        highlightAmber -> palette.amber.copy(alpha = 0.45f)
        darkTheme -> Color(0x22FFFFFF)
        else -> Color(0x1611151B)
    }
    val fgColor = when {
        !enabled -> palette.ink.copy(alpha = 0.36f)
        highlightAmber -> palette.amber
        else -> palette.ink
    }

    Row(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = fgColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.12).sp,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OptiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 9.dp else (-9).dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "optiSwitchThumb"
    )
    val activeAlpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(160),
        label = "optiSwitchTrack"
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 36.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 28.dp)
                .clip(CircleShape)
                .background(if (darkTheme) Color(0xFF28282E) else Color(0xFFE0E5EC))
                .border(0.75.dp, palette.hairline, CircleShape)
        ) {
            if (activeAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(activeAlpha)
                        .background(palette.green)
                )
            }
        }
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(2.dp, CircleShape, ambientColor = Color(0x28000000), spotColor = Color(0x28000000))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun OptiSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    clearContentDescription: String = "Clear"
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(CircleShape)
            .background(if (darkTheme) Color(0xFF17171C) else Color(0xFFFFFFFF))
            .border(1.dp, palette.hairline, CircleShape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = OptiIcons.Search,
            contentDescription = null,
            tint = palette.inkSecondary,
            modifier = Modifier.size(18.dp)
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.ink),
                cursorBrush = SolidColor(palette.ink),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceSubtle)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OptiIcons.Close,
                    contentDescription = clearContentDescription,
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
fun OptiLanguagePill(
    mode: AppLanguageMode,
    isTr: Boolean,
    onSelect: (AppLanguageMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    val items = listOf(
        AppLanguageMode.SYSTEM to (if (isTr) "Oto" else "Auto"),
        AppLanguageMode.TR to "TR",
        AppLanguageMode.EN to "EN"
    )

    Row(
        modifier = modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(if (darkTheme) Color(0xFF17171C) else Color(0xFFFFFFFF))
            .border(0.75.dp, palette.hairline, CircleShape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (itemMode, label) ->
            val selected = mode == itemMode
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (selected) palette.ctaBg else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(itemMode) }
                    )
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.sp,
                    color = if (selected) palette.ctaInk else palette.inkSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun OptiPrecisionRing(
    fraction: Float?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    val rotation = if (fraction == null) {
        rememberInfiniteTransition(label = "reading").animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing)),
            label = "readingAngle"
        )
    } else null
    val sweep = fraction?.coerceIn(0f, 1f)?.times(360f) ?: 86f
    val trackColor = if (darkTheme) Color(0x1CFFFFFF) else Color(0x1611151B)
    val tickColor = palette.tickOff
    val haloColor = accentColor.copy(alpha = if (darkTheme) 0.16f else 0.10f)
    val innerDiscTop = if (darkTheme) Color(0xFF1A1A20) else Color(0xFFFFFFFF)
    val innerDiscBottom = if (darkTheme) Color(0xFF111115) else Color(0xFFF3F6FA)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val outerR = minOf(w, h) / 2f

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(haloColor, Color.Transparent),
                    center = Offset(cx, cy),
                    radius = outerR
                ),
                radius = outerR,
                center = Offset(cx, cy)
            )

            // 60 radial perimeter ticks
            val tickOuter = outerR - 2.dp.toPx()
            val tickStroke = 1.25.dp.toPx()
            for (i in 0 until 60) {
                val angleDeg = i * 6.0 - 90.0
                val angleRad = angleDeg * (PI / 180.0)
                val isMajor = i % 5 == 0
                val tickLen = if (isMajor) 5.5.dp.toPx() else 3.dp.toPx()
                val startR = tickOuter - tickLen
                val sx = cx + (startR * cos(angleRad)).toFloat()
                val sy = cy + (startR * sin(angleRad)).toFloat()
                val ex = cx + (tickOuter * cos(angleRad)).toFloat()
                val ey = cy + (tickOuter * sin(angleRad)).toFloat()
                drawLine(
                    color = if (isMajor) tickColor.copy(alpha = tickColor.alpha * 1.4f) else tickColor,
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = tickStroke,
                    cap = StrokeCap.Round
                )
            }

            // Recessed inner glass disc
            val discR = outerR - 26.dp.toPx()
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(innerDiscTop, innerDiscBottom),
                    startY = cy - discR,
                    endY = cy + discR
                ),
                radius = discR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = if (darkTheme) Color(0x16FFFFFF) else Color(0x1211151B),
                radius = discR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )

            // Arc track + sweep progress
            val strokeW = 10.dp.toPx()
            val arcInset = 17.dp.toPx()
            val arcSize = Size(w - arcInset * 2f, h - arcInset * 2f)
            val topLeft = Offset(arcInset, arcInset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to accentColor.copy(alpha = 0.72f),
                        0.5f to accentColor,
                        1.0f to accentColor.copy(alpha = 0.72f),
                        center = Offset(cx, cy)
                    ),
                    startAngle = -90f + (rotation?.value ?: 0f),
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}
