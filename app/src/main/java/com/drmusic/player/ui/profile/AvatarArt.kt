package com.drmusic.player.ui.profile

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Nombres de los 11 avatares (mismo orden que [AVATAR_ART]). */
val AVATAR_NAMES = listOf(
    "Mono groove", "Gato DJ", "Zorro vinilo", "Panda chill", "Robo beat", "Búho nocturno",
    "Perro rockero", "Oso cantor", "Pingüino pop", "Alien bass", "Cassette",
)

/** Dibuja el avatar [index] ocupando todo el área (recortado en círculo). Coordenadas internas 0..100. */
fun DrawScope.drawAvatar(index: Int) {
    val s = size.minDimension / 100f
    val circle = Path().apply { addOval(Rect(0f, 0f, size.minDimension, size.minDimension)) }
    clipPath(circle) {
        scale(s, s, pivot = Offset.Zero) {
            AVATAR_ART.getOrElse(index) { AVATAR_ART[0] }.invoke(Art(this))
        }
    }
}

private fun hex(h: String) = Color(android.graphics.Color.parseColor(h))
private fun L(c: Color, a: Float) = lerp(c, Color.White, a)
private fun D(c: Color, a: Float) = lerp(c, Color.Black, a)

/** Mini-lenguaje de dibujo equivalente al de la maqueta SVG (volumen con degradados radiales). */
class Art(private val d: DrawScope) {
    private val parser = PathParser()
    private fun path(p: String) = parser.parsePathString(p).toPath()

    /** Degradado "bola": luz arriba a la izquierda, sombra abajo a la derecha. */
    fun ball(c: String, l: Float, t: Float, w: Float, h: Float, fx: Float = .35f, fy: Float = .30f): Brush {
        val col = hex(c)
        return Brush.radialGradient(
            0f to L(col, .45f), .45f to col, 1f to D(col, .45f),
            center = Offset(l + w * fx, t + h * fy), radius = max(w, h) * .75f,
        )
    }

    fun lin(a: String, b: String, top: Float, bottom: Float) =
        Brush.verticalGradient(listOf(hex(a), hex(b)), startY = top, endY = bottom)

    fun circle(cx: Float, cy: Float, r: Float, c: String, fx: Float = .35f, fy: Float = .30f) =
        d.drawCircle(ball(c, cx - r, cy - r, 2 * r, 2 * r, fx, fy), r, Offset(cx, cy))

    fun flatCircle(cx: Float, cy: Float, r: Float, c: Color) = d.drawCircle(c, r, Offset(cx, cy))

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, c: String, rot: Float = 0f, fx: Float = .35f, fy: Float = .30f) =
        d.rotate(rot, Offset(cx, cy)) { drawOval(ball(c, cx - rx, cy - ry, 2 * rx, 2 * ry, fx, fy), Offset(cx - rx, cy - ry), Size(2 * rx, 2 * ry)) }

    fun flatEllipse(cx: Float, cy: Float, rx: Float, ry: Float, c: Color, rot: Float = 0f) =
        d.rotate(rot, Offset(cx, cy)) { drawOval(c, Offset(cx - rx, cy - ry), Size(2 * rx, 2 * ry)) }

    fun shape(p: String, c: String, fx: Float = .35f, fy: Float = .30f) {
        val pa = path(p)
        val b = pa.getBounds()
        d.drawPath(pa, ball(c, b.left, b.top, b.width, b.height, fx, fy))
    }

    fun flat(p: String, c: Color) = d.drawPath(path(p), c)
    fun linShape(p: String, a: String, b: String) { val pa = path(p); val r = pa.getBounds(); d.drawPath(pa, lin(a, b, r.top, r.bottom)) }

    fun line(p: String, c: Color, w: Float) = d.drawPath(path(p), c, style = Stroke(w, cap = StrokeCap.Round))
    fun lineBrush(p: String, b: Brush, w: Float) = d.drawPath(path(p), b, style = Stroke(w, cap = StrokeCap.Round))

    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, brush: Brush) =
        d.drawRoundRect(brush, Offset(x, y), Size(w, h), CornerRadius(r, r))

    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
        d.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r, r))

    fun rotated(deg: Float, px: Float, py: Float, block: Art.() -> Unit) =
        d.withTransform({ rotate(deg, Offset(px, py)) }) { Art(this).block() }

    /** Fondo: degradado circular, rayos suaves y aro de luz. */
    fun bg(c1: String, c2: String) {
        val a = hex(c1)
        d.drawCircle(
            Brush.radialGradient(0f to L(a, .25f), .6f to a, 1f to hex(c2), center = Offset(50f, 35f), radius = 70f),
            50f, Offset(50f, 50f),
        )
        for (k in 0 until 12) {
            val t0 = k * PI / 6
            val p = Path().apply {
                moveTo(50f, 50f)
                lineTo((50 + 70 * cos(t0)).toFloat(), (50 + 70 * sin(t0)).toFloat())
                lineTo((50 + 70 * cos(t0 + .18)).toFloat(), (50 + 70 * sin(t0 + .18)).toFloat())
                close()
            }
            d.drawPath(p, Color.White.copy(alpha = .07f))
        }
        d.drawCircle(Color.White.copy(alpha = .35f), 48.5f, Offset(50f, 50f), style = Stroke(1.5f))
    }

    fun shadow(y: Float = 88f, w: Float = 24f) = flatEllipse(50f, y, w, 4f, Color.Black.copy(alpha = .22f))

    fun eye(x: Float, y: Float, r: Float, iris: String) {
        flatEllipse(x, y, r, r * 1.15f, Color.White)
        circle(x + r * .15f, y + r * .15f, r * .62f, iris, .40f, .35f)
        flatCircle(x + r * .2f, y + r * .2f, r * .32f, hex("#111111"))
        flatCircle(x - r * .15f, y - r * .2f, r * .2f, Color.White)
        flatCircle(x + r * .4f, y + r * .45f, r * .09f, Color.White)
    }

    fun blush(x: Float, y: Float) = flatEllipse(x, y, 4.5f, 2.6f, hex("#ff5d8f").copy(alpha = .45f))

    fun rim(cx: Float, cy: Float, r: Float) = line(
        "M${cx - r * .75f} ${cy - r * .4f} A$r $r 0 0 1 ${cx + r * .1f} ${cy - r * .98f}",
        Color.White.copy(alpha = .55f), 2f,
    )

    fun phones(y: Float, acc: String, band: String = "#2b2d42") {
        val b = hex(band)
        val arc = "M19 $y A31 31 0 0 1 81 $y"
        line(arc, D(b, .2f), 7f)
        line(arc, L(b, .35f).copy(alpha = .7f), 2f)
        for (x in listOf(13f, 75f)) {
            rect(x, y - 8, 12f, 22f, 6f, ball(acc, x, y - 8, 12f, 22f, .30f, .25f))
            rect(x + 2, y - 5, 3f, 14f, 1.5f, Color.White.copy(alpha = .45f))
            rect(if (x == 13f) x + 10 else x - 2, y - 5, 4f, 16f, 2f, D(b, .1f))
        }
    }

    fun white(a: Float = 1f) = Color.White.copy(alpha = a)
    fun c(h: String, a: Float = 1f) = hex(h).copy(alpha = a)
}

/** Los 11 avatares (personajes originales con auriculares). */
val AVATAR_ART: List<Art.() -> Unit> = listOf(
    // 0 · Mono groove
    {
        bg("#ffb703", "#fb8500"); shadow()
        circle(23f, 54f, 10f, "#7f4f24"); circle(23f, 54f, 5f, "#e6b89c")
        circle(77f, 54f, 10f, "#7f4f24"); circle(77f, 54f, 5f, "#e6b89c")
        circle(50f, 55f, 27f, "#7f4f24")
        shape("M33 56 Q30 40 42 41 Q50 44 58 41 Q70 40 67 56 Q72 76 50 78 Q28 76 33 56Z", "#f1c9a5", .45f, .30f)
        eye(42f, 51f, 5.5f, "#6a4c93"); eye(58f, 51f, 5.5f, "#6a4c93")
        flatEllipse(47f, 63f, 1.6f, 1.2f, c("#4a2c14")); flatEllipse(53f, 63f, 1.6f, 1.2f, c("#4a2c14"))
        line("M42 68 Q50 75 58 68", c("#4a2c14"), 2.2f)
        blush(36f, 63f); blush(64f, 63f); rim(50f, 55f, 27f); phones(50f, "#ef476f")
    },
    // 1 · Gato DJ
    {
        bg("#219ebc", "#023047"); shadow()
        shape("M27 42 L30 16 L48 32Z", "#f8961e"); shape("M73 42 L70 16 L52 32Z", "#f8961e")
        flat("M31 37 L32 23 L42 32Z", c("#ffb4c8")); flat("M69 37 L68 23 L58 32Z", c("#ffb4c8"))
        ellipse(50f, 57f, 27f, 25f, "#f8961e")
        line("M44 34 Q50 40 56 34", c("#c25e00"), 2.5f); line("M40 38 Q50 46 60 38", c("#c25e00"), 2.5f)
        ellipse(50f, 67f, 13f, 9f, "#fff3e0", fx = .45f, fy = .30f)
        rect(29f, 46f, 19f, 12f, 5f, lin("#3a0ca3", "#111111", 46f, 58f))
        rect(52f, 46f, 19f, 12f, 5f, lin("#3a0ca3", "#111111", 46f, 58f))
        rect(47f, 49f, 6f, 3f, 0f, c("#111111"))
        flat("M32 49 L38 49 L34 55Z", white(.45f)); flat("M55 49 L61 49 L57 55Z", white(.45f))
        flat("M47 63 L50 66 L53 63Z", c("#e5383b"))
        line("M45 69 Q50 73 55 69", c("#7a3e00"), 2f)
        listOf("M36 65 H24", "M36 69 H25", "M64 65 H76", "M64 69 H75").forEach { line(it, white(.9f), 1.3f) }
        rim(50f, 57f, 26f); phones(52f, "#00f5d4")
    },
    // 2 · Zorro vinilo
    {
        bg("#2ec4b6", "#0b525b"); shadow()
        shape("M22 28 L36 46 L20 52Z", "#f3722c"); shape("M78 28 L64 46 L80 52Z", "#f3722c")
        flat("M25 34 L32 44 L24 47Z", c("#3d2314")); flat("M75 34 L68 44 L76 47Z", c("#3d2314"))
        shape("M20 46 Q50 26 80 46 Q74 70 50 82 Q26 70 20 46Z", "#f3722c")
        shape("M28 56 Q40 58 50 82 Q60 58 72 56 Q62 76 50 82 Q38 76 28 56Z", "#fffaf0", .5f, .4f)
        eye(40f, 52f, 5f, "#2a9d8f"); eye(60f, 52f, 5f, "#2a9d8f")
        ellipse(50f, 75f, 4f, 3f, "#222222")
        circle(78f, 80f, 15f, "#1a1a1a", .30f, .25f)
        d_ring(78f, 80f, 11f); d_ring(78f, 80f, 8f)
        circle(78f, 80f, 5f, "#ef476f"); flatCircle(78f, 80f, 1.2f, c("#111111"))
        line("M68 72 Q74 68 80 69", white(.5f), 1.5f)
        rim(50f, 54f, 28f)
    },
    // 3 · Panda chill
    {
        bg("#9b5de5", "#3c096c"); shadow()
        circle(28f, 31f, 11f, "#222222"); circle(72f, 31f, 11f, "#222222")
        circle(50f, 56f, 28f, "#ffffff", .35f, .28f)
        ellipse(39f, 53f, 8.5f, 11f, "#222222", rot = -22f); ellipse(61f, 53f, 8.5f, 11f, "#222222", rot = 22f)
        eye(40f, 53f, 4f, "#5a189a"); eye(60f, 53f, 4f, "#5a189a")
        ellipse(50f, 65f, 4.5f, 3.2f, "#222222")
        line("M44 71 Q50 76 56 71", c("#222222"), 2f)
        blush(33f, 66f); blush(67f, 66f); rim(50f, 56f, 28f); phones(54f, "#00f5d4", "#5a189a")
    },
    // 4 · Robo beat
    {
        bg("#f15bb5", "#7b2cbf"); shadow()
        lineBrush("M50 12 L50 26", lin("#dee2e6", "#6c757d", 12f, 26f), 3f)
        circle(50f, 11f, 4.5f, "#fee440")
        rect(24f, 25f, 52f, 50f, 13f, lin("#e9ecef", "#6c757d", 25f, 75f))
        rect(30f, 35f, 40f, 17f, 8f, lin("#03045e", "#000000", 35f, 52f))
        flatEllipse(41f, 43.5f, 8f, 6f, c("#00f5d4", .25f)); flatEllipse(59f, 43.5f, 8f, 6f, c("#00f5d4", .25f))
        flatEllipse(41f, 43.5f, 5f, 4f, c("#00f5d4")); flatEllipse(59f, 43.5f, 5f, 4f, c("#00f5d4"))
        line("M33 38 L44 38", white(.5f), 1.5f)
        rect(36f, 58f, 28f, 9f, 4f, lin("#495057", "#212529", 58f, 67f))
        for (k in 0..4) rect(39f + k * 5, 60f + (k % 2), 2.5f, 5f - (k % 2) * 2, 1f, c("#f15bb5"))
        phones(50f, "#fee440", "#343a40")
    },
    // 5 · Búho nocturno
    {
        bg("#ffd60a", "#e85d04"); shadow()
        shape("M26 30 L36 42 L25 44Z", "#5c3d2e"); shape("M74 30 L64 42 L75 44Z", "#5c3d2e")
        ellipse(50f, 59f, 27f, 28f, "#5c3d2e")
        ellipse(50f, 70f, 15f, 15f, "#d4a373", fx = .45f, fy = .35f)
        for (k in 0..2) line("M${41 + k * 6} ${66 + k % 2 * 2} q3 3 6 0", c("#a0522d"), 1.2f)
        circle(39f, 51f, 11f, "#f8edeb", .45f, .35f); circle(61f, 51f, 11f, "#f8edeb", .45f, .35f)
        eye(39f, 52f, 6.5f, "#ffb703"); eye(61f, 52f, 6.5f, "#ffb703")
        shape("M46 60 L54 60 L50 67Z", "#f77f00")
        rim(50f, 59f, 27f); phones(52f, "#7209b7")
    },
    // 6 · Perro rockero
    {
        bg("#4cc9f0", "#3a0ca3"); shadow()
        ellipse(25f, 58f, 10f, 18f, "#7f5539", rot = 12f); ellipse(75f, 58f, 10f, 18f, "#7f5539", rot = -12f)
        circle(50f, 54f, 25f, "#c68b59")
        ellipse(50f, 66f, 14f, 11f, "#f2e0c9", fx = .45f, fy = .30f)
        eye(41f, 50f, 4.8f, "#432818"); eye(59f, 50f, 4.8f, "#432818")
        ellipse(50f, 60f, 5.5f, 4f, "#1b1b1b")
        line("M50 64 V67", c("#3d2314"), 1.8f); line("M44 67 Q50 71 56 67", c("#3d2314"), 1.8f)
        shape("M47.5 69 Q50 79 52.5 69Z", "#ef476f")
        linShape("M30 33 L70 33 L66 26 L34 26Z", "#e63946", "#9d0208")
        flatCircle(50f, 29.5f, 2f, Color.White)
        rim(50f, 54f, 25f); phones(48f, "#e63946")
    },
    // 7 · Oso cantor
    {
        bg("#ff4d6d", "#800f2f"); shadow()
        circle(29f, 31f, 10f, "#8b5e3c"); circle(71f, 31f, 10f, "#8b5e3c")
        circle(29f, 31f, 5f, "#d4a373"); circle(71f, 31f, 5f, "#d4a373")
        circle(50f, 51f, 26f, "#8b5e3c")
        ellipse(50f, 60f, 12f, 9f, "#d4a373", fx = .45f, fy = .30f)
        eye(41f, 47f, 4.5f, "#3d2314"); eye(59f, 47f, 4.5f, "#3d2314")
        ellipse(50f, 56f, 4.5f, 3.2f, "#1b1b1b")
        flatEllipse(50f, 64f, 4f, 3f, c("#5a0a1e"))
        blush(34f, 58f); blush(66f, 58f)
        rotated(-28f, 63f, 78f) { rect(60f, 66f, 7f, 24f, 3.5f, lin("#6c757d", "#212529", 66f, 90f)) }
        circle(58f, 66f, 8f, "#ced4da", .30f, .25f)
        listOf("M52 63 H64", "M52 66 H64", "M52 69 H63").forEach { line(it, c("#6c757d"), .8f) }
        rim(50f, 51f, 26f)
    },
    // 8 · Pingüino pop
    {
        bg("#90e0ef", "#0077b6"); shadow()
        ellipse(50f, 57f, 27f, 31f, "#1d3557")
        shape("M33 55 Q34 40 50 42 Q66 40 67 55 Q70 80 50 84 Q30 80 33 55Z", "#ffffff", .5f, .35f)
        eye(42f, 50f, 4.5f, "#1d3557"); eye(58f, 50f, 4.5f, "#1d3557")
        shape("M44 57 L56 57 L50 64Z", "#fca311")
        blush(37f, 60f); blush(63f, 60f)
        linShape("M38 26 Q50 16 62 26 L60 30 Q50 24 40 30Z", "#ffd60a", "#fca311")
        rim(50f, 57f, 27f); phones(48f, "#fca311", "#1d3557")
    },
    // 9 · Alien bass
    {
        bg("#7209b7", "#240046")
        flatCircle(20f, 22f, 1f, Color.White); flatCircle(80f, 30f, 1.3f, Color.White)
        flatCircle(72f, 15f, .8f, Color.White); flatCircle(16f, 70f, 1f, Color.White)
        shadow()
        line("M38 24 Q32 14 30 8", c("#70e000"), 3f); line("M62 24 Q68 14 70 8", c("#70e000"), 3f)
        circle(30f, 8f, 4f, "#f15bb5"); circle(70f, 8f, 4f, "#f15bb5")
        shape("M50 22 Q78 24 76 52 Q72 82 50 84 Q28 82 24 52 Q22 24 50 22Z", "#80ed99", .35f, .25f)
        ellipse(39f, 50f, 9f, 12.5f, "#111111", rot = -22f, fx = .35f, fy = .30f)
        ellipse(61f, 50f, 9f, 12.5f, "#111111", rot = 22f, fx = .35f, fy = .30f)
        flatEllipse(36f, 45f, 3f, 4f, white(.85f), rot = -22f); flatEllipse(58f, 45f, 3f, 4f, white(.85f), rot = 22f)
        flatCircle(42f, 55f, 1.2f, Color.White); flatCircle(64f, 55f, 1.2f, Color.White)
        line("M44 70 Q50 75 56 70", c("#1b4332"), 2.2f)
        rim(50f, 53f, 28f); phones(52f, "#f15bb5")
    },
    // 10 · Cassette
    {
        bg("#fb8500", "#9d0208"); shadow(90f, 28f)
        rect(16f, 28f, 68f, 46f, 8f, lin("#ffffff", "#adb5bd", 28f, 74f))
        rect(22f, 34f, 56f, 22f, 5f, lin("#219ebc", "#023047", 34f, 56f))
        rect(22f, 34f, 56f, 6f, 3f, white(.18f))
        for (x in listOf(38f, 62f)) {
            circle(x, 45f, 8f, "#ffffff", .35f, .30f)
            flatCircle(x + 1, 46f, 3.5f, c("#023047"))
            flatCircle(x - 1.5f, 43.5f, 1.3f, Color.White)
            for (k in 0..5) rotated(k * 60f, x, 45f) { rect(x - .6f, 38.5f, 1.2f, 2.5f, 0f, c("#8ecae6")) }
        }
        line("M42 62 Q50 69 58 62", c("#023047"), 2.6f)
        flatEllipse(30f, 63f, 4f, 2.4f, c("#ff5d8f", .5f)); flatEllipse(70f, 63f, 4f, 2.4f, c("#ff5d8f", .5f))
        linShape("M30 74 L34 68 L66 68 L70 74Z", "#ced4da", "#6c757d")
        flatCircle(37f, 71f, 1.6f, c("#495057")); flatCircle(63f, 71f, 1.6f, c("#495057"))
    },
)

/** Anillos finos del vinilo. */
private fun Art.d_ring(cx: Float, cy: Float, r: Float) =
    line("M${cx - r} $cy A$r $r 0 1 0 ${cx + r} $cy A$r $r 0 1 0 ${cx - r} $cy", c("#444444"), .6f)
