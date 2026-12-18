package com.yugentech.neev.ui.project

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.yugentech.neev.data.SitePhoto
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asText
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BarButton
import com.yugentech.neev.ui.shared.BlockMargin
import com.yugentech.neev.ui.shared.ConfirmDelete
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.SheetMargin
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.io.File
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private const val MAX_ZOOM = 5f
private const val TAP_ZOOM = 2.5f

private val SitePhoto.description get() = caption.ifBlank { "Site photo, ${date.asText()}" }

/** The day's photos on the daily report, and the two ways to add one. */
@Composable
fun DayPhotos(data: ProjectData, date: LocalDate, viewModel: ProjectViewModel, onOpen: (SitePhoto) -> Unit) {
    val context = LocalContext.current
    val photos = data.photos.filter { it.date == date }
    // Kept through the camera app, which may push this one out of memory.
    var taking by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        taking?.takeIf { taken }?.let { viewModel.addPhotos(listOf(it), date) }
        taking = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { chosen ->
        if (chosen.isNotEmpty()) viewModel.addPhotos(chosen, date)
    }

    SectionHeader("Photos")
    Column(Modifier.onSheet().fillMaxWidth()) {
        if (photos.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(start = SheetMargin, end = SheetMargin, top = SheetMargin),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(photos, key = { it.id }) { photo ->
                    Thumbnail(photo, viewModel.photoFile(photo), Modifier.animateItem().size(112.dp)) { onOpen(photo) }
                }
            }
        }
        Row(Modifier.padding(4.dp)) {
            QuietButton("Take photo") {
                val target = context.newCameraFile()
                taking = target
                try {
                    camera.launch(target)
                } catch (_: ActivityNotFoundException) {
                    taking = null
                    Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
                }
            }
            QuietButton("Choose photos") {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
    }
}

private fun Context.newCameraFile(): Uri {
    val folder = File(cacheDir, "camera").apply { mkdirs() }
    return FileProvider.getUriForFile(this, "$packageName.files", File(folder, "${System.currentTimeMillis()}.jpg"))
}

@Composable
private fun Thumbnail(photo: SitePhoto, file: File, modifier: Modifier, onClick: () -> Unit) {
    AsyncImage(
        model = file,
        contentDescription = photo.description,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(Neev.colors.sheet)
            .clickable(role = Role.Button, onClick = onClick)
    )
}

/** Every photo of the project, grouped by day. */
@Composable
fun PhotosScreen(
    projectId: String,
    onBack: () -> Unit,
    onOpenPhoto: (String) -> Unit,
    viewModel: ProjectViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    Scaffold(topBar = { AppBar(loaded?.project?.name.orEmpty(), onBack) }) { padding ->
        val days = loaded?.photos?.groupBy { it.date } ?: return@Scaffold
        if (days.isEmpty()) {
            Column(Modifier.padding(padding)) {
                PageTitle("Site", "Photos")
                EmptyNote("No photos yet. Add them from the daily report.")
            }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 108.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = BlockMargin, end = BlockMargin, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { PageTitle("Site", "Photos", inset = 8.dp) }
            days.forEach { (date, photos) ->
                item(key = date.toEpochDay(), span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        date.asText(),
                        Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(photos, key = { it.id }) { photo ->
                    Thumbnail(photo, viewModel.photoFile(photo), Modifier.animateItem().fillMaxWidth().aspectRatio(1f)) {
                        onOpenPhoto(photo.id)
                    }
                }
            }
        }
    }
}

/** One photo at full size. Swiping moves through the rest of the project's photos. */
@Composable
fun PhotoScreen(
    projectId: String,
    photoId: String,
    onBack: () -> Unit,
    viewModel: ProjectViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val photos = loaded?.photos ?: return
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.id == photoId }.coerceAtLeast(0)) { photos.size }
    // Deleting the last one leaves the pager a page too far until it settles.
    val index = pager.currentPage.coerceAtMost(photos.lastIndex)
    val photo = photos[index]
    var zoomed by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AppBar("${index + 1} of ${photos.size}", onBack) {
                BarButton("Delete") { deleting = true }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                userScrollEnabled = !zoomed,
                pageSpacing = 12.dp,
                key = { photos.getOrNull(it)?.id ?: it }
            ) { page ->
                photos.getOrNull(page)?.let { shown ->
                    ZoomablePhoto(shown, viewModel.photoFile(shown), active = page == index) { zoomed = it }
                }
            }
            Column(Modifier.navigationBarsPadding().padding(top = 12.dp, bottom = 8.dp)) {
                Text(
                    photo.date.asText(),
                    Modifier.padding(horizontal = PageMargin),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Neev.colors.inkSoft
                )
                if (photo.caption.isNotBlank()) Text(photo.caption, Modifier.padding(horizontal = PageMargin))
                QuietButton(
                    if (photo.caption.isBlank()) "Add a caption" else "Edit caption",
                    Modifier.padding(start = 8.dp)
                ) { editing = true }
            }
        }
    }
    if (editing) CaptionForm(photo, onSave = viewModel::save, onDismiss = { editing = false })
    if (deleting) {
        ConfirmDelete(
            action = "Delete photo",
            warning = "This can't be undone.",
            onConfirm = { zoomed = false; viewModel.delete(photo) },
            onDismiss = { deleting = false }
        )
    }
}

/** Pinch or double tap to zoom, drag to look around. Goes back to full size once swiped away. */
@Composable
private fun ZoomablePhoto(photo: SitePhoto, file: File, active: Boolean, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun show(newScale: Float, newOffset: Offset) {
        scale = newScale.coerceIn(1f, MAX_ZOOM)
        val reachX = size.width * (scale - 1) / 2
        val reachY = size.height * (scale - 1) / 2
        offset = Offset(newOffset.x.coerceIn(-reachX, reachX), newOffset.y.coerceIn(-reachY, reachY))
        onZoomed(scale > 1f)
    }
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    val gestures = rememberTransformableState { zoom, pan, _ -> show(scale * zoom, offset + pan) }
    AsyncImage(
        model = file,
        contentDescription = photo.description,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { show(if (scale > 1f) 1f else TAP_ZOOM, Offset.Zero) })
            }
            .transformable(gestures, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    )
}

@Composable
private fun CaptionForm(photo: SitePhoto, onSave: (SitePhoto) -> Unit, onDismiss: () -> Unit) {
    var caption by rememberSaveable { mutableStateOf(photo.caption) }
    FormSheet(
        title = "Caption",
        canSave = true,
        onSave = { close ->
            onSave(photo.copy(caption = caption.trim()))
            close()
        },
        onDismiss = onDismiss
    ) { TextInput(caption, { caption = it }, "What the photo shows", singleLine = false) }
}
