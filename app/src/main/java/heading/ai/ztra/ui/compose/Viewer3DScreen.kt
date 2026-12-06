package heading.ai.ztra.ui.compose

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class MeshVertex(val x: Float, val y: Float, val z: Float)
data class MeshFace(val indices: IntArray)
data class Mesh3DModel(val name: String, val vertices: List<MeshVertex>, val faces: List<MeshFace>)

/**
 * Screen 17: Interactive Jetpack Compose 3D Mesh Viewer with real 3D projection,
 * drag-to-orbit rotation, zoom, lighting angle, wireframe/shaded mode, and .OBJ / ASCII .STL SAF import.
 */
@Composable
fun Viewer3DScreen(
    reducedMotion: Boolean,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var activeMesh by remember { mutableStateOf(Mesh3DParser.createCube()) }
    var activePreset by remember { mutableStateOf("CUBE") }
    var rotX by remember { mutableFloatStateOf(0.45f) }
    var rotY by remember { mutableFloatStateOf(0.65f) }
    var zoom by remember { mutableFloatStateOf(1.1f) }
    var lightDeg by remember { mutableFloatStateOf(40f) }
    var wireframeOnly by remember { mutableStateOf(false) }
    var autoRotate by remember { mutableStateOf(!reducedMotion) }
    var importNotice by remember { mutableStateOf<String?>(null) }

    val meshPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val loaded = loadMeshFromSafUri(context, uri)
            if (loaded != null) {
                activeMesh = loaded
                activePreset = "IMPORTED"
                rotX = 0.35f
                rotY = 0.55f
                importNotice = "Loaded ${loaded.name} (${loaded.vertices.size} vertices, ${loaded.faces.size} faces)"
            } else {
                importNotice = "Unsupported or empty mesh. Select a text .obj or ASCII .stl file."
            }
        }
    }

    LaunchedEffect(autoRotate, reducedMotion) {
        if (autoRotate && !reducedMotion) {
            while (true) {
                delay(32L)
                rotY += 0.018f
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("viewer_3d_screen")
    ) {
        HeadingTopBar(
            title = "3D Mesh Viewer",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 840.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12, verticalPadding = 10.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(activeMesh.name, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${activeMesh.vertices.size} vertices • ${activeMesh.faces.size} faces • Drag to orbit",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { rotX = 0.45f; rotY = 0.65f; zoom = 1.1f; lightDeg = 40f },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("viewer_3d_reset_btn")
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = HeadingColors.CyanBright, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HeadingColors.VoidBackground)
                        .border(1.dp, HeadingColors.BorderCyan, RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                rotY += dragAmount.x * 0.01f
                                rotX = (rotX + dragAmount.y * 0.01f).coerceIn(-1.45f, 1.45f)
                            }
                        }
                        .testTag("viewer_3d_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawMesh3D(
                            mesh = activeMesh,
                            rotX = rotX,
                            rotY = rotY,
                            zoom = zoom,
                            lightAngleRad = lightDeg * PI.toFloat() / 180f,
                            wireframeOnly = wireframeOnly,
                            edgeColor = HeadingColors.CyanGlow,
                            baseFaceColor = HeadingColors.CyanCore
                        )
                    }
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Text("Primitives & SAF Import", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        "CUBE" to "Cube",
                        "OCTA" to "Octahedron",
                        "TORUS" to "Torus"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = activePreset == key,
                            onClick = {
                                activePreset = key
                                activeMesh = when (key) {
                                    "OCTA" -> Mesh3DParser.createOctahedron()
                                    "TORUS" -> Mesh3DParser.createTorus()
                                    else -> Mesh3DParser.createCube()
                                }
                                importNotice = null
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.22f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.testTag("viewer_3d_preset_${key.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { meshPicker.launch(arrayOf("*/*")) },
                    border = BorderStroke(1.dp, HeadingColors.CyanBright),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("viewer_3d_import_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Load Local .OBJ or ASCII .STL (SAF)", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                if (!importNotice.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(importNotice.orEmpty(), color = HeadingColors.CyanBright, fontSize = 11.sp)
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Wireframe Mode", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Show mesh edges only instead of shaded faces", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = wireframeOnly,
                        onCheckedChange = { wireframeOnly = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("viewer_3d_wireframe_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto Orbit", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = autoRotate,
                        onCheckedChange = { autoRotate = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("viewer_3d_autorotate_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Zoom: ${String.format(java.util.Locale.US, "%.2fx", zoom)}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 0.5f..2.4f,
                    colors = SliderDefaults.colors(thumbColor = HeadingColors.CyanBright, activeTrackColor = HeadingColors.CyanCore),
                    modifier = Modifier.testTag("viewer_3d_zoom_slider")
                )
                Text("Light Angle: ${lightDeg.toInt()}°", color = HeadingColors.TextMuted, fontSize = 11.sp)
                Slider(
                    value = lightDeg,
                    onValueChange = { lightDeg = it },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(thumbColor = HeadingColors.CyanBright, activeTrackColor = HeadingColors.CyanCore),
                    modifier = Modifier.testTag("viewer_3d_light_slider")
                )
            }
        }
    }
}

private data class ProjectedVertex(val sx: Float, val sy: Float, val x: Float, val y: Float, val z: Float)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMesh3D(
    mesh: Mesh3DModel,
    rotX: Float,
    rotY: Float,
    zoom: Float,
    lightAngleRad: Float,
    wireframeOnly: Boolean,
    edgeColor: Color,
    baseFaceColor: Color
) {
    if (mesh.vertices.isEmpty()) return
    val cosY = cos(rotY)
    val sinY = sin(rotY)
    val cosX = cos(rotX)
    val sinX = sin(rotX)
    val scale = min(size.width, size.height) * 0.28f * zoom
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val lx = cos(lightAngleRad)
    val ly = -0.45f
    val lz = sin(lightAngleRad)
    val lLen = sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(0.001f)

    val transformed = mesh.vertices.map { v ->
        val x1 = v.x * cosY + v.z * sinY
        val z1 = -v.x * sinY + v.z * cosY
        val y2 = v.y * cosX - z1 * sinX
        val z2 = v.y * sinX + z1 * cosX
        val dist = 3.6f / (3.6f - z2.coerceIn(-2.2f, 2.2f))
        ProjectedVertex(
            sx = cx + x1 * scale * dist,
            sy = cy + y2 * scale * dist,
            x = x1,
            y = y2,
            z = z2
        )
    }

    val sortedFaces: List<Pair<List<ProjectedVertex>, Double>> = mesh.faces.mapNotNull { face ->
        val pts: List<ProjectedVertex> = face.indices.toList().mapNotNull { idx -> transformed.getOrNull(idx) }
        if (pts.size < 3) null else pts to (pts.sumOf { it.z.toDouble() } / pts.size)
    }.sortedBy { it.second }

    sortedFaces.forEach { (pts, _) ->
        val path = Path().apply {
            moveTo(pts[0].sx, pts[0].sy)
            for (i in 1 until pts.size) lineTo(pts[i].sx, pts[i].sy)
            close()
        }
        if (!wireframeOnly) {
            val ux = pts[1].x - pts[0].x
            val uy = pts[1].y - pts[0].y
            val uz = pts[1].z - pts[0].z
            val vx = pts[2].x - pts[0].x
            val vy = pts[2].y - pts[0].y
            val vz = pts[2].z - pts[0].z
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val nLen = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat().coerceAtLeast(0.001f)
            val dot = ((nx * lx + ny * ly + nz * lz) / (nLen * lLen)).coerceIn(-1f, 1f)
            val brightness = (0.28f + 0.52f * kotlin.math.abs(dot)).coerceIn(0.18f, 0.92f)
            drawPath(path, color = baseFaceColor.copy(alpha = brightness * 0.45f))
        }
        drawPath(path, color = edgeColor.copy(alpha = if (wireframeOnly) 0.9f else 0.55f), style = Stroke(width = 1.4.dp.toPx()))
    }
}

private fun loadMeshFromSafUri(context: Context, uri: Uri): Mesh3DModel? {
    val fileName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "imported_mesh.obj"
    val rawText = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(500_000) }
    }.getOrNull() ?: return null
    return if (fileName.endsWith(".stl", ignoreCase = true) || rawText.trimStart().startsWith("solid ")) {
        Mesh3DParser.parseAsciiStl(fileName, rawText)
    } else {
        Mesh3DParser.parseObj(fileName, rawText)
    }
}

object Mesh3DParser {
    fun parseObj(name: String, content: String): Mesh3DModel? {
        val verts = mutableListOf<MeshVertex>()
        val faces = mutableListOf<MeshFace>()
        content.lineSequence().forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("v ") -> {
                    val parts = t.split(Regex("\\s+")).drop(1).mapNotNull { it.toFloatOrNull() }
                    if (parts.size >= 3) verts += MeshVertex(parts[0], -parts[1], parts[2])
                }
                t.startsWith("f ") -> {
                    val idxs = t.split(Regex("\\s+")).drop(1)
                        .mapNotNull { token -> token.substringBefore('/').toIntOrNull()?.let { it - 1 } }
                        .filter { it in verts.indices }
                        .toIntArray()
                    if (idxs.size >= 3) faces += MeshFace(idxs)
                }
            }
        }
        if (verts.isEmpty() || faces.isEmpty()) return null
        return normalize(Mesh3DModel(name, verts, faces))
    }

    fun parseAsciiStl(name: String, content: String): Mesh3DModel? {
        val verts = mutableListOf<MeshVertex>()
        val faces = mutableListOf<MeshFace>()
        val triBuffer = mutableListOf<Int>()
        content.lineSequence().forEach { line ->
            val t = line.trim()
            if (t.startsWith("vertex ")) {
                val p = t.removePrefix("vertex ").trim().split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }
                if (p.size >= 3) {
                    verts += MeshVertex(p[0], -p[1], p[2])
                    triBuffer += verts.lastIndex
                    if (triBuffer.size == 3) {
                        faces += MeshFace(triBuffer.toIntArray())
                        triBuffer.clear()
                    }
                }
            }
        }
        if (verts.isEmpty() || faces.isEmpty()) return null
        return normalize(Mesh3DModel(name, verts, faces))
    }

    private fun normalize(model: Mesh3DModel): Mesh3DModel {
        val cx = model.vertices.map { it.x }.average().toFloat()
        val cy = model.vertices.map { it.y }.average().toFloat()
        val cz = model.vertices.map { it.z }.average().toFloat()
        val maxSpan = model.vertices.maxOfOrNull { v ->
            maxOf(kotlin.math.abs(v.x - cx), kotlin.math.abs(v.y - cy), kotlin.math.abs(v.z - cz))
        }?.coerceAtLeast(0.001f) ?: 1f
        val normVerts = model.vertices.map {
            MeshVertex((it.x - cx) / maxSpan, (it.y - cy) / maxSpan, (it.z - cz) / maxSpan)
        }
        return model.copy(vertices = normVerts)
    }

    fun createCube(): Mesh3DModel = Mesh3DModel(
        name = "Cube Mesh",
        vertices = listOf(
            MeshVertex(-1f, -1f, -1f), MeshVertex(1f, -1f, -1f),
            MeshVertex(1f, 1f, -1f), MeshVertex(-1f, 1f, -1f),
            MeshVertex(-1f, -1f, 1f), MeshVertex(1f, -1f, 1f),
            MeshVertex(1f, 1f, 1f), MeshVertex(-1f, 1f, 1f)
        ),
        faces = listOf(
            MeshFace(intArrayOf(0, 1, 2, 3)), MeshFace(intArrayOf(4, 5, 6, 7)),
            MeshFace(intArrayOf(0, 1, 5, 4)), MeshFace(intArrayOf(2, 3, 7, 6)),
            MeshFace(intArrayOf(0, 3, 7, 4)), MeshFace(intArrayOf(1, 2, 6, 5))
        )
    )

    fun createOctahedron(): Mesh3DModel = Mesh3DModel(
        name = "Octahedron Mesh",
        vertices = listOf(
            MeshVertex(0f, -1.2f, 0f), MeshVertex(0f, 1.2f, 0f),
            MeshVertex(-1f, 0f, -1f), MeshVertex(1f, 0f, -1f),
            MeshVertex(1f, 0f, 1f), MeshVertex(-1f, 0f, 1f)
        ),
        faces = listOf(
            MeshFace(intArrayOf(0, 2, 3)), MeshFace(intArrayOf(0, 3, 4)),
            MeshFace(intArrayOf(0, 4, 5)), MeshFace(intArrayOf(0, 5, 2)),
            MeshFace(intArrayOf(1, 3, 2)), MeshFace(intArrayOf(1, 4, 3)),
            MeshFace(intArrayOf(1, 5, 4)), MeshFace(intArrayOf(1, 2, 5))
        )
    )

    fun createTorus(majorSegs: Int = 14, minorSegs: Int = 8): Mesh3DModel {
        val verts = mutableListOf<MeshVertex>()
        val faces = mutableListOf<MeshFace>()
        val rMajor = 0.85f
        val rMinor = 0.34f
        for (i in 0 until majorSegs) {
            val theta = (i * 2.0 * PI / majorSegs).toFloat()
            val ct = cos(theta)
            val st = sin(theta)
            for (j in 0 until minorSegs) {
                val phi = (j * 2.0 * PI / minorSegs).toFloat()
                val cp = cos(phi)
                val sp = sin(phi)
                verts += MeshVertex((rMajor + rMinor * cp) * ct, rMinor * sp, (rMajor + rMinor * cp) * st)
            }
        }
        for (i in 0 until majorSegs) {
            val nextI = (i + 1) % majorSegs
            for (j in 0 until minorSegs) {
                val nextJ = (j + 1) % minorSegs
                val a = i * minorSegs + j
                val b = nextI * minorSegs + j
                val c = nextI * minorSegs + nextJ
                val d = i * minorSegs + nextJ
                faces += MeshFace(intArrayOf(a, b, c, d))
            }
        }
        return Mesh3DModel("Torus Mesh", verts, faces)
    }
}
