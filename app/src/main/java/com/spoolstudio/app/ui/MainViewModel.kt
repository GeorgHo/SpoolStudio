package com.spoolstudio.app.ui

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spoolstudio.app.data.remote.prusament.PrusamentService
import com.spoolstudio.app.data.remote.spoolman.SpoolmanLegacyFilamentConversion
import com.spoolstudio.app.data.remote.spoolman.SpoolmanService
import com.spoolstudio.app.domain.models.FilamentSpool
import com.spoolstudio.app.domain.models.OpenSpoolData
import com.spoolstudio.app.domain.models.PrusamentSpool
import com.spoolstudio.app.domain.models.findSpoolForPrusament
import com.spoolstudio.app.domain.models.normalizeCardUid
import com.spoolstudio.app.domain.models.parsePrusamentSpoolId
import com.spoolstudio.app.domain.models.spoolLinkSpoolmanFields
import com.spoolstudio.app.hardware.nfc.NfcTagReadResult
import com.spoolstudio.app.ui.screens.isBambuRfidDump
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

data class PendingTagConversion(
    val spoolId: Int,
    val spoolName: String,
    val cardUid: String,
    val readData: OpenSpoolData
)

class MainViewModel : ViewModel() {
    private val spoolmanCatalogRepository = SpoolmanCatalogRepository()
    private val saveOrUpdateSpoolmanSpoolUseCase = SaveOrUpdateSpoolmanSpoolUseCase()
    private val connectionTestUseCase = ConnectionTestUseCase()
    private val printerMappingUseCase = PrinterMappingUseCase()
    private val prusamentService = PrusamentService()
    private val spoolmanCatalogRefreshIntervalMs = 30_000L
    private var lastSpoolmanCatalogRefreshMs = 0L
    private var startupMoonrakerCheckStarted = false

    var readData by mutableStateOf<OpenSpoolData?>(null)
        private set
    var currentSpoolId by mutableStateOf<String?>(null)
        private set
    var dataVersion by mutableIntStateOf(0)
        private set
    var snackbarMessage by mutableStateOf("")
        private set
    var showSnackbar by mutableStateOf(false)
        private set
    var snackbarAutoDismiss by mutableStateOf(true)
        private set
    var showSettings by mutableStateOf(false)
        private set
    var connectionProfiles by mutableStateOf<List<ConnectionProfile>>(emptyList())
        private set
    var activeConnectionProfileId by mutableStateOf("")
        private set
    var spoolmanUrl by mutableStateOf("")
        private set
    var moonrakerUrl by mutableStateOf("")
        private set
    var printerIntegrationMode by mutableStateOf(PrinterIntegrationMode.PAXX12_SPOOL_LINK)
        private set
    var spools by mutableStateOf<List<FilamentSpool>>(emptyList())
        private set
    var selectedSpool by mutableStateOf<FilamentSpool?>(null)
        private set
    var isLoadingPrusamentSpool by mutableStateOf(false)
        private set
    var scannedPrusamentSpool by mutableStateOf<PrusamentSpool?>(null)
        private set
    var isLoadingSpools by mutableStateOf(false)
        private set
    var isDeletingSpool by mutableStateOf(false)
        private set
    var isArchivingSpool by mutableStateOf(false)
        private set
    var spoolmanSortBy by mutableStateOf("")
        private set
    var showLotNumber by mutableStateOf(false)
        private set
    var availableBrands by mutableStateOf<List<String>>(emptyList())
        private set
    var availableMaterials by mutableStateOf<List<String>>(emptyList())
        private set
    var availableVariants by mutableStateOf<List<String>>(emptyList())
        private set
    var availableLocations by mutableStateOf<List<String>>(emptyList())
        private set
    var spoolmanCardUidFieldSpoolCount by mutableIntStateOf(0)
        private set
    var spoolmanCardUidFieldKeys by mutableStateOf<List<String>>(emptyList())
        private set
    var spoolmanMaterialModifierFieldAvailable by mutableStateOf<Boolean?>(null)
        private set
    var materialModifierFieldDeclined by mutableStateOf(false)
        private set
    var isCreatingMaterialModifierField by mutableStateOf(false)
        private set
    var showMaterialModifierFieldPrompt by mutableStateOf(false)
        private set
    val materialModifierFieldEnabled: Boolean
        get() = spoolmanMaterialModifierFieldAvailable == true && !materialModifierFieldDeclined
    private var pendingMaterialModifierSaveRequest: SpoolmanSaveRequest? = null
    private var pendingTagWriteSpoolId: Int? = null
    var spoolMode by mutableStateOf(SpoolMode.CREATE)
        private set
    var isMoonrakerReachable by mutableStateOf(false)
        private set
    var printerTool1SpoolId by mutableStateOf<Int?>(null)
        private set
    var printerTool2SpoolId by mutableStateOf<Int?>(null)
        private set
    var printerTool3SpoolId by mutableStateOf<Int?>(null)
        private set
    var printerTool4SpoolId by mutableStateOf<Int?>(null)
        private set
    var printerToolheadStatuses by mutableStateOf<List<PrinterToolheadLiveStatus>>(emptyList())
        private set
    var activePrinterSpoolId by mutableStateOf<Int?>(null)
        private set
    var resolvedPrinterIntegrationMode by mutableStateOf<ResolvedPrinterIntegrationMode?>(null)
        private set
    var printerMappingSaveSuccessful by mutableStateOf<Boolean?>(null)
        private set
    var printerMappingLoadVersion by mutableIntStateOf(0)
        private set
    var isLoadingPrinterMapping by mutableStateOf(false)
        private set
    var printerMappingStatusMessage by mutableStateOf<String?>(null)
        private set
    var printerMappingOperation by mutableStateOf<String?>(null)
        private set
    var pendingTagConversion by mutableStateOf<PendingTagConversion?>(null)
        private set
    var isConvertingTag by mutableStateOf(false)
        private set
    var lastScannedCardUid by mutableStateOf<String?>(null)
        private set
    var isLinkingScannedUid by mutableStateOf(false)
        private set

    var spoolmanStatus by mutableStateOf<String?>(null)
        private set
    var spoolmanError by mutableStateOf<String?>(null)
        private set
    var isTestingSpoolman by mutableStateOf(false)
        private set
    var moonrakerStatus by mutableStateOf<String?>(null)
        private set
    var moonrakerError by mutableStateOf<String?>(null)
        private set
    var moonrakerFirmwareVersion by mutableStateOf<String?>(null)
        private set
    var moonrakerVersion by mutableStateOf<String?>(null)
        private set
    var moonrakerSupportsSpoolLink by mutableStateOf<Boolean?>(null)
        private set
    var moonrakerHasSpoolmanComponent by mutableStateOf<Boolean?>(null)
        private set
    var moonrakerHasSpoolLinkComponent by mutableStateOf<Boolean?>(null)
        private set
    var moonrakerSpoolmanIntegrationEnabled by mutableStateOf<Boolean?>(null)
        private set
    var moonrakerDetectedModeLabel by mutableStateOf<String?>(null)
        private set
    var isTestingMoonraker by mutableStateOf(false)
        private set
    var legacyFilamentConversions by mutableStateOf<List<SpoolmanLegacyFilamentConversion>>(emptyList())
        private set
    var isScanningLegacyFilaments by mutableStateOf(false)
        private set
    var isConvertingLegacyFilaments by mutableStateOf(false)
        private set

    //BAM
    var rawReadText by mutableStateOf<String?>(null)
        private set

    fun clearRawReadData() {
        rawReadText = null
    }
    var rawReadVersion by mutableStateOf(0)
        private set
    var bambuMasterKey by mutableStateOf("")
        private set
    var showCommentField by mutableStateOf(false)
        private set
    var showEmptySpoolWeight by mutableStateOf(false)
        private set
    fun refreshSelectedSpool(spoolId: Int) {
        if (spoolmanUrl.isBlank()) return

        viewModelScope.launch {
            try {
                val refreshed = spoolmanCatalogRepository.findBySpoolId(spoolmanUrl, spoolId)
                if (refreshed != null) {
                    selectedSpool = refreshed
                }
            } catch (e: Exception) {
                Log.e("SpoolStudio", "Refresh failed", e)
            }
        }
    }

    fun loadSpoolmanUrl(context: Context) {
        com.spoolstudio.app.data.local.TagStorageSettings.initialize(context)
        applySettingsLoadState(buildSettingsLoadState(AppSettingsStore.load(context)))

        if (spoolmanUrl.isNotBlank()) {
            loadSpoolmanFilaments()
        }

        if (!startupMoonrakerCheckStarted && moonrakerUrl.isNotBlank()) {
            startupMoonrakerCheckStarted = true
            testMoonrakerConnection(moonrakerUrl)
        }
    }
    fun handleNfcTagDetected(result: NfcTagReadResult) {
        val generation = ++nfcLookupGeneration
        val uid = normalizeCardUid(result.cardUid)
        lastScannedCardUid = uid
        val localData = localNfcTagData(result)
        val willLookup = uid.isNotBlank() && spoolmanUrl.isNotBlank()
        selectedSpool = null
        currentSpoolId = null
        pendingTagConversion = null
        readData = localData
        spoolMode = SpoolMode.CREATE
        dataVersion++
        // Local display must not invoke vendor-import heuristics that select a cached UID owner.
        rawReadText = null
        rawReadVersion++
        if (!willLookup) {
            showSnackbarMessage(if (localData != null) "RFID data read locally; no server assignment confirmed."
                else "RFID UID read. No readable color data is stored on this tag.", autoDismiss = false)
            return
        }
        val server = spoolmanUrl
        viewModelScope.launch {
            try {
                val resolution = NfcReadResolver().resolve(server, result, localData)
                if (generation != nfcLookupGeneration || server != spoolmanUrl) return@launch
                val spool = resolution.matchedSpool
                if (spool != null) {
                    selectedSpool = spool
                    readData = OpenSpoolData.toOpenSpoolData(spool).copy(cardUid = uid)
                    currentSpoolId = spool.id?.toString()
                    spoolMode = SpoolMode.UPDATE
                    dataVersion++
                    // A confirmed UID owner wins over any metadata-import heuristic.
                    rawReadText = null
                    showSnackbarMessage("Tag resolved to Spoolman ID #${spool.id}")
                } else if (resolution.lookupError != null) {
                    showSnackbarMessage("Spoolman lookup: ${resolution.lookupError.message}. " +
                        if (localData != null) "Showing tag contents only; no server assignment confirmed."
                        else "No readable color data on the tag; server assignment could not be confirmed.", autoDismiss = false)
                } else {
                    if (result.data?.let(::isBambuRfidDump) == true) {
                        showSnackbarMessage("RFID contents read locally; UID is not linked in the selected Spoolman storage.", autoDismiss = false)
                    } else {
                        handleLegacyNfcTagDetected(result)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                if (generation == nfcLookupGeneration && server == spoolmanUrl) {
                    selectedSpool = null
                    currentSpoolId = null
                    readData = localData
                    spoolMode = SpoolMode.CREATE
                    dataVersion++
                    showSnackbarMessage("Tag lookup failed: ${e.message}. Showing locally read tag contents only.", autoDismiss = false)
                }
            }
        }
    }

    private var nfcLookupGeneration = 0

    private fun handleLegacyNfcTagDetected(result: NfcTagReadResult) {
        val data = result.data
        val physicalUid = normalizeCardUid(result.cardUid)
        Log.d("MainViewModel", "handleNfcTagDetected called with UID: $physicalUid data: $data")

        if (physicalUid.isNotBlank()) {
            lastScannedCardUid = physicalUid
        }

        val tagData = parseNfcTagData(data)?.let { parsedTag ->
            if (physicalUid.isNotBlank()) {
                parsedTag.copy(readData = parsedTag.readData.copy(cardUid = physicalUid))
            } else {
                parsedTag
            }
        }
        val stateUpdate = buildNfcTagReadStateUpdate(
            rawData = data,
            currentRawReadVersion = rawReadVersion,
            parsedTagData = tagData
        )

        rawReadText = stateUpdate.rawReadText
        rawReadVersion = stateUpdate.rawReadVersion

        if (tagData != null) {
            val oldSpoolIdMatch = findLoadedSpoolBySpoolId(tagData.readData)
            val tagUid = normalizeCardUid(tagData.readData.cardUid)
            if (oldSpoolIdMatch?.id != null && tagUid.isNotBlank()) {
                pendingTagConversion = PendingTagConversion(
                    spoolId = oldSpoolIdMatch.id,
                    spoolName = oldSpoolIdMatch.spoolmanName ?: oldSpoolIdMatch.displayName,
                    cardUid = tagUid,
                    readData = tagData.readData
                )
                showSnackbarMessage(
                    "Old Paxx12 tag detected. Convert it to SpoolLink to use Spool Studio v3.",
                    autoDismiss = false
                )
                return
            }

            readData = stateUpdate.readData?.copy(spoolId = null)
            currentSpoolId = null
            if (stateUpdate.clearSelectedSpool) {
                selectedSpool = null
            }
            spoolMode = SpoolMode.CREATE
            if (stateUpdate.incrementDataVersion) {
                dataVersion++
            }
        } else {
            Log.d("MainViewModel", "Raw RFID data is not OpenSpool JSON")
            if (physicalUid.isNotBlank()) {
                showSnackbarMessage(
                    "RFID UID read. Select a Spoolman spool and use Link scanned UID to assign it.",
                    autoDismiss = false
                )
            }
        }
    }

    private fun findLoadedSpoolBySpoolId(readData: OpenSpoolData): FilamentSpool? {
        readData.spoolId?.toIntOrNull()?.let { spoolId ->
            spools.firstOrNull { it.id == spoolId }?.let { return it }
        }

        return null
    }

    fun confirmTagConversion(context: Context) {
        val pending = pendingTagConversion ?: return
        if (spoolmanUrl.isBlank()) {
            showSnackbarMessage("Please configure a Spoolman URL before converting tags")
            return
        }

        viewModelScope.launch {
            isConvertingTag = true
            try {
                val refreshed = spoolmanCatalogRepository.findBySpoolId(spoolmanUrl, pending.spoolId)
                val spool = refreshed ?: spools.firstOrNull { it.id == pending.spoolId }
                    ?: throw IllegalStateException("Spoolman spool #${pending.spoolId} could not be loaded")

                selectedSpool = spool
                readData = pending.readData
                currentSpoolId = spool.id?.toString()
                spoolMode = SpoolMode.UPDATE

                val conversionRequest = buildTagConversionSaveRequest(spool, pending)
                val requestedModifier = spoolLinkSpoolmanFields(
                    material = conversionRequest.material,
                    variant = conversionRequest.variant,
                    materialModifier = conversionRequest.materialModifier,
                    allowMaterialModifier = true
                ).materialModifier

                if (requestedModifier.isNotBlank() && spoolmanMaterialModifierFieldAvailable != true) {
                    pendingMaterialModifierSaveRequest = conversionRequest
                    isConvertingTag = false
                    if (materialModifierFieldDeclined) {
                        showSnackbarMessage("Material modifier disabled. Converting without modifier.")
                        performSaveToSpoolman(conversionRequest.withoutMaterialModifier())
                    } else {
                        showMaterialModifierFieldPrompt = true
                    }
                    return@launch
                }

                performSaveToSpoolman(
                    conversionRequest.copy(
                        allowMaterialModifier = materialModifierFieldEnabled || requestedModifier.isBlank()
                    )
                )
            } catch (e: Exception) {
                showSnackbarMessage("Tag conversion failed: ${e.message ?: "Unknown error"}", autoDismiss = false)
                isConvertingTag = false
            }
        }
    }

    fun declineTagConversion() {
        pendingTagConversion = null
        showSnackbarMessage(
            "Conversion cancelled. Spool Studio v3 only supports Paxx12 SpoolLink. Please use Spool Studio v2 for old tags.",
            autoDismiss = false
        )
    }
    fun showSnackbarMessage(message: String, autoDismiss: Boolean = true) {
        snackbarMessage = message
        snackbarAutoDismiss = autoDismiss
        showSnackbar = true
    }

    fun preparePendingTagWriteLink() {
        pendingTagWriteSpoolId = if (spoolMode == SpoolMode.UPDATE) selectedSpool?.id else null
    }

    fun linkScannedUidToSpool(spoolId: Int) {
        val normalizedUid = normalizeCardUid(lastScannedCardUid.orEmpty())
        if (normalizedUid.isBlank()) {
            showSnackbarMessage("Read an RFID tag first to capture its UID", autoDismiss = false)
            return
        }

        if (spoolmanUrl.isBlank()) {
            showSnackbarMessage("Please configure a Spoolman URL first", autoDismiss = false)
            return
        }

        viewModelScope.launch {
            isLinkingScannedUid = true
            try {
                SpoolmanService(spoolmanUrl).assignCardUidToSpool(spoolId, normalizedUid, moveExisting = true)
                val refreshed = spoolmanCatalogRepository.findBySpoolId(spoolmanUrl, spoolId)
                if (refreshed != null) {
                    selectedSpool = refreshed
                    currentSpoolId = refreshed.id?.toString()
                    readData = OpenSpoolData.toOpenSpoolData(refreshed).copy(cardUid = normalizedUid)
                    spoolMode = SpoolMode.UPDATE
                    dataVersion++
                }
                loadSpoolmanFilaments()
                showSnackbarMessage("RFID UID linked to Spoolman ID #$spoolId")
            } catch (e: Exception) {
                showSnackbarMessage(
                    "UID link failed: ${e.message ?: "Unknown error"}",
                    autoDismiss = false
                )
            } finally {
                isLinkingScannedUid = false
            }
        }
    }

    fun handleNfcTagWritten(cardUid: String) {
        val spoolId = pendingTagWriteSpoolId
        pendingTagWriteSpoolId = null

        val normalizedUid = normalizeCardUid(cardUid)
        if (spoolId == null || normalizedUid.isBlank()) return

        if (spoolmanUrl.isBlank()) {
            showSnackbarMessage(
                "Tag written, but Spoolman URL is missing. UID was not linked.",
                autoDismiss = false
            )
            return
        }

        viewModelScope.launch {
            try {
                SpoolmanService(spoolmanUrl).assignCardUidToSpool(spoolId, normalizedUid)
                val refreshed = spoolmanCatalogRepository.findBySpoolId(spoolmanUrl, spoolId)
                if (refreshed != null) {
                    selectedSpool = refreshed
                    currentSpoolId = refreshed.id?.toString()
                    readData = OpenSpoolData.toOpenSpoolData(refreshed).copy(cardUid = normalizedUid)
                    spoolMode = SpoolMode.UPDATE
                    dataVersion++
                }
                loadSpoolmanFilaments()
                showSnackbarMessage("Tag written and linked to Spoolman ID #$spoolId")
            } catch (e: Exception) {
                showSnackbarMessage(
                    "Tag written, but Spoolman UID update failed: ${e.message ?: "Unknown error"}",
                    autoDismiss = false
                )
            }
        }
    }

    fun refreshSpools() {
        if (spoolmanUrl.isNotBlank()) {
            loadSpoolmanFilaments()
        }
    }

    fun refreshSpoolmanCatalogIfStale() {
        if (spoolmanUrl.isBlank() || isLoadingSpools) return

        val now = System.currentTimeMillis()
        if (now - lastSpoolmanCatalogRefreshMs >= spoolmanCatalogRefreshIntervalMs) {
            loadSpoolmanFilaments()
        }
    }

    fun dismissSnackbar() {
        showSnackbar = false
    }

    fun showSettings() {
        showSettings = true
    }

    fun hideSettings() {
        showSettings = false
    }

    fun handleSettingsSave(
        context: Context,
        newUrl: String,
        newMoonrakerUrl: String,
        newConnectionProfiles: List<ConnectionProfile>,
        newActiveConnectionProfileId: String,
        newPrinterIntegrationMode: PrinterIntegrationMode,
        newSort: String,
        newBambuMasterKey: String,
        newShowCommentField: Boolean
    ) {
        val settings = buildSettingsSaveState(
            SettingsSaveInput(
                spoolmanUrl = newUrl,
                moonrakerUrl = newMoonrakerUrl,
                connectionProfiles = newConnectionProfiles,
                activeConnectionProfileId = newActiveConnectionProfileId,
                printerIntegrationMode = newPrinterIntegrationMode,
                spoolmanSortBy = newSort,
                bambuMasterKey = newBambuMasterKey,
                showCommentField = newShowCommentField
            )
        )

        connectionProfiles = settings.connectionProfiles
        activeConnectionProfileId = settings.activeConnectionProfileId
        spoolmanUrl = settings.spoolmanUrl
        moonrakerUrl = settings.moonrakerUrl
        printerIntegrationMode = settings.printerIntegrationMode
        resolvedPrinterIntegrationMode = null
        spoolmanSortBy = settings.spoolmanSortBy
        bambuMasterKey = settings.bambuMasterKey
        showCommentField = settings.showCommentField

        AppSettingsStore.saveConnectionSettings(
            context = context,
            spoolmanUrl = settings.spoolmanUrl,
            moonrakerUrl = settings.moonrakerUrl,
            connectionProfiles = settings.connectionProfiles,
            activeConnectionProfileId = settings.activeConnectionProfileId,
            printerIntegrationMode = settings.printerIntegrationMode,
            spoolmanSortBy = settings.spoolmanSortBy,
            bambuMasterKey = settings.bambuMasterKey,
            showCommentField = settings.showCommentField
        )

        loadSpoolmanFilaments()
        if (moonrakerUrl.isNotBlank()) {
            testMoonrakerConnection(moonrakerUrl)
        }
        showSettings = false
    }

    private fun applySettingsLoadState(state: SettingsLoadState) {
        showLotNumber = state.showLotNumber
        showCommentField = state.showCommentField
        showEmptySpoolWeight = state.showEmptySpoolWeight
        connectionProfiles = state.connectionProfiles
        activeConnectionProfileId = state.activeConnectionProfileId
        spoolmanUrl = state.spoolmanUrl
        spoolmanSortBy = state.spoolmanSortBy
        moonrakerUrl = state.moonrakerUrl
        printerIntegrationMode = state.printerIntegrationMode
        bambuMasterKey = state.bambuMasterKey
        materialModifierFieldDeclined = state.materialModifierFieldDeclined
    }

    fun handleFilamentSelection(filament: FilamentSpool?) {
        nfcLookupGeneration++
        selectedSpool = filament
        val selection = buildSpoolSelectionResult(filament)
        readData = selection.readData
        currentSpoolId = selection.currentSpoolId
        spoolMode = selection.spoolMode
        dataVersion++
    }

    fun duplicateCurrentSpool() {
        nfcLookupGeneration++
        val sourceSpool = selectedSpool
        if (sourceSpool == null && readData == null) {
            showSnackbarMessage("No spool loaded to duplicate")
            return
        }

        currentSpoolId = null
        selectedSpool = null
        spoolMode = SpoolMode.DUPLICATE
        readData = buildSpoolModeSourceData(sourceSpool, readData)

        dataVersion++
        showSnackbarMessage("New from selected mode enabled")
    }

    fun createEmptySpool() {
        nfcLookupGeneration++
        currentSpoolId = null
        selectedSpool = null
        spoolMode = SpoolMode.CREATE
        readData = null

        dataVersion++
        showSnackbarMessage("New spool mode enabled")
    }

    fun importPrusamentSpool(scannedText: String) {
        if (isLoadingPrusamentSpool) return

        val spoolId = parsePrusamentSpoolId(scannedText)
        if (spoolId == null) {
            showSnackbarMessage("This is not a Prusament spool QR code")
            return
        }

        findSpoolForPrusament(spools, spoolId)?.let { existing ->
            handleFilamentSelection(existing)
            showSnackbarMessage("Already in Spoolman as spool #${existing.id}")
            return
        }

        isLoadingPrusamentSpool = true
        viewModelScope.launch {
            try {
                val spool = prusamentService.fetchSpool(spoolId)
                if (spool == null) {
                    showSnackbarMessage("Spool $spoolId was not found on prusament.com", autoDismiss = false)
                } else {
                    scannedPrusamentSpool = spool
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w("SpoolStudio", "Prusament lookup failed", e)
                showSnackbarMessage("Prusament lookup failed: ${e.message ?: "Network error"}", autoDismiss = false)
            } finally {
                isLoadingPrusamentSpool = false
            }
        }
    }

    fun handlePrusamentSpoolApplied() {
        scannedPrusamentSpool = null
        showSnackbarMessage("Prusament spool loaded. Check the data, then create it in Spoolman.")
    }

    fun saveToSpoolman(context: Context, request: SpoolmanSaveRequest) {
        val requestedModifier = spoolLinkSpoolmanFields(
            material = request.material,
            variant = request.variant,
            materialModifier = request.materialModifier,
            allowMaterialModifier = true
        ).materialModifier

        if (requestedModifier.isNotBlank() && spoolmanMaterialModifierFieldAvailable != true) {
            pendingMaterialModifierSaveRequest = request
            if (materialModifierFieldDeclined) {
                performSaveToSpoolman(request.withoutMaterialModifier())
            } else {
                showMaterialModifierFieldPrompt = true
            }
            return
        }

        performSaveToSpoolman(
            request.copy(allowMaterialModifier = materialModifierFieldEnabled || requestedModifier.isBlank())
        )
    }

    private fun performSaveToSpoolman(request: SpoolmanSaveRequest) {
        showSnackbarMessage(
            if (spoolMode == SpoolMode.UPDATE) {
                "Updating spool in Spoolman..."
            } else {
                "Saving spool to Spoolman..."
            }
        )

        viewModelScope.launch {
            try {
                when (val saveResult = saveOrUpdateSpoolmanSpoolUseCase.execute(
                    SpoolmanSaveInput(
                        baseUrl = spoolmanUrl,
                        request = request,
                        mode = spoolMode,
                        selectedSpool = selectedSpool,
                        readData = readData,
                        currentSpoolId = currentSpoolId
                    )
                )) {
                    is SaveOrUpdateSpoolmanSpoolResult.ValidationFailed -> {
                        if (pendingTagConversion != null) {
                            isConvertingTag = false
                        }
                        showSnackbarMessage(saveResult.message)
                    }

                    is SaveOrUpdateSpoolmanSpoolResult.Saved -> {
                        val result = saveResult.result
                        val convertedPending = pendingTagConversion
                        selectedSpool = result.finalSpool
                        currentSpoolId = result.finalSpool.id?.toString()
                        val tagData = result.tagData
                        if (tagData != null) {
                            readData = tagData
                        }
                        spoolMode = SpoolMode.UPDATE
                        dataVersion++
                        loadSpoolmanFilaments()
                        isConvertingTag = false

                        if (
                            result.tagLinkWarning == null &&
                            convertedPending != null &&
                            result.finalSpool.id == convertedPending.spoolId &&
                            normalizeCardUid(request.cardUid) == convertedPending.cardUid
                        ) {
                            pendingTagConversion = null
                            isConvertingTag = false
                            showSnackbarMessage("Tag converted to Paxx12 SpoolLink")
                        } else {
                            showSnackbarMessage(result.tagLinkWarning ?: saveResult.successMessage,
                                autoDismiss = result.tagLinkWarning == null)
                        }
                    }
                }
            } catch (e: Exception) {
                showSnackbarMessage("Spoolman action failed: ${e.message ?: "Unknown error"}")
                isConvertingTag = false
            }
        }
    }

    fun confirmMaterialModifierFieldCreation(context: Context) {
        createMaterialModifierField(
            context = context,
            targetUrl = spoolmanUrl,
            continuePendingSave = true
        )
    }

    fun declineMaterialModifierFieldCreation(context: Context) {
        showMaterialModifierFieldPrompt = false
        materialModifierFieldDeclined = true
        AppSettingsStore.saveMaterialModifierFieldDeclined(context, true)
        val pending = pendingMaterialModifierSaveRequest
        pendingMaterialModifierSaveRequest = null
        if (pending != null) {
            showSnackbarMessage("Material modifier disabled. Saving without modifier.")
            performSaveToSpoolman(pending.withoutMaterialModifier())
        } else {
            showSnackbarMessage("Material modifier disabled")
        }
    }

    fun createMaterialModifierField(
        context: Context,
        targetUrl: String = spoolmanUrl,
        continuePendingSave: Boolean = false
    ) {
        val normalizedUrl = normalizeConnectionUrl(targetUrl)
        val validationError = connectionTestUseCase.validationError(normalizedUrl)
        if (validationError != null) {
            showSnackbarMessage(validationError)
            return
        }
        if (isCreatingMaterialModifierField) return

        viewModelScope.launch {
            isCreatingMaterialModifierField = true
            try {
                val created = SpoolmanService(normalizedUrl).createFilamentMaterialModifierField()
                spoolmanMaterialModifierFieldAvailable = created
                materialModifierFieldDeclined = false
                AppSettingsStore.saveMaterialModifierFieldDeclined(context, false)
                showMaterialModifierFieldPrompt = false
                showSnackbarMessage(
                    if (created) {
                        "Material modifier field is ready"
                    } else {
                        "Material modifier field could not be verified"
                    }
                )

                val pending = pendingMaterialModifierSaveRequest
                pendingMaterialModifierSaveRequest = null
                if (continuePendingSave && pending != null && created) {
                    performSaveToSpoolman(pending.copy(allowMaterialModifier = true))
                }
            } catch (e: Exception) {
                showSnackbarMessage("Field creation failed: ${e.message ?: "Unknown error"}", autoDismiss = false)
            } finally {
                isCreatingMaterialModifierField = false
            }
        }
    }

    fun deleteSelectedSpool() {
        val spool = selectedSpool
        val spoolId = spool?.id
        when {
            spoolmanUrl.isBlank() -> {
                showSnackbarMessage("Please configure a Spoolman URL first")
                return
            }
            spool == null || spoolId == null -> {
                showSnackbarMessage("No Spoolman spool selected")
                return
            }
            isDeletingSpool || isArchivingSpool -> return
        }

        showSnackbarMessage("Deleting spool ID #$spoolId from Spoolman...")
        viewModelScope.launch {
            isDeletingSpool = true
            try {
                SpoolmanService(spoolmanUrl).deleteSpool(spoolId)
                selectedSpool = null
                currentSpoolId = null
                readData = null
                spoolMode = SpoolMode.CREATE
                dataVersion++
                loadSpoolmanFilaments()
                showSnackbarMessage("Spool ID #$spoolId deleted from Spoolman")
            } catch (e: Exception) {
                showSnackbarMessage("Delete failed: ${e.message ?: "Unknown error"}")
            } finally {
                isDeletingSpool = false
            }
        }
    }

    fun archiveSelectedSpool() {
        val spool = selectedSpool
        val spoolId = spool?.id
        when {
            spoolmanUrl.isBlank() -> {
                showSnackbarMessage("Please configure a Spoolman URL first")
                return
            }
            spool == null || spoolId == null -> {
                showSnackbarMessage("No Spoolman spool selected")
                return
            }
            isDeletingSpool || isArchivingSpool -> return
        }

        showSnackbarMessage("Archiving spool ID #$spoolId in Spoolman...")
        viewModelScope.launch {
            isArchivingSpool = true
            try {
                SpoolmanService(spoolmanUrl).archiveSpool(spoolId)
                selectedSpool = null
                currentSpoolId = null
                readData = null
                spoolMode = SpoolMode.CREATE
                dataVersion++
                loadSpoolmanFilaments()
                showSnackbarMessage("Spool ID #$spoolId archived in Spoolman")
            } catch (e: Exception) {
                showSnackbarMessage("Archive failed: ${e.message ?: "Unknown error"}")
            } finally {
                isArchivingSpool = false
            }
        }
    }

    fun testMoonrakerConnection(inputUrl: String) {
        moonrakerStatus = null
        moonrakerError = null
        moonrakerFirmwareVersion = null
        moonrakerVersion = null
        moonrakerSupportsSpoolLink = null
        moonrakerHasSpoolmanComponent = null
        moonrakerHasSpoolLinkComponent = null
        moonrakerSpoolmanIntegrationEnabled = null
        moonrakerDetectedModeLabel = null

        val validationError = connectionTestUseCase.validationError(inputUrl)
        if (validationError != null) {
            isMoonrakerReachable = false
            moonrakerError = validationError
            return
        }

        isTestingMoonraker = true

        viewModelScope.launch {
            try {
                when (val result = connectionTestUseCase.testMoonraker(inputUrl)) {
                    is ConnectionTestResult.Moonraker -> {
                        isMoonrakerReachable = result.reachable
                        moonrakerStatus = result.status
                        moonrakerError = result.error
                        moonrakerFirmwareVersion = result.firmwareVersion
                        moonrakerVersion = result.moonrakerVersion
                        moonrakerSupportsSpoolLink = result.supportsSpoolLink
                        moonrakerHasSpoolmanComponent = result.hasSpoolmanComponent
                        moonrakerHasSpoolLinkComponent = result.hasSpoolLinkComponent
                        moonrakerSpoolmanIntegrationEnabled = result.spoolmanIntegrationEnabled
                        moonrakerDetectedModeLabel = result.detectedModeLabel
                    }

                    is ConnectionTestResult.Failed -> {
                        isMoonrakerReachable = false
                        moonrakerError = result.error
                        moonrakerFirmwareVersion = null
                        moonrakerVersion = null
                        moonrakerSupportsSpoolLink = null
                        moonrakerHasSpoolmanComponent = null
                        moonrakerHasSpoolLinkComponent = null
                        moonrakerSpoolmanIntegrationEnabled = null
                        moonrakerDetectedModeLabel = null
                    }

                    is ConnectionTestResult.Spoolman -> Unit
                }
            } finally {
                isTestingMoonraker = false
            }
        }
    }

    fun testMoonrakerConnection() {
        testMoonrakerConnection(moonrakerUrl)
    }

    fun handleTagStorageChanged(inputUrl: String) {
        if (normalizeConnectionUrl(inputUrl) == normalizeConnectionUrl(spoolmanUrl)) {
            // Do not let a UID captured under another store leak into the next save.
            createEmptySpool()
            lastScannedCardUid = null
            pendingTagWriteSpoolId = null
            pendingTagConversion = null
        }
        testSpoolmanConnection(inputUrl)
    }

    fun testSpoolmanConnection(inputUrl: String) {
        spoolmanStatus = null
        spoolmanError = null

        val validationError = connectionTestUseCase.validationError(inputUrl)
        if (validationError != null) {
            spoolmanError = validationError
            return
        }

        isTestingSpoolman = true

        viewModelScope.launch {
            try {
                when (val result = connectionTestUseCase.testSpoolman(inputUrl, spoolmanSortBy)) {
                    is ConnectionTestResult.Spoolman -> {
                        spoolmanStatus = result.status
                        spoolmanMaterialModifierFieldAvailable = result.materialModifierFieldAvailable
                        if (result.materialModifierFieldAvailable) {
                            materialModifierFieldDeclined = false
                        }
                        loadSpoolmanFilaments(inputUrl)
                    }

                    is ConnectionTestResult.Failed -> {
                        spoolmanError = result.error
                    }

                    is ConnectionTestResult.Moonraker -> Unit
                }
            } finally {
                isTestingSpoolman = false
            }
        }
    }

    fun testSpoolmanConnection() {
        testSpoolmanConnection(spoolmanUrl)
    }

    fun clearSpoolmanStatus() {
        spoolmanStatus = null
        spoolmanError = null
    }

    fun clearMoonrakerStatus() {
        moonrakerStatus = null
        moonrakerError = null
        moonrakerFirmwareVersion = null
        moonrakerVersion = null
        moonrakerSupportsSpoolLink = null
        moonrakerHasSpoolmanComponent = null
        moonrakerHasSpoolLinkComponent = null
        moonrakerSpoolmanIntegrationEnabled = null
        moonrakerDetectedModeLabel = null
    }

    fun scanLegacyFilamentConversions(targetUrl: String = spoolmanUrl) {
        val normalizedUrl = normalizeConnectionUrl(targetUrl)
        val validationError = connectionTestUseCase.validationError(normalizedUrl)
        if (validationError != null) {
            spoolmanError = validationError
            showSnackbarMessage(validationError)
            return
        }
        if (isScanningLegacyFilaments) return

        viewModelScope.launch {
            isScanningLegacyFilaments = true
            try {
                legacyFilamentConversions = SpoolmanService(normalizedUrl).findLegacyFilamentConversions()
                showSnackbarMessage(
                    if (legacyFilamentConversions.isEmpty()) {
                        "No legacy Spoolman materials found"
                    } else {
                        "${legacyFilamentConversions.size} legacy filament records found"
                    }
                )
            } catch (e: Exception) {
                showSnackbarMessage("Legacy scan failed: ${e.message ?: "Unknown error"}", autoDismiss = false)
            } finally {
                isScanningLegacyFilaments = false
            }
        }
    }

    fun clearLegacyFilamentConversions() {
        legacyFilamentConversions = emptyList()
    }

    fun convertLegacyFilaments(filamentIds: Set<Int>, targetUrl: String = spoolmanUrl) {
        if (filamentIds.isEmpty()) {
            showSnackbarMessage("Select at least one filament record")
            return
        }
        val normalizedUrl = normalizeConnectionUrl(targetUrl)
        val validationError = connectionTestUseCase.validationError(normalizedUrl)
        if (validationError != null) {
            spoolmanError = validationError
            showSnackbarMessage(validationError)
            return
        }
        if (isConvertingLegacyFilaments) return

        viewModelScope.launch {
            isConvertingLegacyFilaments = true
            try {
                val converted = SpoolmanService(normalizedUrl).convertLegacyFilaments(filamentIds)
                legacyFilamentConversions = emptyList()
                showSnackbarMessage("$converted filament records converted")
                loadSpoolmanFilaments()
            } catch (e: Exception) {
                showSnackbarMessage("Legacy conversion failed: ${e.message ?: "Unknown error"}", autoDismiss = false)
            } finally {
                isConvertingLegacyFilaments = false
            }
        }
    }

    fun beginPrinterMappingDialogSession() {
        printerMappingSaveSuccessful = null
        printerMappingStatusMessage = null
        printerMappingOperation = null
    }

    fun clearPrinterMappingDialogFeedback() {
        printerMappingSaveSuccessful = null
        printerMappingStatusMessage = null
        printerMappingOperation = null
    }

    private fun loadSpoolmanFilaments(baseUrl: String = spoolmanUrl, sortBy: String = spoolmanSortBy) {
        isLoadingSpools = true
        viewModelScope.launch {
            try {
                val catalog = spoolmanCatalogRepository.load(
                    baseUrl = baseUrl,
                    sortBy = sortBy,
                    forceRefresh = true
                )
                applySpoolmanCatalogState(buildSpoolmanCatalogState(catalog))
                lastSpoolmanCatalogRefreshMs = System.currentTimeMillis()
            } catch (_: Exception) {
                applySpoolmanCatalogState(emptySpoolmanCatalogState())
            } finally {
                isLoadingSpools = false
            }
        }
    }

    private fun applySpoolmanCatalogState(state: SpoolmanCatalogState) {
        spools = state.spools
        availableBrands = state.availableBrands
        availableMaterials = state.availableMaterials
        availableVariants = state.availableVariants
        availableLocations = state.availableLocations
        spoolmanCardUidFieldSpoolCount = state.cardUidFieldSpoolCount
        spoolmanCardUidFieldKeys = state.cardUidFieldKeys
        spoolmanMaterialModifierFieldAvailable = state.materialModifierFieldAvailable
        if (state.materialModifierFieldAvailable) {
            materialModifierFieldDeclined = false
        }
    }

    fun loadCurrentPrinterMapping() {
        val url = moonrakerUrl
        if (url.isBlank()) {
            printerMappingSaveSuccessful = false
            printerMappingStatusMessage = "Please configure a Moonraker URL first"
            showSnackbarMessage("Please configure a Moonraker URL first")
            return
        }

        if (isLoadingPrinterMapping) return

        viewModelScope.launch {
            isLoadingPrinterMapping = true
            printerMappingOperation = "load"
            printerMappingSaveSuccessful = null
            printerMappingStatusMessage = null

            try {
                when (val result = printerMappingUseCase.load(
                    baseUrl = normalizeConnectionUrl(url),
                    printerIntegrationMode = printerIntegrationMode
                )) {
                    is PrinterMappingOperationResult.Loaded -> {
                        applyPrinterMappingSnapshot(result.snapshot)
                        printerMappingLoadVersion++
                        printerMappingSaveSuccessful = null
                        printerMappingStatusMessage = result.message
                    }

                    is PrinterMappingOperationResult.Failed -> {
                        printerMappingSaveSuccessful = false
                        printerMappingStatusMessage = result.message
                        showSnackbarMessage(result.message)
                    }

                    is PrinterMappingOperationResult.Saved -> Unit
                }
            } finally {
                printerMappingOperation = null
                isLoadingPrinterMapping = false
            }
        }
    }

    fun setShowLotNumber(context: Context, value: Boolean) {
        showLotNumber = value
        AppSettingsStore.saveShowLotNumber(context, value)
    }

    fun setShowEmptySpoolWeight(context: Context, value: Boolean) {
        showEmptySpoolWeight = value
        AppSettingsStore.saveShowEmptySpoolWeight(context, value)
    }

    fun savePrinterMapping(
        e0: Int?,
        e1: Int?,
        e2: Int?,
        e3: Int?,
        activeSpoolId: Int?
    ) {
        val url = moonrakerUrl
        if (url.isBlank()) {
            printerMappingSaveSuccessful = false
            printerMappingStatusMessage = "Moonraker URL missing"
            showSnackbarMessage("Moonraker URL missing")
            return
        }

        if (isLoadingPrinterMapping) return

        viewModelScope.launch {
            isLoadingPrinterMapping = true
            printerMappingOperation = "save"
            printerMappingSaveSuccessful = null
            printerMappingStatusMessage = null
            try {
                when (val result = printerMappingUseCase.save(
                    baseUrl = normalizeConnectionUrl(url),
                    printerIntegrationMode = printerIntegrationMode,
                    toolhead1SpoolId = e0,
                    toolhead2SpoolId = e1,
                    toolhead3SpoolId = e2,
                    toolhead4SpoolId = e3,
                    activeSpoolId = activeSpoolId
                )) {
                    is PrinterMappingOperationResult.Saved -> {
                        applyPrinterMappingSnapshot(result.snapshot)
                        printerMappingLoadVersion++
                        printerMappingSaveSuccessful = true
                        printerMappingStatusMessage = result.message
                        showSnackbarMessage(result.message)
                    }

                    is PrinterMappingOperationResult.Failed -> {
                        printerMappingSaveSuccessful = false
                        printerMappingStatusMessage = result.message
                        showSnackbarMessage(result.message)
                    }

                    is PrinterMappingOperationResult.Loaded -> Unit
                }
            } finally {
                printerMappingOperation = null
                isLoadingPrinterMapping = false
            }
        }
    }

    fun assignPrinterToolhead(
        toolheadIndex: Int,
        spoolId: Int?
    ) {
        val url = moonrakerUrl
        if (url.isBlank()) {
            printerMappingSaveSuccessful = false
            printerMappingStatusMessage = "Moonraker URL missing"
            showSnackbarMessage("Moonraker URL missing")
            return
        }

        if (isLoadingPrinterMapping) return

        viewModelScope.launch {
            isLoadingPrinterMapping = true
            printerMappingOperation = "save"
            printerMappingSaveSuccessful = null
            printerMappingStatusMessage = null
            try {
                when (val result = printerMappingUseCase.assignToolhead(
                    baseUrl = normalizeConnectionUrl(url),
                    printerIntegrationMode = printerIntegrationMode,
                    toolheadIndex = toolheadIndex,
                    spoolId = spoolId
                )) {
                    is PrinterMappingOperationResult.Saved -> {
                        applyPrinterMappingSnapshot(result.snapshot)
                        printerMappingLoadVersion++
                        printerMappingSaveSuccessful = true
                        printerMappingStatusMessage = null
                    }

                    is PrinterMappingOperationResult.Failed -> {
                        printerMappingSaveSuccessful = false
                        printerMappingStatusMessage = result.message
                        showSnackbarMessage(result.message)
                    }

                    is PrinterMappingOperationResult.Loaded -> Unit
                }
            } finally {
                printerMappingOperation = null
                isLoadingPrinterMapping = false
            }
        }
    }

    private fun applyPrinterMappingSnapshot(snapshot: PrinterMappingSnapshot) {
        printerTool1SpoolId = snapshot.toolhead1SpoolId
        printerTool2SpoolId = snapshot.toolhead2SpoolId
        printerTool3SpoolId = snapshot.toolhead3SpoolId
        printerTool4SpoolId = snapshot.toolhead4SpoolId
        printerToolheadStatuses = snapshot.toolheadStatuses
        activePrinterSpoolId = snapshot.activeSpoolId
        resolvedPrinterIntegrationMode = snapshot.integrationMode
    }
}

private fun buildTagConversionSaveRequest(
    spool: FilamentSpool,
    pending: PendingTagConversion
): SpoolmanSaveRequest =
    SpoolmanSaveRequest(
        material = spool.material.ifBlank { pending.readData.type },
        variant = spool.variant.ifBlank { pending.readData.subtype.ifBlank { "Basic" } },
        materialModifier = spool.materialModifier,
        brand = spool.brand.ifBlank { pending.readData.brand.ifBlank { "Unknown" } },
        location = spool.location.orEmpty(),
        colorHex = spool.colorHex ?: pending.readData.colorHex,
        colorName = spool.spoolmanName.orEmpty().ifBlank {
            spool.colorHex ?: pending.readData.colorHex ?: "Unknown"
        },
        minTemp = spool.minTemp?.toString() ?: pending.readData.minTemp,
        maxTemp = spool.maxTemp?.toString() ?: pending.readData.maxTemp,
        bedMinTemp = spool.bedMinTemp?.toString() ?: pending.readData.bedMinTemp.orEmpty(),
        bedMaxTemp = spool.bedMaxTemp?.toString() ?: pending.readData.bedMaxTemp.orEmpty(),
        lotNr = spool.lotNr.orEmpty(),
        comment = spool.comment.orEmpty(),
        remainingWeight = spool.remainingWeight?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
        emptySpoolWeight = spool.emptySpoolWeight?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
        existingSpoolId = spool.id,
        cardUid = pending.cardUid
    )

private fun SpoolmanSaveRequest.withoutMaterialModifier(): SpoolmanSaveRequest =
    copy(materialModifier = "", allowMaterialModifier = false)
