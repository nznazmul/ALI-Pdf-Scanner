package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.NetworkMonitor
import com.example.core.ScanCoordinator
import com.example.core.StoragePermissions
import com.example.core.UriFileOps
import com.example.data.PdfDocumentItem
import com.example.ui.home.BottomNavTab
import com.example.ui.home.HomeScreen
import com.example.ui.home.OfflinePromptDialog
import com.example.ui.home.StorageRationaleDialog
import com.example.ui.info.AboutScreen
import com.example.ui.info.PrivacyPolicyScreen
import com.example.ui.info.TermsScreen
import com.example.ui.merge.MergePdfScreen
import com.example.ui.onboarding.OnboardingTourScreen
import com.example.ui.reader.PdfReaderScreen
import com.example.ui.scanner.CameraXScanScreen
import com.example.ui.scanner.IdCardScanScreen
import com.example.ui.scanner.ImageToTextScreen
import com.example.ui.scanner.ImagesToPdfScreen
import com.example.ui.scanner.SavedPdfDialog
import com.example.ui.split.SplitPdfScreen
import com.example.ui.theme.AliPdfTheme
import com.example.ui.viewmodel.CameraScanViewModel
import com.example.ui.viewmodel.IdCardViewModel
import com.example.ui.viewmodel.ImagesToPdfViewModel
import com.example.ui.viewmodel.LibraryMessage
import com.example.ui.viewmodel.LibraryTab
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.MergeViewModel
import com.example.ui.viewmodel.OcrViewModel
import com.example.ui.viewmodel.ReaderEvent
import com.example.ui.viewmodel.ReaderViewModel
import com.example.ui.viewmodel.SplitViewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch

private sealed interface AppDestination {
    data object Home : AppDestination
    data object Reader : AppDestination
    data object MergePdf : AppDestination
    data object SplitPdf : AppDestination
    data object CameraXFallback : AppDestination
    data object IdCardScan : AppDestination
    data object ImageToText : AppDestination
    data object ImagesToPdf : AppDestination
    data object PrivacyPolicy : AppDestination
    data object Terms : AppDestination
    data object About : AppDestination
}

private enum class SingleScanTarget {
    ID_CARD_FRONT,
    ID_CARD_BACK,
    OCR
}

class MainActivity : AppCompatActivity() {

    private var pendingExternalUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        extractPdfUri(intent)?.let { pendingExternalUri.value = it }

        val appContainer = (application as AliPdfApp).container
        // Run UMP consent update BEFORE initializing/loading ads.
        // Inside ConsentAndAdsManager, canRequestAds() is checked even if update fails.
        appContainer.consentAndAdsManager.gatherConsentAndInitialize(this)

        setContent {
            val libraryViewModel: LibraryViewModel = viewModel()
            val readerViewModel: ReaderViewModel = viewModel()
            val mergeViewModel: MergeViewModel = viewModel()
            val splitViewModel: SplitViewModel = viewModel()
            val cameraScanViewModel: CameraScanViewModel = viewModel()
            val idCardViewModel: IdCardViewModel = viewModel()
            val ocrViewModel: OcrViewModel = viewModel()
            val imagesToPdfViewModel: ImagesToPdfViewModel = viewModel()

            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
            val readerState by readerViewModel.uiState.collectAsStateWithLifecycle()
            val mergeState by mergeViewModel.uiState.collectAsStateWithLifecycle()
            val splitState by splitViewModel.uiState.collectAsStateWithLifecycle()
            val cameraScanState by cameraScanViewModel.uiState.collectAsStateWithLifecycle()
            val idCardState by idCardViewModel.uiState.collectAsStateWithLifecycle()
            val ocrState by ocrViewModel.uiState.collectAsStateWithLifecycle()
            val imagesToPdfState by imagesToPdfViewModel.uiState.collectAsStateWithLifecycle()
            val canRequestAds by appContainer.consentAndAdsManager.canRequestAds.collectAsStateWithLifecycle()
            val isPrivacyOptionsRequired by appContainer.consentAndAdsManager.isPrivacyOptionsRequired.collectAsStateWithLifecycle()
            val isOnline by appContainer.networkMonitor.isOnline.collectAsStateWithLifecycle()

            var destination by remember { mutableStateOf<AppDestination>(AppDestination.Home) }
            var activeBottomTab by remember { mutableStateOf(BottomNavTab.HOME) }
            var lastHomeFilter by remember { mutableStateOf(LibraryTab.ALL) }
            var showStorageRationale by remember { mutableStateOf(false) }
            var showTourReplay by remember { mutableStateOf(false) }
            var offlineDismissedForOutage by remember { mutableStateOf(false) }
            var pendingSingleScanTarget by remember { mutableStateOf<SingleScanTarget?>(null) }
            var pendingGalleryIdSide by remember { mutableStateOf<SingleScanTarget?>(null) }
            var cameraXSingleMode by remember { mutableStateOf(false) }
            var cameraXReturnDest by remember { mutableStateOf<AppDestination>(AppDestination.Home) }
            var mlKitSavedDialogDoc by remember { mutableStateOf<PdfDocumentItem?>(null) }
            var isLaunchingScanner by remember { mutableStateOf(false) }

            // Reset offline dialog dismissal latch once internet returns
            LaunchedEffect(isOnline) {
                if (isOnline) {
                    offlineDismissedForOutage = false
                }
            }

            val homeSnackbar = remember { SnackbarHostState() }
            val readerSnackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            val currentLanguageTag = remember(AppCompatDelegate.getApplicationLocales()) {
                val locales = AppCompatDelegate.getApplicationLocales()
                if (locales.isEmpty) "" else locales.get(0)?.language.orEmpty()
            }

            // Refresh library and network state whenever app returns to foreground
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        libraryViewModel.refreshLibrary()
                        appContainer.networkMonitor.refreshNow()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // ML Kit multi-page Document Scanner launcher (zero camera permission)
            val mlKitMultiScanLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { activityResult ->
                isLaunchingScanner = false
                if (activityResult.resultCode == Activity.RESULT_OK) {
                    val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
                    if (scanResult != null) {
                        scope.launch {
                            val saved = ScanCoordinator.saveMlKitPdfResult(this@MainActivity, scanResult)
                            if (saved != null) {
                                libraryViewModel.registerScannedDocument(saved)
                                mlKitSavedDialogDoc = saved
                            } else {
                                homeSnackbar.showSnackbar(getString(R.string.scan_save_failed))
                            }
                        }
                    }
                }
            }

            // ML Kit single-page launcher (ID Card Front/Back & OCR)
            val mlKitSinglePageLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { activityResult ->
                isLaunchingScanner = false
                val target = pendingSingleScanTarget
                pendingSingleScanTarget = null
                if (activityResult.resultCode == Activity.RESULT_OK && target != null) {
                    val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
                    val firstPageUri = scanResult?.pages?.firstOrNull()?.imageUri
                    if (firstPageUri != null) {
                        when (target) {
                            SingleScanTarget.ID_CARD_FRONT -> idCardViewModel.setFrontUri(firstPageUri.toString())
                            SingleScanTarget.ID_CARD_BACK -> idCardViewModel.setBackUri(firstPageUri.toString())
                            SingleScanTarget.OCR -> ocrViewModel.processImageUri(firstPageUri)
                        }
                    }
                }
            }

            // Unified scanner trigger: ML Kit primary, automatic CameraX fallback when unavailable
            val startFullDocumentScan: () -> Unit = {
                if (!isLaunchingScanner) {
                    isLaunchingScanner = true
                    val options = ScanCoordinator.buildScannerOptions(
                        pageLimit = 50,
                        allowGalleryImport = true,
                        includePdf = true,
                        includeJpeg = false
                    )
                    ScanCoordinator.getStartScanIntentSender(
                        activity = this@MainActivity,
                        options = options,
                        onReady = { intentSender ->
                            runCatching {
                                mlKitMultiScanLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }.onFailure {
                                isLaunchingScanner = false
                                cameraScanViewModel.clearSession()
                                cameraXSingleMode = false
                                cameraXReturnDest = AppDestination.Home
                                destination = AppDestination.CameraXFallback
                            }
                        },
                        onFailure = {
                            isLaunchingScanner = false
                            cameraScanViewModel.clearSession()
                            cameraXSingleMode = false
                            cameraXReturnDest = AppDestination.Home
                            destination = AppDestination.CameraXFallback
                        }
                    )
                }
            }

            val startSinglePageScan: (SingleScanTarget, AppDestination) -> Unit = { target, returnDest ->
                if (!isLaunchingScanner) {
                    isLaunchingScanner = true
                    pendingSingleScanTarget = target
                    val options = ScanCoordinator.buildScannerOptions(
                        pageLimit = 1,
                        allowGalleryImport = true,
                        includePdf = false,
                        includeJpeg = true
                    )
                    ScanCoordinator.getStartScanIntentSender(
                        activity = this@MainActivity,
                        options = options,
                        onReady = { intentSender ->
                            runCatching {
                                mlKitSinglePageLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }.onFailure {
                                isLaunchingScanner = false
                                cameraScanViewModel.clearSession()
                                cameraXSingleMode = true
                                cameraXReturnDest = returnDest
                                destination = AppDestination.CameraXFallback
                            }
                        },
                        onFailure = {
                            isLaunchingScanner = false
                            cameraScanViewModel.clearSession()
                            cameraXSingleMode = true
                            cameraXReturnDest = returnDest
                            destination = AppDestination.CameraXFallback
                        }
                    )
                }
            }

            // Zero-permission Android Photo Pickers
            val idCardPhotoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri: Uri? ->
                val target = pendingGalleryIdSide
                pendingGalleryIdSide = null
                if (uri != null && target != null) {
                    when (target) {
                        SingleScanTarget.ID_CARD_FRONT -> idCardViewModel.setFrontUri(uri.toString())
                        SingleScanTarget.ID_CARD_BACK -> idCardViewModel.setBackUri(uri.toString())
                        SingleScanTarget.OCR -> ocrViewModel.processImageUri(uri)
                    }
                }
            }

            val ocrPhotoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri: Uri? ->
                if (uri != null) {
                    ocrViewModel.processImageUri(uri)
                }
            }

            val imagesToPdfPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) {
                    imagesToPdfViewModel.addPickedUris(uris)
                }
            }

            // System PDF file picker launcher (zero-permission SAF fallback)
            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    scope.launch {
                        val item = libraryViewModel.preparePickedDocument(uri)
                        readerViewModel.openDocument(item)
                        destination = AppDestination.Reader
                    }
                }
            }

            val mergeMultiPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) {
                    mergeViewModel.addPickedUris(uris)
                }
            }

            val splitPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    splitViewModel.selectPickedUri(uri)
                }
            }

            val legacyPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                libraryViewModel.refreshLibrary()
            }

            val manageAllFilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                libraryViewModel.refreshLibrary()
            }

            // Handle ACTION_VIEW PDFs launched from other apps
            val externalUri = pendingExternalUri.value
            LaunchedEffect(externalUri) {
                if (externalUri != null) {
                    pendingExternalUri.value = null
                    readerViewModel.openExternalUri(externalUri)
                    destination = AppDestination.Reader
                }
            }

            // Snackbar messages on Home
            LaunchedEffect(Unit) {
                libraryViewModel.messages.collect { message ->
                    val res = when (message) {
                        LibraryMessage.RENAME_SUCCESS -> R.string.rename_success
                        LibraryMessage.RENAME_FAILED -> R.string.rename_failed
                        LibraryMessage.RENAME_UNSUPPORTED -> R.string.rename_unsupported
                        LibraryMessage.DELETE_SUCCESS -> R.string.delete_success
                        LibraryMessage.DELETE_FAILED -> R.string.delete_failed
                        LibraryMessage.DELETE_UNSUPPORTED -> R.string.delete_unsupported
                        LibraryMessage.FAVORITE_ADDED -> R.string.favorite_added
                        LibraryMessage.FAVORITE_REMOVED -> R.string.favorite_removed
                        LibraryMessage.SHARE_FAILED -> R.string.share_failed
                    }
                    homeSnackbar.showSnackbar(getString(res))
                }
            }

            LaunchedEffect(Unit) {
                readerViewModel.events.collect { event ->
                    val res = when (event) {
                        ReaderEvent.SAVED_TO_LIBRARY -> {
                            libraryViewModel.refreshLibrary()
                            R.string.save_to_library_success
                        }
                        ReaderEvent.SAVE_FAILED -> R.string.save_to_library_failed
                        ReaderEvent.FAVORITE_ADDED -> R.string.favorite_added
                        ReaderEvent.FAVORITE_REMOVED -> R.string.favorite_removed
                        ReaderEvent.SHARE_FAILED -> R.string.share_failed
                    }
                    readerSnackbar.showSnackbar(getString(res))
                }
            }

            val shareItem: (PdfDocumentItem) -> Unit = { item ->
                scope.launch {
                    val shareIntent = UriFileOps.buildShareIntent(this@MainActivity, item)
                    if (shareIntent != null) {
                        runCatching {
                            startActivity(
                                Intent.createChooser(shareIntent, getString(R.string.share_chooser_title))
                            )
                        }.onFailure {
                            homeSnackbar.showSnackbar(getString(R.string.share_failed))
                        }
                    } else {
                        homeSnackbar.showSnackbar(getString(R.string.share_failed))
                    }
                }
            }

            val shareItems: (List<PdfDocumentItem>) -> Unit = { items ->
                scope.launch {
                    val shareIntent = UriFileOps.buildMultiShareIntent(this@MainActivity, items)
                    if (shareIntent != null) {
                        runCatching {
                            startActivity(
                                Intent.createChooser(shareIntent, getString(R.string.share_chooser_title))
                            )
                        }.onFailure {
                            homeSnackbar.showSnackbar(getString(R.string.share_failed))
                        }
                    } else {
                        homeSnackbar.showSnackbar(getString(R.string.share_failed))
                    }
                }
            }

            val openPrivacyOptions: () -> Unit = {
                appContainer.consentAndAdsManager.showPrivacyOptionsForm(this@MainActivity) {
                    scope.launch {
                        homeSnackbar.showSnackbar(getString(R.string.consent_form_error))
                    }
                }
            }

            val openGooglePrivacyPolicy: () -> Unit = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://policies.google.com/privacy"))
                runCatching { startActivity(intent) }.onFailure {
                    scope.launch {
                        homeSnackbar.showSnackbar(getString(R.string.privacy_browser_error))
                    }
                }
            }

            val launchLanguageChange: (String) -> Unit = { tag ->
                val locales = if (tag.isBlank()) {
                    LocaleListCompat.getEmptyLocaleList()
                } else {
                    LocaleListCompat.forLanguageTags(tag)
                }
                AppCompatDelegate.setApplicationLocales(locales)
            }

            val openSavedDocumentInReader: (PdfDocumentItem) -> Unit = { item ->
                mlKitSavedDialogDoc = null
                libraryViewModel.refreshLibrary()
                readerViewModel.openDocument(item)
                destination = AppDestination.Reader
            }

            AliPdfTheme(themeMode = libraryState.prefs.themeMode) {
                val showingOnboarding = libraryState.prefsLoaded &&
                    (!libraryState.prefs.hasCompletedOnboarding || showTourReplay)

                if (!libraryState.prefsLoaded) {
                    // Brief empty background while DataStore loads to prevent any welcome/Home flicker
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else if (showingOnboarding) {
                    OnboardingTourScreen(
                        isReplay = showTourReplay,
                        onFinish = {
                            if (showTourReplay) {
                                showTourReplay = false
                            } else {
                                libraryViewModel.markOnboardingCompleted()
                            }
                        }
                    )
                } else {
                    when (destination) {
                    AppDestination.Home -> {
                        if (activeBottomTab != BottomNavTab.HOME) {
                            BackHandler {
                                activeBottomTab = BottomNavTab.HOME
                                libraryViewModel.selectTab(lastHomeFilter)
                            }
                        }

                        HomeScreen(
                            activeBottomTab = activeBottomTab,
                            uiState = libraryState,
                            thumbnailCache = libraryViewModel.thumbnailCache,
                            canRequestAds = canRequestAds,
                            isPrivacyOptionsRequired = isPrivacyOptionsRequired,
                            currentLanguageTag = currentLanguageTag,
                            snackbarHostState = homeSnackbar,
                            onBottomTabSelected = { tab ->
                                activeBottomTab = tab
                                when (tab) {
                                    BottomNavTab.HOME -> libraryViewModel.selectTab(lastHomeFilter)
                                    BottomNavTab.FAVORITES -> libraryViewModel.selectTab(LibraryTab.FAVORITES)
                                    BottomNavTab.TOOLS -> Unit
                                }
                            },
                            onHomeFilterSelected = { filter ->
                                lastHomeFilter = filter
                                libraryViewModel.selectTab(filter)
                            },
                            onSearchChanged = libraryViewModel::updateSearchQuery,
                            onSortChanged = libraryViewModel::setSort,
                            onRefresh = libraryViewModel::refreshLibrary,
                            onOpenDocument = { doc ->
                                readerViewModel.openDocument(doc)
                                destination = AppDestination.Reader
                            },
                            onOpenFilePicker = {
                                filePickerLauncher.launch(arrayOf("application/pdf"))
                            },
                            onRequestStorageAccess = { showStorageRationale = true },
                            onToggleFavorite = libraryViewModel::toggleFavorite,
                            onShareDocument = shareItem,
                            onRenameDocument = libraryViewModel::renameDocument,
                            onDeleteDocument = libraryViewModel::deleteDocument,
                            onThemeModeChange = libraryViewModel::setThemeMode,
                            onLanguageChange = launchLanguageChange,
                            onOpenPrivacyOptions = openPrivacyOptions,
                            onOpenPrivacyPolicy = { destination = AppDestination.PrivacyPolicy },
                            onOpenTerms = { destination = AppDestination.Terms },
                            onOpenAbout = { destination = AppDestination.About },
                            onScanToPdf = startFullDocumentScan,
                            onOpenIdCard = {
                                idCardViewModel.reset()
                                destination = AppDestination.IdCardScan
                            },
                            onOpenOcr = {
                                ocrViewModel.reset()
                                destination = AppDestination.ImageToText
                            },
                            onOpenImagesToPdf = {
                                imagesToPdfViewModel.reset()
                                destination = AppDestination.ImagesToPdf
                            },
                            onOpenMergePdf = {
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.MergePdf
                            },
                            onOpenSplitPdf = {
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.SplitPdf
                            },
                            onReplayTour = {
                                showTourReplay = true
                            }
                        )
                    }

                    AppDestination.CameraXFallback -> {
                        CameraXScanScreen(
                            uiState = cameraScanState,
                            singleCaptureOnly = cameraXSingleMode,
                            getSessionDir = cameraScanViewModel::getOrCreateSessionDir,
                            onPageCaptured = cameraScanViewModel::addCapturedFile,
                            onOpenReview = cameraScanViewModel::openReview,
                            onBackToCamera = cameraScanViewModel::backToCamera,
                            onSelectPage = cameraScanViewModel::selectPage,
                            onRotateSelected = cameraScanViewModel::rotateSelected,
                            onFilterSelected = cameraScanViewModel::setFilterForSelected,
                            onCropChanged = cameraScanViewModel::updateCropForSelected,
                            onMoveSelected = cameraScanViewModel::moveSelected,
                            onRemovePage = cameraScanViewModel::removePage,
                            onOutputNameChanged = cameraScanViewModel::updateOutputName,
                            onSavePdf = cameraScanViewModel::saveAsPdf,
                            onSingleCapturedUri = { uri ->
                                val target = pendingSingleScanTarget
                                pendingSingleScanTarget = null
                                when (target) {
                                    SingleScanTarget.ID_CARD_FRONT -> idCardViewModel.setFrontUri(uri.toString())
                                    SingleScanTarget.ID_CARD_BACK -> idCardViewModel.setBackUri(uri.toString())
                                    SingleScanTarget.OCR -> ocrViewModel.processImageUri(uri)
                                    null -> Unit
                                }
                                destination = cameraXReturnDest
                            },
                            onPickedGalleryUris = { uris ->
                                cameraScanViewModel.addPickedUris(uris)
                                cameraScanViewModel.openReview()
                            },
                            onOpenSaved = { item ->
                                cameraScanViewModel.clearSession()
                                openSavedDocumentInReader(item)
                            },
                            onShareSaved = shareItem,
                            onDoneAfterSave = {
                                cameraScanViewModel.clearSession()
                                libraryViewModel.refreshLibrary()
                                activeBottomTab = BottomNavTab.HOME
                                lastHomeFilter = LibraryTab.SCANNED
                                libraryViewModel.selectTab(LibraryTab.SCANNED)
                                destination = AppDestination.Home
                            },
                            onClose = {
                                if (cameraXSingleMode) {
                                    pendingSingleScanTarget = null
                                } else {
                                    cameraScanViewModel.clearSession()
                                }
                                destination = cameraXReturnDest
                            }
                        )
                    }

                    AppDestination.IdCardScan -> {
                        IdCardScanScreen(
                            uiState = idCardState,
                            onScanFront = { startSinglePageScan(SingleScanTarget.ID_CARD_FRONT, AppDestination.IdCardScan) },
                            onPickFront = {
                                pendingGalleryIdSide = SingleScanTarget.ID_CARD_FRONT
                                idCardPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onScanBack = { startSinglePageScan(SingleScanTarget.ID_CARD_BACK, AppDestination.IdCardScan) },
                            onPickBack = {
                                pendingGalleryIdSide = SingleScanTarget.ID_CARD_BACK
                                idCardPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSwapSides = idCardViewModel::swapSides,
                            onStackedChanged = idCardViewModel::setStackedVertically,
                            onFilterChanged = idCardViewModel::setFilter,
                            onOutputNameChanged = idCardViewModel::updateOutputName,
                            onSavePdf = idCardViewModel::savePdf,
                            onOpenSaved = { item ->
                                idCardViewModel.reset()
                                openSavedDocumentInReader(item)
                            },
                            onShareSaved = shareItem,
                            onDoneAfterSave = {
                                idCardViewModel.reset()
                                libraryViewModel.refreshLibrary()
                                activeBottomTab = BottomNavTab.HOME
                                lastHomeFilter = LibraryTab.SCANNED
                                libraryViewModel.selectTab(LibraryTab.SCANNED)
                                destination = AppDestination.Home
                            },
                            onBack = {
                                idCardViewModel.reset()
                                destination = AppDestination.Home
                            }
                        )
                    }

                    AppDestination.ImageToText -> {
                        ImageToTextScreen(
                            uiState = ocrState,
                            onScanWithCamera = { startSinglePageScan(SingleScanTarget.OCR, AppDestination.ImageToText) },
                            onPickImage = {
                                ocrPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTextChanged = ocrViewModel::updateText,
                            onSaveAsPdf = ocrViewModel::saveAsPdf,
                            onOpenSaved = { item ->
                                ocrViewModel.reset()
                                openSavedDocumentInReader(item)
                            },
                            onShareSaved = shareItem,
                            onDoneAfterSave = {
                                ocrViewModel.reset()
                                libraryViewModel.refreshLibrary()
                                activeBottomTab = BottomNavTab.HOME
                                lastHomeFilter = LibraryTab.SCANNED
                                libraryViewModel.selectTab(LibraryTab.SCANNED)
                                destination = AppDestination.Home
                            },
                            onBack = {
                                ocrViewModel.reset()
                                destination = AppDestination.Home
                            }
                        )
                    }

                    AppDestination.ImagesToPdf -> {
                        ImagesToPdfScreen(
                            uiState = imagesToPdfState,
                            onPickImages = {
                                imagesToPdfPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onMoveUp = imagesToPdfViewModel::moveUp,
                            onMoveDown = imagesToPdfViewModel::moveDown,
                            onRotate = imagesToPdfViewModel::rotate,
                            onRemove = imagesToPdfViewModel::remove,
                            onPageSizeChanged = imagesToPdfViewModel::setPageSize,
                            onQualityChanged = imagesToPdfViewModel::setQuality,
                            onOutputNameChanged = imagesToPdfViewModel::updateOutputName,
                            onConvert = imagesToPdfViewModel::convertToPdf,
                            onOpenSaved = { item ->
                                imagesToPdfViewModel.reset()
                                openSavedDocumentInReader(item)
                            },
                            onShareSaved = shareItem,
                            onDoneAfterSave = {
                                imagesToPdfViewModel.reset()
                                libraryViewModel.refreshLibrary()
                                activeBottomTab = BottomNavTab.HOME
                                lastHomeFilter = LibraryTab.SCANNED
                                libraryViewModel.selectTab(LibraryTab.SCANNED)
                                destination = AppDestination.Home
                            },
                            onBack = {
                                imagesToPdfViewModel.reset()
                                destination = AppDestination.Home
                            }
                        )
                    }

                    AppDestination.SplitPdf -> {
                        SplitPdfScreen(
                            uiState = splitState,
                            libraryItems = libraryState.allLibraryItems,
                            thumbnailCache = splitViewModel.thumbnailCache,
                            onBack = {
                                splitViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.Home
                            },
                            onPickFromDevice = { splitPickerLauncher.launch(arrayOf("application/pdf")) },
                            onOpenLibraryPicker = {
                                libraryViewModel.refreshLibrary()
                                splitViewModel.openLibraryPicker()
                            },
                            onCloseLibraryPicker = splitViewModel::closeLibraryPicker,
                            onSelectLibraryItem = splitViewModel::selectLibraryItem,
                            onModeChanged = splitViewModel::setMode,
                            onRangeChanged = splitViewModel::updateRangeInput,
                            onQuickPreset = splitViewModel::applyQuickPreset,
                            onOutputPrefixChanged = splitViewModel::updateOutputPrefix,
                            onUnlockClick = { splitViewModel.promptPassword() },
                            onSubmitPassword = splitViewModel::submitPassword,
                            onStartSplit = splitViewModel::startSplit,
                            onCancelSplit = splitViewModel::cancelSplit,
                            onDismissDialog = splitViewModel::dismissDialog,
                            onOpenOutput = { item ->
                                splitViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                readerViewModel.openDocument(item)
                                destination = AppDestination.Reader
                            },
                            onShareOutputs = shareItems,
                            onDoneAfterSuccess = {
                                splitViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.Home
                            }
                        )
                    }

                    AppDestination.MergePdf -> {
                        MergePdfScreen(
                            uiState = mergeState,
                            libraryItems = libraryState.allLibraryItems,
                            thumbnailCache = mergeViewModel.thumbnailCache,
                            onBack = {
                                mergeViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.Home
                            },
                            onPickFromDevice = { mergeMultiPickerLauncher.launch(arrayOf("application/pdf")) },
                            onOpenLibraryPicker = {
                                libraryViewModel.refreshLibrary()
                                mergeViewModel.openLibraryPicker()
                            },
                            onCloseLibraryPicker = mergeViewModel::closeLibraryPicker,
                            onAddLibraryItems = mergeViewModel::addLibraryItems,
                            onMoveUp = mergeViewModel::moveUp,
                            onMoveDown = mergeViewModel::moveDown,
                            onRemoveItem = mergeViewModel::removeItem,
                            onClearQueue = mergeViewModel::clearQueue,
                            onUnlockItem = { id -> mergeViewModel.promptPasswordForItem(id) },
                            onSubmitPassword = mergeViewModel::submitPassword,
                            onStartMerge = mergeViewModel::startMergeFlow,
                            onConfirmMerge = mergeViewModel::confirmMerge,
                            onCancelMerge = mergeViewModel::cancelMerge,
                            onDismissDialog = mergeViewModel::dismissDialog,
                            onConsumeDuplicates = mergeViewModel::consumeDuplicateNotice,
                            onOpenMerged = { merged ->
                                mergeViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                readerViewModel.openDocument(merged)
                                destination = AppDestination.Reader
                            },
                            onShareMerged = shareItem,
                            onDoneAfterSuccess = {
                                mergeViewModel.clearSessionAndPasswords()
                                libraryViewModel.refreshLibrary()
                                destination = AppDestination.Home
                            }
                        )
                    }

                    AppDestination.Reader -> {
                        PdfReaderScreen(
                            uiState = readerState,
                            snackbarHostState = readerSnackbar,
                            onBack = {
                                scope.launch {
                                    val closeCount = readerViewModel.closeReaderAndIncrementAdCounter()
                                    destination = AppDestination.Home
                                    libraryViewModel.refreshLibrary()
                                    appContainer.consentAndAdsManager.maybeShowInterstitialAfterPdfClose(
                                        activity = this@MainActivity,
                                        closeCount = closeCount
                                    )
                                }
                            },
                            onSubmitPassword = readerViewModel::submitPassword,
                            onRetry = readerViewModel::retryOpen,
                            onPageChanged = readerViewModel::onPageChanged,
                            onToggleScrollMode = readerViewModel::toggleScrollMode,
                            onToggleNightMode = readerViewModel::toggleNightMode,
                            onToggleFavorite = readerViewModel::toggleFavorite,
                            onSaveToLibrary = readerViewModel::saveToLibrary,
                            onShare = shareItem
                        )
                    }

                    AppDestination.PrivacyPolicy -> {
                        PrivacyPolicyScreen(
                            isPrivacyOptionsRequired = isPrivacyOptionsRequired,
                            onOpenPrivacyOptions = openPrivacyOptions,
                            onOpenGooglePolicy = openGooglePrivacyPolicy,
                            onBack = { destination = AppDestination.Home }
                        )
                    }

                    AppDestination.Terms -> {
                        TermsScreen(onBack = { destination = AppDestination.Home })
                    }

                    AppDestination.About -> {
                        AboutScreen(
                            onOpenPrivacyPolicy = { destination = AppDestination.PrivacyPolicy },
                            onOpenTerms = { destination = AppDestination.Terms },
                            onBack = { destination = AppDestination.Home }
                        )
                    }
                }

                mlKitSavedDialogDoc?.let { saved ->
                    SavedPdfDialog(
                        document = saved,
                        onOpen = openSavedDocumentInReader,
                        onShare = shareItem,
                        onDone = {
                            mlKitSavedDialogDoc = null
                            activeBottomTab = BottomNavTab.HOME
                            lastHomeFilter = LibraryTab.SCANNED
                            libraryViewModel.selectTab(LibraryTab.SCANNED)
                            libraryViewModel.refreshLibrary()
                        }
                    )
                }

                if (showStorageRationale) {
                    StorageRationaleDialog(
                        isAndroid11OrAbove = StoragePermissions.isAndroid11OrAbove(),
                        onConfirm = {
                            showStorageRationale = false
                            libraryViewModel.markStorageRationaleShown()
                            if (StoragePermissions.isAndroid11OrAbove()) {
                                manageAllFilesLauncher.launch(
                                    StoragePermissions.buildManageAllFilesIntent(this@MainActivity)
                                )
                            } else {
                                legacyPermissionLauncher.launch(StoragePermissions.legacyPermissions())
                            }
                        },
                        onUsePicker = {
                            showStorageRationale = false
                            libraryViewModel.markStorageRationaleShown()
                            filePickerLauncher.launch(arrayOf("application/pdf"))
                        },
                        onDismiss = { showStorageRationale = false }
                    )
                }

                // Dismissible offline reminder (never blocks onboarding or active camera framing)
                if (!isOnline && !offlineDismissedForOutage && destination != AppDestination.CameraXFallback) {
                    OfflinePromptDialog(
                        onTurnOnInternet = {
                            offlineDismissedForOutage = true
                            runCatching {
                                startActivity(NetworkMonitor.buildInternetSettingsIntent())
                            }.onFailure {
                                scope.launch {
                                    homeSnackbar.showSnackbar(getString(R.string.offline_dialog_title))
                                }
                            }
                        },
                        onContinueOffline = {
                            offlineDismissedForOutage = true
                        }
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractPdfUri(intent)?.let { pendingExternalUri.value = it }
    }

    private fun extractPdfUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        return intent.data
    }
}
