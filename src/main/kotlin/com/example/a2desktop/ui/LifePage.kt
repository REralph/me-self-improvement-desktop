package com.example.a2desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2desktop.data.DesktopStore
import com.example.a2desktop.logic.LIFE_MONTHS
import com.example.a2desktop.logic.LIFE_YEARS
import com.example.a2desktop.logic.LifeMonthState
import com.example.a2desktop.logic.LifeProgress
import com.example.a2desktop.logic.MONTHS_PER_YEAR
import com.example.a2desktop.logic.Season
import com.example.a2desktop.logic.fiveYearMarkPassed
import com.example.a2desktop.logic.isFiveYearMark
import com.example.a2desktop.logic.lifeAgeText
import com.example.a2desktop.logic.lifeMonthEnd
import com.example.a2desktop.logic.lifeMonthSeason
import com.example.a2desktop.logic.lifeMonthStart
import com.example.a2desktop.logic.lifeMonthState
import com.example.a2desktop.logic.lifeProgress
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RRect

private val lifeDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy")

// The grid's natural size (dp) at zoom 1. Every month is a square slot BASE_CELL wide and tall (the neon square plus the gap round it);
// a block is an "Age N" label column plus 12 such slots per row. The 80 rows are laid out either as two blocks of 40 rows or four blocks
// of 20 — whichever lets the squares be bigger in the space the window leaves (wide windows: four, tall narrow ones: two).
private const val BASE_CELL = 20f
private const val BASE_LABEL = 44f
private const val BASE_GAP = 24f
/** The page shows the first [SHORT_LIFE_YEARS] years until its button asks for all [LIFE_YEARS] (2026-12-13: "up to 40 years old, and then maybe I can press another button to extend it to 80"). */
internal const val SHORT_LIFE_YEARS = 40

/** How many blocks can stand side by side for a grid of [years] rows. */
private fun layoutsFor(years: Int): List<Int> = if (years < LIFE_YEARS) listOf(1, 2, 4) else listOf(2, 4)
private fun baseWidth(blocks: Int) = blocks * (BASE_LABEL + MONTHS_PER_YEAR * BASE_CELL) + (blocks - 1) * BASE_GAP
private fun baseHeight(blocks: Int, years: Int) = (years / blocks) * BASE_CELL

/** Below this zoom the squares and labels would be too small to read, so the grid stops shrinking
 * and the area scrolls instead (only really happens in a very short window). */
internal const val LIFE_MIN_ZOOM = 0.65f
private const val LIFE_MAX_ZOOM = 4f

private fun zoomFor(blocks: Int, availableWidthDp: Float, availableHeightDp: Float, years: Int): Float =
    minOf(availableWidthDp / baseWidth(blocks), availableHeightDp / baseHeight(blocks, years)).coerceAtMost(LIFE_MAX_ZOOM)

/**
 * How far to zoom the grid so that it fills the space it is given (dp) without overflowing either
 * way: 1.0 is the natural size, bigger when the window is bigger, smaller when it is smaller. The
 * same factor scales the squares, the row height, the column width and the "Age N" text, so the
 * picture keeps its shape — whichever of width or height is tighter decides. Of the two layouts
 * ([lifeGridBlocks]) the one that allows the bigger zoom is used.
 */
internal fun lifeGridZoom(availableWidthDp: Float, availableHeightDp: Float, years: Int = LIFE_YEARS): Float =
    layoutsFor(years).maxOf { zoomFor(it, availableWidthDp, availableHeightDp, years) }

/**
 * How many blocks of years stand side by side: 2 (ages 0–39 | 40–79) or 4 (0–19 | 20–39 | 40–59 | 60–79), whichever gives the bigger
 * squares. When even the best doesn't reach [LIFE_MIN_ZOOM] the grid scrolls instead, and then it is always the narrower two-block one.
 */
internal fun lifeGridBlocks(availableWidthDp: Float, availableHeightDp: Float, years: Int = LIFE_YEARS): Int {
    val best = layoutsFor(years).maxByOrNull { zoomFor(it, availableWidthDp, availableHeightDp, years) } ?: 2
    return if (zoomFor(best, availableWidthDp, availableHeightDp, years) >= LIFE_MIN_ZOOM) best else layoutsFor(years).first()
}

/**
 * A month still ahead is a square of its season's colour (winter blue, spring green, summer gold, autumn rust), **toned down**: soft and flat, with no neon and no white in it
 * (2026-12-15: "the seasons of the color is a bit bright and it's neon... remove the white and only keep it with the tone color representing the remaining squares").
 */
internal fun seasonTone(season: Season): Color = when (season) {
    Season.WINTER -> Color(0xFF3A5478)
    Season.SPRING -> Color(0xFF376A4A)
    Season.SUMMER -> Color(0xFF7A6A32)
    Season.AUTUMN -> Color(0xFF7E4830)
}

/** The band behind a season's months: the same colour again, very dark, so that the squares stand on it quietly. */
internal fun seasonTint(season: Season): Color = when (season) {
    Season.WINTER -> Color(0xFF0D1624)
    Season.SPRING -> Color(0xFF0D1E15)
    Season.SUMMER -> Color(0xFF221D0B)
    Season.AUTUMN -> Color(0xFF24130D)
}

/**
 * The red of the months that are done, toned down from the app's brightest neon red (2026-12-15): a deep red tube with a soft glow of the same red, and along the middle of the
 * tube a lighter red — never pink or white.
 */
internal val LifeRed = Color(0xFFC51F2D)
internal val LifeRedLight = Color(0xFFE4525A)

/**
 * Life in Months — the phone's page 0.21. The rows (one per year of age: the first 40 until the button asks for all 80) split into side-by-side blocks
 * ([lifeGridBlocks]) so the whole life fits one screen without scrolling. Every month is a square — a red
 * neon one once it is done, a flat one in its season's toned colour while it is still ahead — sitting on a very
 * dark band of that season's colour. The grid zooms with the window ([lifeGridZoom]): drag the window bigger and
 * the squares, rows and age labels grow to fill the page; make it smaller and they shrink with it. The date of
 * birth is never assumed: the page asks for it, exactly like the phone.
 */
@Composable
fun LifePage(store: DesktopStore) {
    val dob = store.dateOfBirth
    var editing by remember { mutableStateOf(dob == null) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    // The first 40 years until the button asks for all 80.
    var whole by remember { mutableStateOf(false) }
    val years = if (whole) LIFE_YEARS else SHORT_LIFE_YEARS
    val span = years * MONTHS_PER_YEAR

    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Life in Months", if (whole) "An 80-year life as 960 monthly squares" else "The first 40 years as 480 monthly squares", modifier = Modifier.devRef("5.1", "Page header")) {
            if (dob != null) {
                GlassButton(
                    if (whole) "Show to 40" else "Extend to 80",
                    lit = whole,
                    modifier = Modifier.devRef("5.7", "Show to 40 or 80"),
                    onClick = { whole = !whole; selectedIndex = null },
                )
            }
            if (dob != null && !editing && !store.readOnly) TextButton(onClick = { editing = true }) { Text("Change date of birth") }
        }
        if (store.readOnly && dob == null) {
            Text(
                "Your phone has no date of birth yet. Enter it on the phone's Life in Months page and sync again.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (editing) {
            DateOfBirthEntry(
                initial = dob,
                today = store.today,
                onSet = {
                    store.enterDateOfBirth(it)
                    selectedIndex = null
                    editing = false
                },
                onCancel = if (dob != null) ({ editing = false }) else null,
            )
        }
        if (dob != null) {
            val progress = lifeProgress(dob, store.today)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth().devRef("5.3", "Summary tiles")) {
                StatTile("${progress.ageYears}y ${progress.ageMonths}m", "Age", Modifier.weight(1f))
                StatTile(progress.monthsLived.toString(), "Months lived", Modifier.weight(1f))
                // What is left, and how far along, of the years on show.
                StatTile((span - progress.monthsLived).coerceAtLeast(0).toString(), if (whole) "Months remaining" else "Months to 40", Modifier.weight(1f))
                StatTile(String.format(Locale.getDefault(), "%.1f%%", progress.monthsLived.coerceAtMost(span) * 100.0 / span), "Progress", Modifier.weight(1f))
            }
            DetailLine(dob, progress, selectedIndex)
            LifeGrid(
                dob = dob,
                progress = progress,
                selectedIndex = selectedIndex,
                years = years,
                modifier = Modifier.weight(1f).fillMaxWidth().devRef("5.5", "Life grid"),
                onSelect = { selectedIndex = if (selectedIndex == it) null else it },
            )
        }
    }
}

/** The blocks of the life, zoomed to fill whatever space the page leaves for them. */
@Composable
private fun LifeGrid(dob: LocalDate, progress: LifeProgress, selectedIndex: Int?, years: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    // The season of every month, worked out once per date of birth rather than on every redraw.
    val seasons = remember(dob) { Array(LIFE_MONTHS) { lifeMonthSeason(dob, it) } }
    BoxWithConstraints(modifier = modifier) {
        val fit = lifeGridZoom(maxWidth.value, maxHeight.value, years)
        val blocks = lifeGridBlocks(maxWidth.value, maxHeight.value, years)
        val zoom = fit.coerceAtLeast(LIFE_MIN_ZOOM)
        val gap = (BASE_GAP * zoom).dp
        if (fit >= LIFE_MIN_ZOOM) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) { LifeBlocks(blocks, years, seasons, progress, selectedIndex, zoom, onSelect) }
        } else {
            ScrollColumn(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    LifeBlocks(blocks, years, seasons, progress, selectedIndex, zoom, onSelect)
                }
            }
        }
    }
}

@Composable
private fun LifeBlocks(blocks: Int, shownYears: Int, seasons: Array<Season>, progress: LifeProgress, selectedIndex: Int?, zoom: Float, onSelect: (Int) -> Unit) {
    val years = shownYears / blocks
    repeat(blocks) { LifeBlock(it * years, years, seasons, progress, selectedIndex, zoom, onSelect) }
}

@Composable
private fun DateOfBirthEntry(initial: LocalDate?, today: LocalDate, onSet: (LocalDate) -> Unit, onCancel: (() -> Unit)?) {
    var text by remember { mutableStateOf(initial?.toString() ?: "") }
    val parsed = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
    val problem = when {
        text.isBlank() -> null
        parsed == null -> "Use the format yyyy-mm-dd, e.g. 1998-03-12"
        parsed.isAfter(today) -> "That date is in the future"
        parsed.year < 1900 -> "That date is too far back"
        else -> null
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.devRef("5.2", "Date of birth entry")) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Date of birth (yyyy-mm-dd)") },
            isError = problem != null,
            supportingText = { Text(problem ?: "Stored only on this PC for now. Nothing is assumed until you set it.") },
            singleLine = true,
            modifier = Modifier.width(360.dp),
        )
        Button(onClick = { parsed?.let(onSet) }, enabled = parsed != null && problem == null) { Text("Set") }
        if (onCancel != null) OutlinedButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun DetailLine(dob: LocalDate, progress: LifeProgress, selectedIndex: Int?) {
    Row(modifier = Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight().devRef("5.4", "Selected month line"), contentAlignment = Alignment.CenterStart) {
            if (selectedIndex == null) {
                Text("Click a square to see its month", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val years = selectedIndex / MONTHS_PER_YEAR
                val months = selectedIndex % MONTHS_PER_YEAR
                val state = when (lifeMonthState(selectedIndex, progress)) {
                    LifeMonthState.COMPLETED -> "Completed"
                    LifeMonthState.CURRENT -> "Current month"
                    LifeMonthState.FUTURE -> "Not yet reached"
                }
                Column {
                    Text("Year $years, Month $months — Age: ${lifeAgeText(years, months)}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${lifeMonthStart(dob, selectedIndex).format(lifeDateFmt)} – ${lifeMonthEnd(dob, selectedIndex).format(lifeDateFmt)} · $state · ${lifeMonthSeason(dob, selectedIndex).label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        SeasonKey(Modifier.devRef("5.6", "Season key"))
    }
}

/** What each colour means: a small swatch (the colour a month still ahead is) and the name of each season. */
@Composable
private fun SeasonKey(modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Season.entries.forEach { season ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(seasonTone(season), RoundedCornerShape(3.dp)))
                Text(season.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The five-year marks' colour (the same green as on the phone's page, on this app's dark theme). */
private val FiveYearGreen = Color(0xFF4ADE80)

/** A blurred neon halo: a soft stroke along the edge of a square. Closed by the caller once the pass is done. */
private fun glowPaint(color: Color, strokeWidth: Float, blur: Float): Paint = Paint().apply {
    isAntiAlias = true
    mode = PaintMode.STROKE
    this.strokeWidth = strokeWidth
    this.color = color.toArgb()
    maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur)
}

/**
 * [years] rows of 12 monthly squares starting at age [firstYear], with an "Age N" label per row,
 * everything sized by [zoom]. A completed month is a red neon frame, the month in progress a red outline with
 * a faint red fill (both with a red glow), and a month still ahead a flat square in its season's toned colour.
 * Behind them runs a band per season ([seasons]: the season of each month),
 * filling the gaps between the squares and the space round them. Every fifth year (age 5, 10 … 75) is
 * marked in green, as on the phone: its label, and a line running across the months at the top of the row —
 * the point where that many years are done. Marks already reached are solid, marks still ahead are
 * faded, so counting the solid lines shows how many five-year blocks have gone by.
 */
@Composable
private fun LifeBlock(firstYear: Int, years: Int, seasons: Array<Season>, progress: LifeProgress, selectedIndex: Int?, zoom: Float, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // Rows are a whole number of pixels tall, so the labels and the one canvas beside them can never drift
    // apart by rounding as the window is resized, and a month's slot is exactly as wide as it is tall.
    val rowPx = floor(BASE_CELL * zoom * density.density).coerceAtLeast(1f)
    val rowHeight: Dp = with(density) { rowPx.toDp() }
    val cellWidth: Dp = rowHeight
    val ink = zoom.coerceIn(0.8f, 2.5f) // line thickness grows a little with the zoom, not as much
    val currentOnSelect by rememberUpdatedState(onSelect)
    val selectionColor = colors.onSurface

    Row {
        Column(modifier = Modifier.width((BASE_LABEL * zoom).dp)) {
            repeat(years) { y ->
                val year = firstYear + y
                val mark = isFiveYearMark(year)
                val markColor = FiveYearGreen.copy(alpha = if (fiveYearMarkPassed(year, progress)) 1f else 0.45f)
                Box(
                    modifier = Modifier.height(rowHeight).fillMaxWidth().drawBehind {
                        if (mark) {
                            val thickness = 1.5.dp.toPx() * ink
                            drawLine(markColor, Offset(0f, thickness / 2f), Offset(size.width, thickness / 2f), strokeWidth = thickness)
                        }
                    },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val labelSize = (10f * zoom).coerceAtLeast(7.5f).sp
                    Text(
                        "Age $year",
                        fontSize = labelSize,
                        lineHeight = labelSize,
                        color = if (mark) markColor else colors.onSurfaceVariant,
                        fontWeight = if (mark) FontWeight.Bold else null,
                        maxLines = 1,
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .width(cellWidth * MONTHS_PER_YEAR)
                .height(rowHeight * years)
                .pointerInput(firstYear) {
                    detectTapGestures { offset ->
                        val column = (offset.x / (size.width / MONTHS_PER_YEAR)).toInt().coerceIn(0, MONTHS_PER_YEAR - 1)
                        val row = (offset.y / (size.height / years.toFloat())).toInt().coerceIn(0, years - 1)
                        currentOnSelect((firstYear + row) * MONTHS_PER_YEAR + column)
                    }
                },
        ) { drawLifeBlock(firstYear, years, seasons, progress, selectedIndex, ink, selectionColor) }
    }
}

/** How much of its slot a month's neon square fills (the rest is the gap round it). */
internal const val LIFE_SQUARE_FRACTION = 0.70f

/** How much of the red tube of a completed month is frame: its thickness as a share of the square's side. What is inside it is a see-through window. */
internal const val LIFE_RING_FRACTION = 0.22f

/** How dark the middle of the month in progress is made (black over the season's colour, so almost none of the colour shows). */
internal const val LIFE_MIDDLE_DARKNESS = 0.70f

/** How dark the see-through window in a completed month is (black over what is behind the grid — the page's stars show through the rest). */
internal const val LIFE_WINDOW_DARKNESS = 0.55f

/** The spiral in a completed month's middle has this many arms, each turning [LIFE_SPIRAL_SWEEP] radians on its way from the centre to the rim. */
internal const val LIFE_SPIRAL_ARMS = 4
internal const val LIFE_SPIRAL_SWEEP = 2.0f

/**
 * The arms of the little black-hole spiral, in a circle of radius 1: [arms] polylines of [steps] + 1 points, each from a small radius round the centre out to
 * the rim (the radius grows a little faster at first, so the arms bunch near the core), turning [LIFE_SPIRAL_SWEEP] radians on the way; every arm is the
 * first turned by an equal share of a full turn, so the spiral looks the same turned by a quarter.
 */
internal fun lifeSpiralArms(arms: Int = LIFE_SPIRAL_ARMS, steps: Int = 12): List<List<Offset>> =
    List(arms) { arm ->
        val start = 2.0 * PI * arm / arms
        List(steps + 1) { i ->
            val t = i.toFloat() / steps
            val radius = 0.10f + 0.90f * t.pow(0.8f)
            val angle = start + t * LIFE_SPIRAL_SWEEP
            Offset((radius * cos(angle)).toFloat(), (radius * sin(angle)).toFloat())
        }
    }

/** The spiral's arms as one path in the unit circle (built once; scaled to each square when it is drawn). */
private val spiralPath: Path by lazy {
    Path().apply {
        for (arm in lifeSpiralArms()) {
            moveTo(arm.first().x, arm.first().y)
            arm.drop(1).forEach { lineTo(it.x, it.y) }
        }
    }
}

/** A small spiral of [LIFE_SPIRAL_ARMS] arms of red round a lighter red core, filling a circle of [radius] px about [center]. */
private fun DrawScope.drawSpiral(center: Offset, radius: Float) {
    val width = max(0.9f, radius * 0.13f)
    withTransform({ translate(center.x, center.y); scale(radius, radius, Offset.Zero) }) {
        drawPath(spiralPath, lerp(LifeRed, LifeRedLight, 0.6f), style = Stroke(width = width / radius, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawCircle(LifeRedLight, radius = width, center = center)
}

/**
 * Draws one block of the grid into the canvas it is called on: [years] rows of 12 month slots (the canvas is 12 slots wide, [years] tall)
 * for the ages from [firstYear]. In order: the season bands (none behind the completed months, so a red square stands on
 * nothing but black and the page's stars), the red squares' glows, the green five-year lines, then the squares themselves and the ring round
 * the [selectedIndex] one. A completed month is a red neon frame round a see-through blackish window with a small four-armed spiral in it, like a
 * starry black hole; a month still ahead is a flat square of its season's toned colour ([seasonTone]: no glow, no white); the month in
 * progress is a red outline round a blackish middle with a faint red fill. [ink] is the line-thickness factor that grows a little with the zoom.
 */
internal fun DrawScope.drawLifeBlock(
    firstYear: Int,
    years: Int,
    seasons: Array<Season>,
    progress: LifeProgress,
    selectedIndex: Int?,
    ink: Float,
    selectionColor: Color,
) {
    val cell = size.width / MONTHS_PER_YEAR
    val rowSize = size.height / years
    val pitch = minOf(cell, rowSize)
    val side = pitch * LIFE_SQUARE_FRACTION  // the square itself; the rest of the slot is the gap round it
    val inset = (pitch - side) / 2f
    val corner = side * 0.16f
    val rimOuter = 1.6.dp.toPx() * ink
    val rimInner = 0.8.dp.toPx() * ink

    // 1. The seasons: one rounded band per run of same-season months in a row, a hair of black between rows and between runs. The months that are done have
    // none (they are always the first ones of the life, so a row's bands simply start after them): the red neon of a completed month stands on black — the
    // page's stars — not over the season's colour.
    val seam = max(0.8.dp.toPx(), pitch * 0.05f)
    for (row in 0 until years) {
        val first = (firstYear + row) * MONTHS_PER_YEAR
        var start = 0
        while (start < MONTHS_PER_YEAR && first + start < LIFE_MONTHS && lifeMonthState(first + start, progress) == LifeMonthState.COMPLETED) start++
        while (start < MONTHS_PER_YEAR && first + start < LIFE_MONTHS) {
            val season = seasons[first + start]
            var end = start
            while (end + 1 < MONTHS_PER_YEAR && first + end + 1 < LIFE_MONTHS && seasons[first + end + 1] == season) end++
            drawRoundRect(
                seasonTint(season),
                topLeft = Offset(cell * start + seam, rowSize * row + seam),
                size = Size(cell * (end - start + 1) - 2 * seam, rowSize - 2 * seam),
                cornerRadius = CornerRadius(pitch * 0.2f),
            )
            start = end + 1
        }
    }
    // 2. The glows, all of them before any square so a neighbour's halo never washes over a square's body: a wide soft haze and
    // a tighter one round every red square — a gentle one for a completed month, a stronger one for this month. The months still ahead have none.
    drawIntoCanvas { canvas ->
        val glows = listOf(
            glowPaint(LifeRed.copy(alpha = 0.34f), side * 0.36f, pitch * 0.23f), glowPaint(LifeRed.copy(alpha = 0.52f), side * 0.12f, pitch * 0.08f),
            glowPaint(LifeRed.copy(alpha = 0.60f), side * 0.46f, pitch * 0.26f), glowPaint(LifeRed.copy(alpha = 0.90f), side * 0.16f, pitch * 0.09f),
        )
        try {
            for (row in 0 until years) {
                for (column in 0 until MONTHS_PER_YEAR) {
                    val index = (firstYear + row) * MONTHS_PER_YEAR + column
                    if (index >= LIFE_MONTHS) continue
                    val pair = when (lifeMonthState(index, progress)) {
                        LifeMonthState.COMPLETED -> 0
                        LifeMonthState.CURRENT -> 2
                        LifeMonthState.FUTURE -> continue
                    }
                    val square = RRect.makeXYWH(cell * column + inset + (cell - pitch) / 2f, rowSize * row + inset + (rowSize - pitch) / 2f, side, side, corner)
                    canvas.nativeCanvas.drawRRect(square, glows[pair])
                    canvas.nativeCanvas.drawRRect(square, glows[pair + 1])
                }
            }
        } finally {
            glows.forEach { it.close() }
        }
    }

    // 4. The green five-year lines, over the glows so the haze never dulls them (they run through the gaps, clear of the squares).
    for (row in 0 until years) {
        val year = firstYear + row
        if (isFiveYearMark(year)) {
            val thickness = 1.5.dp.toPx() * ink
            val markColor = FiveYearGreen.copy(alpha = if (fiveYearMarkPassed(year, progress)) 1f else 0.45f)
            drawLine(markColor, Offset(0f, rowSize * row + thickness / 2f), Offset(size.width, rowSize * row + thickness / 2f), strokeWidth = thickness)
        }
    }

    // 5. The squares themselves.
    val squareSize = Size(side, side)
    val radius = CornerRadius(corner)
    for (row in 0 until years) {
        for (column in 0 until MONTHS_PER_YEAR) {
            val index = (firstYear + row) * MONTHS_PER_YEAR + column
            if (index >= LIFE_MONTHS) continue
            val topLeft = Offset(cell * column + inset + (cell - pitch) / 2f, rowSize * row + inset + (rowSize - pitch) / 2f)
            when (lifeMonthState(index, progress)) {
                LifeMonthState.COMPLETED -> {
                    // A red neon frame round a see-through blackish window, a small spiral in the window: the tube, then its lighter red along the middle of it.
                    val ring = side * LIFE_RING_FRACTION
                    val tube = Offset(ring / 2f, ring / 2f)
                    drawRoundRect(LifeRed, topLeft + tube, Size(side - ring, side - ring), CornerRadius(corner), style = Stroke(ring))
                    drawRoundRect(LifeRedLight.copy(alpha = 0.75f), topLeft + tube, Size(side - ring, side - ring), CornerRadius(corner), style = Stroke(rimInner))
                    drawRoundRect(Color.Black.copy(alpha = LIFE_WINDOW_DARKNESS), topLeft + Offset(ring, ring), Size(side - 2 * ring, side - 2 * ring), CornerRadius((corner - ring / 2f).coerceAtLeast(0f)))
                    drawSpiral(Offset(topLeft.x + side / 2f, topLeft.y + side / 2f), (side / 2f - ring) * 0.88f)
                }
                LifeMonthState.CURRENT -> {
                    drawRoundRect(Color.Black.copy(alpha = LIFE_MIDDLE_DARKNESS), topLeft, squareSize, radius)
                    drawRoundRect(LifeRed.copy(alpha = 0.38f), topLeft, squareSize, radius)
                    drawRoundRect(LifeRed, topLeft + Offset(rimOuter * 0.65f, rimOuter * 0.65f), Size(side - rimOuter * 1.3f, side - rimOuter * 1.3f), CornerRadius(corner), style = Stroke(rimOuter * 1.3f))
                    drawRoundRect(LifeRedLight, topLeft + Offset(rimOuter * 0.65f, rimOuter * 0.65f), Size(side - rimOuter * 1.3f, side - rimOuter * 1.3f), CornerRadius(corner), style = Stroke(rimInner))
                }
                LifeMonthState.FUTURE -> drawRoundRect(seasonTone(seasons[index]), topLeft, squareSize, radius)
            }
            if (index == selectedIndex) {
                val ring = max(inset * 0.8f, 1.5.dp.toPx())
                drawRoundRect(
                    selectionColor, topLeft - Offset(ring, ring), Size(side + 2 * ring, side + 2 * ring),
                    CornerRadius(corner + ring), style = Stroke(1.2.dp.toPx() * ink),
                )
            }
        }
    }
}
