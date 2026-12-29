package com.example.ui.reader

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.PageDimension
import com.example.core.PdfSession
import com.example.data.PdfDocumentItem
import com.example.data.ReaderScrollMode
import com.example.ui.theme.LocalAliPdfColors
import com.example.ui.viewmodel.ReaderErrorKind
import com.example.ui.viewmodel.ReaderUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Warm low-light inversion filter for comfortable Night Mode PDF reading
private val NightModeColorFilter: ColorFilter by lazy {
    val matrix = ColorMatrix(
        floatArrayOf(
            -0.88f, 0f, 0f, 0f, 232f,
            0f, -0.86f, 0f, 0f, 224f,
            0f, 0f, -0.82f, 0f, 214f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    ColorFilter.colorMatrix(matrix)
}

@Composable
fun PdfReaderScreen(
    uiState: ReaderUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onRetry: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onToggleScrollMode: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onShare: (PdfDocumentItem) -> Unit
) {
    BackHandler { onBack() }

    val extendedColors = LocalAliPdfColors.current

    when (uiState) {
        ReaderUiState.Idle -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(extendedColors.readerDesk)
            )
        }

        is ReaderUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(
                            if (uiState.isDecrypting) R.string.reader_decrypting else R.string.reader_loading
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = uiState.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        }

        is ReaderUiState.PasswordRequired -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                PasswordPromptDialog(
                    fileName = uiState.item.displayName,
                    isRetry = uiState.isRetry,
                    onSubmit = onSubmitPassword,
                    onCancel = onBack
                )
            }
        }

        is ReaderUiState.Error -> {
            ReaderErrorScreen(
                fileName = uiState.displayName,
                kind = uiState.kind,
                onRetry = onRetry,
                onClose = onBack
            )
        }

        is ReaderUiState.Ready -> {
            PdfReadyContent(
                state = uiState,
                snackbarHostState = snackbarHostState,
                onBack = onBack,
                onPageChanged = onPageChanged,
                onToggleScrollMode = onToggleScrollMode,
                onToggleNightMode = onToggleNightMode,
                onToggleFavorite = onToggleFavorite,
                onSaveToLibrary = onSaveToLibrary,
                onShare = { onShare(uiState.item) }
            )
        }
    }
}

@Composable
private fun PdfReadyContent(
    state: ReaderUiState.Ready,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onToggleScrollMode: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onShare: () -> Unit
) {
    val extendedColors = LocalAliPdfColors.current
    val scope = rememberCoroutineScope()
    var showChrome by remember { mutableStateOf(true) }
    var showJumpDialog by remember { mutableStateOf(false) }

    // Shared zoom/pan state across the viewer canvas
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var settledZoom by remember { mutableFloatStateOf(1f) }

    // Debounce settled zoom so visible pages re-render at sharp resolution after gesture finishes
    LaunchedEffect(scale) {
        if (scale <= 1.05f) {
            settledZoom = 1f
        } else {
            delay(220)
            settledZoom = scale
        }
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.initialPage)
    val pagerState = rememberPagerState(
        initialPage = state.initialPage,
        pageCount = { state.pageCount }
    )

    // Show subtle resumed snackbar once if opened past page 1
    val resumedMsg = state.resumedFromPage?.let { stringResource(R.string.reader_resumed_snackbar, it) }
    LaunchedEffect(state.item.uriString) {
        if (resumedMsg != null) {
            snackbarHostState.showSnackbar(resumedMsg)
        }
    }

    // Track current visible page depending on mode
    val activeVerticalPage by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val center = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visibleItems.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - center)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    var isSyncingScrollMode by remember { mutableStateOf(false) }

    LaunchedEffect(state.scrollMode, activeVerticalPage) {
        if (state.scrollMode == ReaderScrollMode.VERTICAL && !isSyncingScrollMode) {
            onPageChanged(activeVerticalPage)
        }
    }

    LaunchedEffect(state.scrollMode, pagerState.currentPage) {
        if (state.scrollMode == ReaderScrollMode.HORIZONTAL && !isSyncingScrollMode) {
            onPageChanged(pagerState.currentPage)
        }
    }

    // Sync scroll positions when toggling between vertical & horizontal modes
    LaunchedEffect(state.scrollMode) {
        isSyncingScrollMode = true
        val target = state.currentPage.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        scale = 1f
        offset = Offset.Zero
        settledZoom = 1f
        if (state.scrollMode == ReaderScrollMode.VERTICAL) {
            listState.scrollToItem(target)
        } else {
            pagerState.scrollToPage(target)
        }
        isSyncingScrollMode = false
    }

    val deskColor = if (state.nightMode) Color(0xFF100E0C) else extendedColors.readerDesk

    Scaffold(
        containerColor = deskColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clipToBounds()
        ) {
            val density = LocalDensity.current
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val horizontalPadPx = with(density) { 12.dp.toPx() }
            val basePageWidthPx = (containerWidthPx - horizontalPadPx * 2f).toInt().coerceIn(320, 1440)

            val clampOffset: (Offset, Float) -> Offset = { candidate, currentScale ->
                val maxX = ((currentScale - 1f) * containerWidthPx) / 2f
                val maxY = ((currentScale - 1f) * containerHeightPx) / 2f
                Offset(
                    x = candidate.x.coerceIn(-maxX, maxX),
                    y = candidate.y.coerceIn(-maxY, maxY)
                )
            }

            // Reader content area with pinch-to-zoom, pan-when-zoomed, double-tap zoom, single-tap chrome toggle
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.4f
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val pointerCount = event.changes.count { it.pressed }

                                if (pointerCount >= 2 || scale > 1.02f) {
                                    val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                                    val newOffset = if (newScale > 1.02f) {
                                        clampOffset(offset + panChange, newScale)
                                    } else {
                                        Offset.Zero
                                    }
                                    if (pointerCount >= 2 || zoomChange != 1f || scale > 1.02f) {
                                        scale = newScale
                                        offset = newOffset
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            ) {
                if (state.scrollMode == ReaderScrollMode.VERTICAL) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reader_vertical_list"),
                        contentPadding = PaddingValues(
                            top = 76.dp,
                            bottom = 84.dp,
                            start = 12.dp,
                            end = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        userScrollEnabled = scale <= 1.05f
                    ) {
                        items(
                            count = state.pageCount,
                            key = { it }
                        ) { index ->
                            PdfPageView(
                                session = state.session,
                                pageIndex = index,
                                baseWidthPx = basePageWidthPx,
                                settledZoom = settledZoom,
                                isNearCurrent = kotlin.math.abs(index - state.currentPage) <= 1,
                                nightMode = state.nightMode,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reader_horizontal_pager"),
                        userScrollEnabled = scale <= 1.05f,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 72.dp),
                        pageSpacing = 12.dp
                    ) { index ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            PdfPageView(
                                session = state.session,
                                pageIndex = index,
                                baseWidthPx = basePageWidthPx,
                                settledZoom = settledZoom,
                                isNearCurrent = kotlin.math.abs(index - pagerState.currentPage) <= 1,
                                nightMode = state.nightMode,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Top floating reader bar
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("reader_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back)
                                )
                            }
                            Text(
                                text = state.item.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp)
                            )
                            IconButton(
                                onClick = onToggleScrollMode,
                                modifier = Modifier.testTag("reader_scroll_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (state.scrollMode == ReaderScrollMode.VERTICAL) {
                                        Icons.Filled.SwapHoriz
                                    } else {
                                        Icons.Filled.SwapVert
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_scroll_mode)
                                )
                            }
                            IconButton(
                                onClick = onToggleNightMode,
                                modifier = Modifier.testTag("reader_night_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (state.nightMode) {
                                        Icons.Filled.LightMode
                                    } else {
                                        Icons.Filled.DarkMode
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_night_mode),
                                    tint = if (state.nightMode) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            if (state.item.isPersistable) {
                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier.testTag("reader_favorite_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.item.isFavorite) {
                                            Icons.Filled.Favorite
                                        } else {
                                            Icons.Outlined.FavoriteBorder
                                        },
                                        contentDescription = stringResource(
                                            R.string.cd_favorite_toggle,
                                            state.item.displayName
                                        ),
                                        tint = if (state.item.isFavorite) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.testTag("reader_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.action_share)
                                )
                            }
                        }
                    }

                    // "Save to library" banner for non-persistable ACTION_VIEW URIs
                    if (state.showSaveToLibraryBanner) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BookmarkAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.save_to_library_banner),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = onSaveToLibrary,
                                    enabled = !state.isSavingToLibrary,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("save_to_library_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_save_to_library),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom floating page number indicator pill (always accessible, opens Jump to Page)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (showChrome) 0.96f else 0.78f),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .testTag("page_indicator_pill")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showJumpDialog = true }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.reader_page_indicator,
                            state.currentPage + 1,
                            state.pageCount
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (showChrome) {
                        Text(
                            text = "·",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                if (state.scrollMode == ReaderScrollMode.VERTICAL) {
                                    R.string.reader_scroll_vertical
                                } else {
                                    R.string.reader_scroll_horizontal
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        JumpToPageDialog(
            pageCount = state.pageCount,
            currentPage = state.currentPage + 1,
            onDismiss = { showJumpDialog = false },
            onJump = { targetPageOneBased ->
                val targetIndex = (targetPageOneBased - 1).coerceIn(0, state.pageCount - 1)
                showJumpDialog = false
                onPageChanged(targetIndex)
                scope.launch {
                    if (state.scrollMode == ReaderScrollMode.VERTICAL) {
                        listState.scrollToItem(targetIndex)
                    } else {
                        pagerState.scrollToPage(targetIndex)
                    }
                }
            }
        )
    }
}

@Composable
private fun PdfPageView(
    session: PdfSession,
    pageIndex: Int,
    baseWidthPx: Int,
    settledZoom: Float,
    isNearCurrent: Boolean,
    nightMode: Boolean,
    modifier: Modifier = Modifier
) {
    var dimension by remember(session, pageIndex) { mutableStateOf(PageDimension(612, 792)) }
    var baseBitmap by remember(session, pageIndex) { mutableStateOf(session.getCachedBasePage(pageIndex)) }
    var highResBitmap by remember(session, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(session, pageIndex, baseWidthPx) {
        dimension = session.getPageDimension(pageIndex)
        baseBitmap = session.renderBasePage(pageIndex, baseWidthPx)
    }

    // Re-render visible page at higher resolution after zoom settles; release when zoomed out
    LaunchedEffect(session, pageIndex, baseWidthPx, settledZoom, isNearCurrent) {
        if (settledZoom > 1.25f && isNearCurrent) {
            highResBitmap = session.renderHighResPage(pageIndex, baseWidthPx, settledZoom)
        } else {
            highResBitmap = null
        }
    }

    DisposableEffect(session, pageIndex) {
        onDispose {
            highResBitmap = null
        }
    }

    val aspect = remember(dimension) {
        (dimension.width.toFloat() / dimension.height.coerceAtLeast(1).toFloat())
            .coerceIn(0.4f, 2.2f)
    }

    val activeBitmap = highResBitmap ?: baseBitmap

    Box(
        modifier = modifier
            .aspectRatio(aspect)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(4.dp))
            .background(if (nightMode) Color(0xFF1D1A18) else Color.White),
        contentAlignment = Alignment.Center
    ) {
        if (activeBitmap != null && !activeBitmap.isRecycled) {
            Image(
                bitmap = activeBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_pdf_page, pageIndex + 1),
                contentScale = ContentScale.Fit,
                colorFilter = if (nightMode) NightModeColorFilter else null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun PasswordPromptDialog(
    fileName: String,
    isRetry: Boolean,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var emptyError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.password_message, fileName),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        emptyError = false
                    },
                    label = { Text(stringResource(R.string.password_hint)) },
                    singleLine = true,
                    isError = emptyError || isRetry,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    supportingText = {
                        when {
                            emptyError -> Text(stringResource(R.string.password_empty))
                            isRetry -> Text(stringResource(R.string.password_wrong))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password.isEmpty()) {
                        emptyError = true
                    } else {
                        onSubmit(password)
                    }
                },
                modifier = Modifier.testTag("password_unlock_button")
            ) {
                Text(stringResource(R.string.password_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun JumpToPageDialog(
    pageCount: Int,
    currentPage: Int,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit
) {
    var text by remember { mutableStateOf(currentPage.toString()) }
    var isInvalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reader_jump_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { value ->
                    if (value.all { it.isDigit() }) {
                        text = value
                        isInvalid = false
                    }
                },
                label = { Text(stringResource(R.string.reader_jump_hint, pageCount)) },
                singleLine = true,
                isError = isInvalid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = {
                    if (isInvalid) {
                        Text(stringResource(R.string.reader_jump_invalid, pageCount))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("jump_page_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val number = text.toIntOrNull()
                    if (number != null && number in 1..pageCount) {
                        onJump(number)
                    } else {
                        isInvalid = true
                    }
                },
                modifier = Modifier.testTag("jump_page_go_button")
            ) {
                Text(stringResource(R.string.reader_jump_go))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun ReaderErrorScreen(
    fileName: String,
    kind: ReaderErrorKind,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val (titleRes, messageRes) = when (kind) {
        ReaderErrorKind.CORRUPT -> R.string.error_corrupt_title to R.string.error_corrupt_message
        ReaderErrorKind.ACCESS_DENIED -> R.string.error_access_title to R.string.error_access_message
        ReaderErrorKind.OUT_OF_MEMORY -> R.string.error_corrupt_title to R.string.error_out_of_memory
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = fileName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("error_close_button")
                ) {
                    Text(stringResource(R.string.action_close))
                }
                Button(
                    onClick = onRetry,
                    modifier = Modifier.testTag("error_retry_button")
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}
