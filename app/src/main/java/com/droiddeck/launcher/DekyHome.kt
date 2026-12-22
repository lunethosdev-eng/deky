package com.droiddeck.launcher

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.ui.IdleGame
import com.droiddeck.launcher.ui.IdleHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Refracts the backdrop near the edges, bending red, green and blue by different amounts. */
private const val LENS = """
uniform shader content;
uniform float2 size;
half4 main(float2 p) {
    float2 d = (p - size * .5) / (size * .5);
    float2 o = -d * pow(max(abs(d.x), abs(d.y)), 4.) * 40.;
    half3 c = half3(content.eval(p + o * 1.35).r, content.eval(p + o).g, content.eval(p + o * .65).b);
    return half4(mix(c, half3(.16), .55), 1.);
}
"""

fun Modifier.dekyBackdrop(layer: GraphicsLayer) = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

fun Modifier.dekyGlass(backdrop: GraphicsLayer, origin: () -> androidx.compose.ui.geometry.Offset, on: Boolean, base: Color) = composed {
    if (!on || Build.VERSION.SDK_INT < 33) return@composed background(lerp(base, Color.White, .14f))
    val lens = androidx.compose.ui.platform.LocalGraphicsContext.current
    val layer = remember { lens.createGraphicsLayer() }
    DisposableEffect(Unit) { onDispose { lens.releaseGraphicsLayer(layer) } }
    val shader = remember { RuntimeShader(LENS) }
    var at by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        val shift = origin() - at
        layer.record {
            drawRect(base)
            translate(shift.x, shift.y) { drawLayer(backdrop) }
        }
        drawLayer(layer)
    }
}

/** Last played Steam game, or the Linux desktop when there is none yet. */
@Composable
fun DekyHero(modifier: Modifier) {
    val c = LocalContext.current
    val game by produceState<IdleGame?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { IdleHome.load(c, Library.steamGames(c), null) }.getOrNull() }
    }
    Box(modifier, Alignment.BottomStart) {
        game?.art?.let { AsyncImage(it, game?.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.8f)))).padding(24.dp)) {
            Text(game?.name ?: "Escritorio Linux", color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            Text(if (game != null) "Jugado recientemente" else "Toca Iniciar para prepararlo", color = Color.White)
        }
    }
}
