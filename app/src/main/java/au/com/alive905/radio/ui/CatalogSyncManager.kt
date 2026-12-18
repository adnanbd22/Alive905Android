package au.com.alive905.radio.ui

import android.app.Application
import au.com.alive905.radio.data.CacheStats
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.OmnyShowClipsResult
import au.com.alive905.radio.data.OmnyShowSummary
import au.com.alive905.radio.data.PresenterInfo
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.data.StationNowData
import au.com.alive905.radio.player.CachedAutoOnDemandEntry
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.tile.Alive905TileService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

/**
 * Manages disk-cached Program Guide, Programs Catalog, Sponsors/Socials, background show-page
 * enrichment, presenter profile cross-pollination, Omny Studio clip discovery, and polite
 * bounded image caching.
 */
internal class CatalogSyncManager(
    private val application: Application,
    private val repository: MetaRadioRepository,
    private val cacheStorage: StationCacheStorage,
    private val _uiState: MutableStateFlow<RadioUiState>,
    private val scope: CoroutineScope
) {
    private var guideSyncJob: Job? = null
    private var catalogSyncJob: Job? = null
    private var omnyOrgProgramsCache: List<OmnyShowSummary>? = null
    private val omnyOrgLoadLock = Semaphore(1)
    private var showsDirectoryUrlsCache: Map<String, String>? = null
    private val showsDirLoadLock = Semaphore(1)
    private var wpPresentersCache: Map<String, PresenterInfo>? = null
    private val wpPresentersLoadLock = Semaphore(1)
    private val hasCompletedInitialCache = AtomicBoolean(false)

    fun cancel() {
        guideSyncJob?.cancel()
        guideSyncJob = null
        catalogSyncJob?.cancel()
        catalogSyncJob = null
    }

    fun findCatalogProgramId(showIdOrSlug: String): String? {
        val raw = showIdOrSlug.trim().trim('/')
        if (raw.isEmpty()) return null
        val catalog = _uiState.value.programsCatalog
        if (catalog.isEmpty()) return null

        catalog.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.programId.equals(raw, ignoreCase = true) }
            ?.let { return it.id }

        val slugClean = raw.substringAfterLast("/").replace(Regex("-\\d+$"), "")
        val normTarget = ScheduleMatcher.normalizeTitle(slugClean.replace("-", " "))
        if (normTarget.isEmpty()) return null

        catalog.firstOrNull { ScheduleMatcher.normalizeTitle(it.name) == normTarget }?.let { return it.id }
        catalog.firstOrNull { prog ->
            val urlSlug = prog.url?.trimEnd('/')?.substringAfterLast("/")?.replace(Regex("-\\d+$"), "").orEmpty()
            urlSlug.equals(slugClean, ignoreCase = true)
        }?.let { return it.id }

        val compactTarget = normTarget.replace(" ", "")
        return catalog.firstOrNull { prog ->
            val pNorm = ScheduleMatcher.normalizeTitle(prog.name)
            pNorm.replace(" ", "") == compactTarget ||
                (normTarget.length >= 5 && (pNorm.contains(normTarget) || normTarget.contains(pNorm)))
        }?.id
    }

    fun syncFavouriteShowsToAuto(
        catalog: List<ProgramCatalogItem> = _uiState.value.programsCatalog,
        favIds: Set<String> = _uiState.value.favouriteShowIds
    ) {
        LiveStreamMetadataBus.updateAllProgramsCatalog(catalog)
        val favShows = catalog.filter { it.id in favIds }
        LiveStreamMetadataBus.updateFavouriteShows(favShows)
    }

    fun loadStationExtras(forceNetwork: Boolean = false) {
        scope.launch {
            if (!forceNetwork) {
                val cached = cacheStorage.loadStationExtras()
                if (cached != null) {
                    _uiState.update { prev ->
                        prev.copy(
                            socialLinks = cached.extras.socialLinks.ifEmpty { prev.socialLinks },
                            sponsors = cached.extras.sponsors.ifEmpty { prev.sponsors }
                        )
                    }
                    val hasAnyLogos = cached.extras.sponsors.any { !it.logoUrl.isNullOrBlank() }
                    // Auto-refresh sponsors list every 2 days (48 hours); refresh cached logos once daily (24 hours)
                    if (cacheStorage.isFresh(cached.savedAtEpochMs, StationCacheStorage.SPONSORS_TTL_MS) && hasAnyLogos) {
                        val dueLogos = cached.extras.sponsors
                            .mapNotNull { it.logoUrl }
                            .filter { cacheStorage.isImageDueForRefresh(it) }
                        if (dueLogos.isNotEmpty()) {
                            scope.launch(Dispatchers.IO) { downloadImageUrlsPolitely(dueLogos) }
                        }
                        return@launch
                    }
                }
            }

            _uiState.update { it.copy(isLoadingSponsors = true) }
            try {
                val fresh = repository.fetchStationExtras()
                cacheStorage.saveStationExtras(fresh)
                _uiState.update { prev ->
                    prev.copy(
                        socialLinks = fresh.socialLinks.ifEmpty { prev.socialLinks },
                        sponsors = fresh.sponsors.ifEmpty { prev.sponsors },
                        isLoadingSponsors = false
                    )
                }
                val logos = fresh.sponsors.mapNotNull { it.logoUrl }
                if (logos.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) { downloadImageUrlsPolitely(logos) }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isLoadingSponsors = false) }
                throw ce
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingSponsors = false) }
            }
        }
    }

    fun initializeFromCacheAndSync() {
        scope.launch {
            cacheStorage.warmIndexIfNeeded()
            val cachedGuide = cacheStorage.loadGuide()
            val cachedCatalog = cacheStorage.loadCatalog()
            val cachedImageCount = cacheStorage.countCachedImages()

            val initialGuide = cachedGuide?.guideByDay.orEmpty()
            val catalogHasCompletedInitial = cachedCatalog != null &&
                cachedCatalog.programs.isNotEmpty() &&
                cachedCatalog.initialCacheComplete

            if (catalogHasCompletedInitial) {
                hasCompletedInitialCache.set(true)
                syncFavouriteShowsToAuto(catalog = cachedCatalog.programs)
            }

            val initialCatalog = when {
                cachedCatalog != null && cachedCatalog.programs.isNotEmpty() -> cachedCatalog.programs
                initialGuide.isNotEmpty() -> repository.buildProgramCatalogFromGuide(initialGuide)
                else -> emptyList()
            }

            if (initialGuide.isNotEmpty()) {
                if (LiveStreamMetadataBus.currentShowName.value.isNullOrBlank()) {
                    ScheduleMatcher.findScheduledOnAirShow(initialGuide)?.name?.let { scheduled ->
                        LiveStreamMetadataBus.updateCurrentShowName(scheduled)
                        Alive905TileService.requestTileUpdate(application)
                    }
                }
                _uiState.update { prev ->
                    prev.copy(
                        guideByDay = initialGuide,
                        programsCatalog = if (catalogHasCompletedInitial) initialCatalog else prev.programsCatalog,
                        stationNow = prev.stationNow?.let { enrichWithGuideMetadata(it, initialGuide) },
                        isLoadingGuide = false,
                        guideError = null,
                        cacheStats = CacheStats(
                            lastUpdatedEpochMs = cachedCatalog?.savedAtEpochMs ?: cachedGuide?.savedAtEpochMs,
                            cachedShowCount = initialCatalog.size,
                            cachedImageCount = cachedImageCount,
                            isSyncing = !catalogHasCompletedInitial,
                            isInitialCatalogCaching = !catalogHasCompletedInitial,
                            syncProgress = if (catalogHasCompletedInitial) 1f else 0.08f,
                            syncStatusMessage = null
                        )
                    )
                }
            } else {
                _uiState.update { prev ->
                    prev.copy(
                        cacheStats = prev.cacheStats.copy(
                            isSyncing = true,
                            isInitialCatalogCaching = true,
                            syncProgress = 0.04f,
                            syncStatusMessage = null
                        )
                    )
                }
            }

            val guideIsFresh = cachedGuide != null &&
                cachedGuide.guideByDay.values.any { it.isNotEmpty() } &&
                cacheStorage.isFresh(cachedGuide.savedAtEpochMs, StationCacheStorage.PROGRAM_GUIDE_TTL_MS)

            val catalogSavedAt = cachedCatalog?.savedAtEpochMs ?: 0L
            val guideSavedAt = cachedGuide?.savedAtEpochMs ?: System.currentTimeMillis()
            val catalogIsFresh = catalogHasCompletedInitial &&
                cacheStorage.isFresh(catalogSavedAt, StationCacheStorage.PROGRAM_GUIDE_TTL_MS)

            if (guideIsFresh && catalogIsFresh) {
                launchPoliteBackgroundRefresh(
                    programs = initialCatalog,
                    fetchMissingPresenterPages = initialCatalog.any { !it.detailsFetched },
                    preserveTimestamp = catalogSavedAt,
                    isInitialCacheRun = false
                )
            } else if (guideIsFresh && !catalogHasCompletedInitial && initialCatalog.isNotEmpty()) {
                // Resume an interrupted first-time cache run without re-downloading the guide
                launchPoliteBackgroundRefresh(
                    programs = initialCatalog,
                    fetchMissingPresenterPages = true,
                    preserveTimestamp = cachedCatalog?.savedAtEpochMs ?: guideSavedAt,
                    isInitialCacheRun = true
                )
            } else {
                syncGuideAndCatalogFromNetwork(forceNetwork = true)
            }
        }
    }

    fun refreshProgramGuide(forceNetwork: Boolean = true, fromUserPull: Boolean = false) {
        if (fromUserPull) {
            _uiState.update { it.copy(isUserRefreshingGuide = true) }
        }
        syncGuideAndCatalogFromNetwork(forceNetwork = forceNetwork)
    }

    private fun syncGuideAndCatalogFromNetwork(forceNetwork: Boolean) {
        guideSyncJob?.cancel()
        guideSyncJob = scope.launch {
            val isInitialRun = !hasCompletedInitialCache.get()
            val hasExistingGuide = _uiState.value.guideByDay.values.any { it.isNotEmpty() }
            if (!hasExistingGuide) {
                _uiState.update { it.copy(isLoadingGuide = true, guideError = null) }
            }
            _uiState.update {
                it.copy(
                    cacheStats = it.cacheStats.copy(
                        isSyncing = true,
                        isInitialCatalogCaching = isInitialRun,
                        syncProgress = 0.06f,
                        syncCompletedCount = 0,
                        syncTotalCount = it.programsCatalog.size,
                        syncStatusMessage = null
                    )
                )
            }

            repository.fetchProgramGuide()
                .onSuccess { guide ->
                    val savedAt = cacheStorage.saveGuide(guide)
                    // Keep previously cached artwork/presenter metadata visible while replacing cache in background
                    val existingCatalog = _uiState.value.programsCatalog
                    val baseCatalog = repository.buildProgramCatalogFromGuide(
                        guideByDay = guide,
                        existingCatalog = existingCatalog
                    ).map { item ->
                        if (forceNetwork) item.copy(detailsFetched = false) else item
                    }
                    cacheStorage.saveCatalog(
                        programs = baseCatalog,
                        savedAtEpochMs = savedAt,
                        initialCacheComplete = !isInitialRun,
                        pruneOrphans = false
                    )

                    _uiState.update { prev ->
                        prev.copy(
                            guideByDay = guide,
                            // During initial caching, hold the list until caching finishes;
                            // during later 2-day cache replacement, show the list immediately as it updates!
                            programsCatalog = if (isInitialRun) prev.programsCatalog else baseCatalog,
                            stationNow = prev.stationNow?.let { enrichWithGuideMetadata(it, guide) },
                            todayDayName = ScheduleMatcher.currentSydneyDayName(),
                            isLoadingGuide = false,
                            isUserRefreshingGuide = false,
                            guideError = null,
                            cacheStats = CacheStats(
                                lastUpdatedEpochMs = savedAt,
                                cachedShowCount = baseCatalog.size,
                                cachedImageCount = cacheStorage.countCachedImages(),
                                isSyncing = true,
                                isInitialCatalogCaching = isInitialRun,
                                syncProgress = 0.14f,
                                syncCompletedCount = 0,
                                syncTotalCount = baseCatalog.size,
                                syncStatusMessage = null
                            )
                        )
                    }

                    launchPoliteBackgroundRefresh(
                        programs = baseCatalog,
                        fetchMissingPresenterPages = true,
                        preserveTimestamp = savedAt,
                        isInitialCacheRun = isInitialRun
                    )
                }
                .onFailure { err ->
                    val existingLoaded = _uiState.value.guideByDay.values.any { it.isNotEmpty() }
                    if (!existingLoaded) {
                        val bundledGuide = repository.loadBundledFallbackGuide(application)
                        if (bundledGuide.values.any { it.isNotEmpty() }) {
                            val bundledCatalog = repository.buildProgramCatalogFromGuide(bundledGuide)
                            hasCompletedInitialCache.set(true)
                            _uiState.update { prev ->
                                prev.copy(
                                    guideByDay = bundledGuide,
                                    programsCatalog = bundledCatalog,
                                    isLoadingGuide = false,
                                    isUserRefreshingGuide = false,
                                    guideError = null,
                                    cacheStats = prev.cacheStats.copy(
                                        cachedShowCount = bundledCatalog.size,
                                        isSyncing = false,
                                        isInitialCatalogCaching = false,
                                        syncProgress = 1f,
                                        syncStatusMessage = null
                                    )
                                )
                            }
                            syncFavouriteShowsToAuto(catalog = bundledCatalog)
                            return@onFailure
                        }
                    }
                    _uiState.update { prev ->
                        val fallbackLoaded = prev.guideByDay.values.any { it.isNotEmpty() }
                        prev.copy(
                            isLoadingGuide = false,
                            isUserRefreshingGuide = false,
                            guideError = if (fallbackLoaded) null else (err.message ?: "Failed to load program guide"),
                            cacheStats = prev.cacheStats.copy(
                                isSyncing = false,
                                isInitialCatalogCaching = false,
                                syncProgress = 0f,
                                syncStatusMessage = null
                            )
                        )
                    }
                }
        }
    }

    private fun launchPoliteBackgroundRefresh(
        programs: List<ProgramCatalogItem>,
        fetchMissingPresenterPages: Boolean,
        preserveTimestamp: Long,
        isInitialCacheRun: Boolean
    ) {
        catalogSyncJob?.cancel()
        catalogSyncJob = scope.launch(Dispatchers.IO) {
            try {
            if (programs.isEmpty()) {
                _uiState.update {
                    it.copy(
                        cacheStats = it.cacheStats.copy(
                            isSyncing = false,
                            isInitialCatalogCaching = false,
                            syncProgress = 1f,
                            syncStatusMessage = null
                        )
                    )
                }
                return@launch
            }

            val totalShows = programs.size
            val imageSemaphore = Semaphore(permits = 4)
            val queuedImageUrls = ConcurrentHashMap.newKeySet<String>()

            // Phase 1 (14% -> 24%): Run initial show thumbnails, WP presenters, and shows directory IN PARALLEL
            val initialUrls = collectAllPhotoUrls(programs)
                .filter { cacheStorage.isImageDueForRefresh(it) && queuedImageUrls.add(it) }

            _uiState.update {
                it.copy(
                    cacheStats = it.cacheStats.copy(
                        isSyncing = true,
                        isInitialCatalogCaching = isInitialCacheRun,
                        syncProgress = 0.18f,
                        syncCompletedCount = 0,
                        syncTotalCount = totalShows,
                        syncStatusMessage = null
                    )
                )
            }

            val [wpPresenters, showsDirectoryUrls] = coroutineScope {
                val initialImgsJob = async(Dispatchers.IO) {
                    initialUrls.map { url ->
                        async(Dispatchers.IO) {
                            imageSemaphore.withPermit {
                                cacheStorage.cacheImageIfMissing(url, repository.httpClient)
                            }
                        }
                    }.awaitAll()
                }
                val wpJob = async(Dispatchers.IO) {
                    if (fetchMissingPresenterPages) getOrLoadWpPresenters() else emptyMap()
                }
                val dirJob = async(Dispatchers.IO) {
                    if (fetchMissingPresenterPages) getOrLoadShowsDirectoryUrls() else emptyMap()
                }
                initialImgsJob.await()
                wpJob.await() to dirJob.await()
            }

            if (fetchMissingPresenterPages) {
                val working = programs.toTypedArray()
                val catalogModified = AtomicBoolean(false)
                val failedDetailsCount = AtomicInteger(0)
                val completedShows = AtomicInteger(0)
                val pageSemaphore = Semaphore(permits = 3)
                val pipelinedImageJobs = ConcurrentLinkedQueue<Deferred<Boolean>>()
                val completedImages = AtomicInteger(0)

                _uiState.update {
                    it.copy(
                        cacheStats = it.cacheStats.copy(
                            isSyncing = true,
                            isInitialCatalogCaching = isInitialCacheRun,
                            syncProgress = 0.24f,
                            syncCompletedCount = 0,
                            syncTotalCount = totalShows,
                            syncStatusMessage = null
                        )
                    )
                }

                // Phase 2 (24% -> 96%): Fetch up to 3 show pages concurrently with polite pacing while
                // pipelining newly discovered photos into the 4-wide image download pool
                coroutineScope {
                    working.indices.map { i ->
                        async(Dispatchers.IO) {
                            pageSemaphore.withPermit {
                                if (!isActive) return@withPermit
                                val item = working[i]
                                if (!item.detailsFetched) {
                                    val latest = _uiState.value.programsCatalog.firstOrNull { it.id == item.id }
                                    if (!isInitialCacheRun && latest != null && latest.detailsFetched) {
                                        working[i] = latest
                                    } else {
                                        val enriched = repository.fetchShowDetailsFromPage(
                                            program = item,
                                            wpPresenters = wpPresenters,
                                            showsDirectoryUrls = showsDirectoryUrls
                                        )
                                        if (!enriched.detailsFetched) {
                                            failedDetailsCount.incrementAndGet()
                                        }
                                        if (enriched != item) {
                                            working[i] = enriched
                                            catalogModified.set(true)
                                        }

                                        // Enqueue discovered show & presenter images immediately in parallel
                                        val newUrls = collectAllPhotoUrls(listOf(enriched))
                                            .filter { cacheStorage.isImageDueForRefresh(it) && queuedImageUrls.add(it) }
                                        for (url in newUrls) {
                                            pipelinedImageJobs.add(
                                                async(Dispatchers.IO) {
                                                    imageSemaphore.withPermit {
                                                        val saved = cacheStorage.cacheImageIfMissing(url, repository.httpClient)
                                                        completedImages.incrementAndGet()
                                                        saved
                                                    }
                                                }
                                            )
                                        }
                                        delay(75L.milliseconds)
                                    }
                                }

                                val done = completedShows.incrementAndGet()
                                val pageFraction = 0.24f + 0.64f * (done.toFloat() / totalShows.toFloat())
                                val pushLiveList = !isInitialCacheRun && (done % 8 == 0 || done == totalShows)
                                val snapshot = if (pushLiveList) working.toList() else null

                                _uiState.update { prev ->
                                    prev.copy(
                                        programsCatalog = snapshot ?: prev.programsCatalog,
                                        cacheRevision = if (pushLiveList) prev.cacheRevision + 1 else prev.cacheRevision,
                                        cacheStats = prev.cacheStats.copy(
                                            lastUpdatedEpochMs = preserveTimestamp,
                                            cachedShowCount = totalShows,
                                            cachedImageCount = cacheStorage.countCachedImages(),
                                            isSyncing = true,
                                            isInitialCatalogCaching = isInitialCacheRun,
                                            syncProgress = pageFraction,
                                            syncCompletedCount = done,
                                            syncTotalCount = totalShows,
                                            syncStatusMessage = null
                                        )
                                    )
                                }
                            }
                        }
                    }.awaitAll()

                    // Wait for any remaining pipelined image downloads to finish (88% -> 97%)
                    val remainingImgJobs = pipelinedImageJobs.toList()
                    val totalImgs = remainingImgJobs.size
                    if (totalImgs > 0) {
                        var finishedImgs = 0
                        for (job in remainingImgJobs) {
                            job.await()
                            finishedImgs++
                            if (finishedImgs % 6 == 0 || finishedImgs == totalImgs) {
                                val imgFraction = 0.88f + 0.09f * (finishedImgs.toFloat() / totalImgs.toFloat())
                                _uiState.update { prev ->
                                    prev.copy(
                                        cacheStats = prev.cacheStats.copy(
                                            cachedImageCount = cacheStorage.countCachedImages(),
                                            syncProgress = imgFraction,
                                            syncStatusMessage = null
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Phase 3 (97% -> 100%): Cross-pollinate, save final catalog & prune old cache only when clean
                val finalList = if (catalogModified.get()) {
                    crossPollinatePresenterProfiles(working.toList())
                } else {
                    working.toList()
                }
                val anyDetailsFetched = finalList.any { it.detailsFetched }
                val allDetailsClean = failedDetailsCount.get() == 0 && finalList.all { it.detailsFetched }
                val markInitialComplete = !isInitialCacheRun || anyDetailsFetched
                if (catalogModified.get() || (isInitialCacheRun && anyDetailsFetched)) {
                    cacheStorage.saveCatalog(
                        programs = finalList,
                        savedAtEpochMs = preserveTimestamp,
                        initialCacheComplete = markInitialComplete,
                        pruneOrphans = allDetailsClean
                    )
                }
                if (markInitialComplete) {
                    hasCompletedInitialCache.set(true)
                }
                syncFavouriteShowsToAuto(catalog = finalList)

                if (isInitialCacheRun) {
                    _uiState.update { prev ->
                        prev.copy(
                            cacheStats = prev.cacheStats.copy(
                                syncProgress = 1f,
                                syncCompletedCount = totalShows,
                                syncTotalCount = totalShows,
                                syncStatusMessage = null
                            )
                        )
                    }
                    delay(180L.milliseconds)
                }

                _uiState.update { prev ->
                    prev.copy(
                        programsCatalog = finalList,
                        cacheRevision = prev.cacheRevision + 1,
                        cacheStats = prev.cacheStats.copy(
                            lastUpdatedEpochMs = preserveTimestamp,
                            cachedShowCount = finalList.size,
                            cachedImageCount = cacheStorage.countCachedImages(),
                            isSyncing = false,
                            isInitialCatalogCaching = false,
                            syncProgress = 1f,
                            syncCompletedCount = totalShows,
                            syncTotalCount = totalShows,
                            syncStatusMessage = null
                        )
                    )
                }
                return@launch
            }

            hasCompletedInitialCache.set(true)
            _uiState.update { prev ->
                prev.copy(
                    programsCatalog = if (isInitialCacheRun) programs else prev.programsCatalog,
                    cacheRevision = prev.cacheRevision + 1,
                    cacheStats = prev.cacheStats.copy(
                        lastUpdatedEpochMs = preserveTimestamp,
                        cachedShowCount = programs.size,
                        cachedImageCount = cacheStorage.countCachedImages(),
                        isSyncing = false,
                        isInitialCatalogCaching = false,
                        syncProgress = 1f,
                        syncCompletedCount = totalShows,
                        syncTotalCount = totalShows,
                        syncStatusMessage = null
                    )
                )
            }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (programs.any { it.detailsFetched }) {
                    hasCompletedInitialCache.set(true)
                }
                _uiState.update { prev ->
                    prev.copy(
                        programsCatalog = prev.programsCatalog.ifEmpty { programs },
                        cacheStats = prev.cacheStats.copy(
                            isSyncing = false,
                            isInitialCatalogCaching = false,
                            syncStatusMessage = null
                        )
                    )
                }
            }
        }
    }

    fun ensureShowDetailsLoaded(programId: String) {
        val current = _uiState.value.programsCatalog.firstOrNull { it.id == programId } ?: return

        // Always kick off Omny Studio on-demand clip lookup for this show in parallel
        loadOmnyClipsForShow(programId)

        if (current.detailsFetched || programId in _uiState.value.loadingShowDetailIds) {
            scope.launch(Dispatchers.IO) {
                val missing = collectAllPhotoUrls(listOf(current))
                    .filter { cacheStorage.isImageDueForRefresh(it) }
                if (missing.isNotEmpty()) {
                    downloadImageUrlsPolitely(missing)
                    _uiState.update { prev ->
                        prev.copy(
                            cacheRevision = prev.cacheRevision + 1,
                            cacheStats = prev.cacheStats.copy(cachedImageCount = cacheStorage.countCachedImages())
                        )
                    }
                }
            }
            return
        }

        scope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(loadingShowDetailIds = it.loadingShowDetailIds + programId) }
            try {
                val wpPresenters = getOrLoadWpPresenters()
                val showsDirUrls = getOrLoadShowsDirectoryUrls()
                val enriched = repository.fetchShowDetailsFromPage(
                    program = current,
                    wpPresenters = wpPresenters,
                    showsDirectoryUrls = showsDirUrls
                )
                if (!enriched.detailsFetched && enriched == current) {
                    _uiState.update { prev ->
                        prev.copy(loadingShowDetailIds = prev.loadingShowDetailIds - programId)
                    }
                    return@launch
                }
                val urls = collectAllPhotoUrls(listOf(enriched))
                    .filter { cacheStorage.isImageDueForRefresh(it) }
                if (urls.isNotEmpty()) {
                    downloadImageUrlsPolitely(urls)
                }

                val updatedList = crossPollinatePresenterProfiles(
                    _uiState.value.programsCatalog.map {
                        if (it.id == programId) enriched else it
                    }
                )
                val ts = _uiState.value.cacheStats.lastUpdatedEpochMs ?: System.currentTimeMillis()
                cacheStorage.saveCatalog(
                    programs = updatedList,
                    savedAtEpochMs = ts,
                    initialCacheComplete = hasCompletedInitialCache.get() || updatedList.any { it.detailsFetched },
                    pruneOrphans = updatedList.all { it.detailsFetched }
                )

                _uiState.update { prev ->
                    prev.copy(
                        programsCatalog = updatedList,
                        loadingShowDetailIds = prev.loadingShowDetailIds - programId,
                        cacheRevision = prev.cacheRevision + 1,
                        cacheStats = prev.cacheStats.copy(cachedImageCount = cacheStorage.countCachedImages())
                    )
                }

                // If page fetch discovered an Omny Studio slug or UUID that wasn't known yet, load clips now
                if ((!enriched.omnyShowSlug.isNullOrBlank() || !enriched.omnyProgramId.isNullOrBlank()) &&
                    _uiState.value.omnyClipsByShowId[programId]?.clips.isNullOrEmpty()
                ) {
                    loadOmnyClipsForShow(programId, forceReload = true)
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(loadingShowDetailIds = it.loadingShowDetailIds - programId) }
                throw ce
            } catch (_: Throwable) {
                _uiState.update { it.copy(loadingShowDetailIds = it.loadingShowDetailIds - programId) }
            }
        }
    }

    /**
     * Resolves a show's Omny Studio recordings via:
     * 1. Extracted webpage embed (`omnyProgramId` / `omnyShowSlug`)
     * 2. Alive 90.5FM's Omny organization programs catalog (`api.omny.fm/orgs/{orgId}/programs`)
     * 3. Direct slug candidate probing (`api.omny.fm/programs/{slug}/clips`)
     */
    fun loadOmnyClipsForShow(programId: String, forceReload: Boolean = false) {
        if (!forceReload && _uiState.value.omnyClipsByShowId[programId]?.clips?.isNotEmpty() == true) return
        if (programId in _uiState.value.loadingOmnyShowIds) return

        scope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    loadingOmnyShowIds = it.loadingOmnyShowIds + programId,
                    omnyErrorByShowId = it.omnyErrorByShowId - programId
                )
            }
            try {
                val program = _uiState.value.programsCatalog.firstOrNull { it.id == programId }
                    ?: return@launch

                val orgPrograms = getOrLoadOmnyOrgPrograms()
                val resolved = repository.resolveOmnyShowForProgram(program, orgPrograms)

                var clipResult: OmnyShowClipsResult? = null
                var fetchFailed = false

                if (resolved != null) {
                    val fetched = repository.fetchOmnyClipsForShow(
                        programId = resolved.programId,
                        showSlug = resolved.slug,
                        omnyPageUrl = resolved.publishedUrl,
                        pageSize = 10
                    )
                    fetched.onSuccess { clipResult = it }
                        .onFailure { fetchFailed = true }
                }

                // If no match from org catalog (or fetch failed), probe plausible Omny slugs directly
                if (clipResult == null) {
                    val candidates = repository.generateOmnySlugCandidates(program)
                    for (candidateSlug in candidates) {
                        val probe = repository.fetchOmnyClipsForShow(
                            programId = null,
                            showSlug = candidateSlug,
                            omnyPageUrl = "https://omny.fm/shows/$candidateSlug",
                            pageSize = 10
                        ).getOrNull()
                        if (probe != null && (probe.clips.isNotEmpty() || probe.omnyPageUrl.isNotBlank())) {
                            clipResult = probe
                            fetchFailed = false
                            break
                        }
                    }
                }

                val finalResult = clipResult
                if (finalResult != null) {
                    _uiState.update { prev ->
                        val updatedMap = prev.omnyClipsByShowId + (programId to finalResult)
                        prev.copy(
                            omnyClipsByShowId = updatedMap,
                            omnyErrorByShowId = prev.omnyErrorByShowId - programId
                        )
                    }
                    val allEntries = _uiState.value.omnyClipsByShowId.entries.flatMap { (key, value) ->
                        val showTitle = _uiState.value.programsCatalog.firstOrNull { it.id == key }?.name
                            ?: "Alive 90.5FM"
                        value.clips.take(4).map { clip -> CachedAutoOnDemandEntry(showName = showTitle, clip = clip) }
                    }
                    LiveStreamMetadataBus.updateCachedOnDemandClips(allEntries)
                } else if (fetchFailed && resolved != null) {
                    // Keep the resolved Omny metadata available and expose Retry
                    _uiState.update { prev ->
                        prev.copy(
                            omnyClipsByShowId = prev.omnyClipsByShowId + (
                                programId to OmnyShowClipsResult(
                                    showSlug = resolved.slug,
                                    omnyPageUrl = resolved.publishedUrl,
                                    clips = emptyList(),
                                    programId = resolved.programId
                                )
                            ),
                            omnyErrorByShowId = prev.omnyErrorByShowId + (programId to "Unable to load recordings.")
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(loadingOmnyShowIds = it.loadingOmnyShowIds - programId) }
            }
        }
    }

    /**
     * Loads the next batch of up to 10 (or fewer, based on how many remain) on-demand episodes
     * for [programId] using Omny Studio's cursor pagination.
     */
    fun loadMoreOmnyClipsForShow(programId: String) {
        val existing = _uiState.value.omnyClipsByShowId[programId] ?: return
        val cursor = existing.nextCursor?.takeIf { it.isNotBlank() } ?: return
        if (!existing.hasMore) return
        if (programId in _uiState.value.loadingOmnyShowIds || programId in _uiState.value.loadingMoreOmnyShowIds) return

        val remaining = existing.totalCount?.let { (it - existing.clips.size).coerceAtLeast(0) }
        if (remaining == 0) {
            _uiState.update { prev ->
                val cur = prev.omnyClipsByShowId[programId] ?: return@update prev
                prev.copy(omnyClipsByShowId = prev.omnyClipsByShowId + (programId to cur.copy(hasMore = false)))
            }
            return
        }
        val requestPageSize = if (remaining != null) minOf(10, remaining) else 10

        scope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    loadingMoreOmnyShowIds = it.loadingMoreOmnyShowIds + programId,
                    omnyErrorByShowId = it.omnyErrorByShowId - programId
                )
            }
            try {
                val result = repository.fetchOmnyClipsForShow(
                    programId = existing.programId,
                    showSlug = existing.showSlug,
                    omnyPageUrl = existing.omnyPageUrl,
                    pageSize = requestPageSize,
                    cursor = cursor
                )
                val fetched = result.getOrNull()

                if (fetched != null) {
                    _uiState.update { prev ->
                        val current = prev.omnyClipsByShowId[programId] ?: existing
                        val existingIds = current.clips.map { it.id }.toSet()
                        val newClips = fetched.clips.filter { it.id !in existingIds }
                        val mergedClips = current.clips + newClips
                        val resolvedTotal = fetched.totalCount ?: current.totalCount
                        val nextCursor = fetched.nextCursor
                        val canLoadMore = fetched.hasMore &&
                            !nextCursor.isNullOrBlank() &&
                            nextCursor != cursor &&
                            newClips.isNotEmpty() &&
                            (resolvedTotal == null || mergedClips.size < resolvedTotal)
                        val updated = current.copy(
                            showSlug = fetched.showSlug.ifBlank { current.showSlug },
                            omnyPageUrl = fetched.omnyPageUrl.ifBlank { current.omnyPageUrl },
                            clips = mergedClips,
                            programId = fetched.programId ?: current.programId,
                            nextCursor = nextCursor,
                            totalCount = resolvedTotal,
                            hasMore = canLoadMore
                        )
                        prev.copy(omnyClipsByShowId = prev.omnyClipsByShowId + (programId to updated))
                    }
                    val allEntries = _uiState.value.omnyClipsByShowId.entries.flatMap { (key, value) ->
                        val showTitle = _uiState.value.programsCatalog.firstOrNull { it.id == key }?.name
                            ?: "Alive 90.5FM"
                        value.clips.take(4).map { clip -> CachedAutoOnDemandEntry(showName = showTitle, clip = clip) }
                    }
                    LiveStreamMetadataBus.updateCachedOnDemandClips(allEntries)
                } else {
                    _uiState.update { prev ->
                        prev.copy(
                            omnyErrorByShowId = prev.omnyErrorByShowId + (programId to "Unable to load more episodes. Tap Load More to retry.")
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(loadingMoreOmnyShowIds = it.loadingMoreOmnyShowIds - programId) }
            }
        }
    }

    private suspend fun getOrLoadOmnyOrgPrograms(): List<OmnyShowSummary> {
        omnyOrgProgramsCache?.let { return it }
        return omnyOrgLoadLock.withPermit {
            omnyOrgProgramsCache?.let { return@withPermit it }
            repository.fetchOmnyOrgPrograms().also { list ->
                if (list.isNotEmpty()) {
                    omnyOrgProgramsCache = list
                }
            }
        }
    }

    private suspend fun getOrLoadShowsDirectoryUrls(): Map<String, String> {
        showsDirectoryUrlsCache?.let { return it }
        return showsDirLoadLock.withPermit {
            showsDirectoryUrlsCache?.let { return@withPermit it }
            repository.fetchShowsDirectoryUrls().also { map ->
                if (map.isNotEmpty()) {
                    showsDirectoryUrlsCache = map
                }
            }
        }
    }

    private suspend fun getOrLoadWpPresenters(): Map<String, PresenterInfo> {
        wpPresentersCache?.let { return it }
        return wpPresentersLoadLock.withPermit {
            wpPresentersCache?.let { return@withPermit it }
            repository.discoverWpPresenters().also { map ->
                if (map.isNotEmpty()) {
                    wpPresentersCache = map
                }
            }
        }
    }

    private fun crossPollinatePresenterProfiles(
        programs: List<ProgramCatalogItem>
    ): List<ProgramCatalogItem> {
        if (programs.isEmpty()) return programs
        val photoByTokenKey = mutableMapOf<String, List<String>>()
        val bioByTokenKey = mutableMapOf<String, String>()

        fun presenterKeys(name: String): List<String> {
            val norm = ScheduleMatcher.normalizeTitle(name)
            val tokens = norm.split(" ").filter { it.length >= 2 }
            if (tokens.size < 2) return emptyList()
            return buildList {
                add(norm)
                if (tokens.size >= 3) {
                    add("${tokens[0]} ${tokens[1]}")
                    add("${tokens[0]} ${tokens.last()}")
                }
            }.distinct()
        }

        for (prog in programs) {
            for (p in prog.presenters) {
                val keys = presenterKeys(p.name)
                val photos = p.allPhotos
                if (photos.isNotEmpty()) {
                    keys.forEach { k -> photoByTokenKey.putIfAbsent(k, photos) }
                }
                val bio = p.bio
                if (bio.isNotBlank()) {
                    keys.forEach { k -> bioByTokenKey.putIfAbsent(k, bio) }
                }
            }
        }

        if (photoByTokenKey.isEmpty() && bioByTokenKey.isEmpty()) return programs
        return programs.map { prog ->
            var changed = false
            val updatedPresenters = prog.presenters.map { p ->
                val keys = presenterKeys(p.name)
                val currentPhotos = p.allPhotos
                val sharedPhotos = currentPhotos.ifEmpty {
                    keys.firstNotNullOfOrNull { photoByTokenKey[it] }.orEmpty()
                }
                val sharedBio = p.bio.ifBlank {
                    keys.firstNotNullOfOrNull { bioByTokenKey[it] }.orEmpty()
                }
                if (sharedPhotos != p.allPhotos || sharedBio != p.bio) {
                    changed = true
                    p.copy(
                        bio = sharedBio,
                        photoUrl = sharedPhotos.firstOrNull(),
                        photos = sharedPhotos
                    )
                } else {
                    p
                }
            }
            val deduped = mutableListOf<PresenterInfo>()
            for (cand in updatedPresenters) {
                val cNorm = ScheduleMatcher.normalizeTitle(cand.name)
                val cTokens = cNorm.split(" ").filter { it.isNotEmpty() }
                if (cTokens.isEmpty()) continue
                val existingIdx = deduped.indexOfFirst { ex ->
                    val eNorm = ScheduleMatcher.normalizeTitle(ex.name)
                    val eTokens = eNorm.split(" ").filter { it.isNotEmpty() }
                    eNorm == cNorm ||
                        (eTokens.size == 1 && cTokens.size >= 2 && eTokens[0] == cTokens[0]) ||
                        (cTokens.size == 1 && eTokens.size >= 2 && cTokens[0] == eTokens[0])
                }
                if (existingIdx < 0) {
                    deduped.add(cand)
                } else {
                    val ex = deduped[existingIdx]
                    val eTokens = ScheduleMatcher.normalizeTitle(ex.name).split(" ").filter { it.isNotEmpty() }
                    val cAccented = cand.name.count { it.code > 127 && it.isLetter() }
                    val eAccented = ex.name.count { it.code > 127 && it.isLetter() }
                    val fullerName = when {
                        cTokens.size > eTokens.size -> cand.name
                        eTokens.size > cTokens.size -> ex.name
                        cAccented > eAccented -> cand.name
                        eAccented > cAccented -> ex.name
                        cNorm.length > ScheduleMatcher.normalizeTitle(ex.name).length -> cand.name
                        else -> ex.name
                    }
                    val mergedPhotos = (ex.allPhotos + cand.allPhotos).distinct()
                    deduped[existingIdx] = ex.copy(
                        id = ScheduleMatcher.normalizeTitle(fullerName).ifBlank { ex.id },
                        name = fullerName,
                        bio = ex.bio.ifBlank { cand.bio },
                        photoUrl = mergedPhotos.firstOrNull(),
                        photos = mergedPhotos
                    )
                }
            }
            if (changed || deduped.size != updatedPresenters.size) {
                prog.copy(presenters = deduped)
            } else {
                prog
            }
        }
    }

    private fun collectAllPhotoUrls(programs: List<ProgramCatalogItem>): List<String> = buildList {
        programs.forEach { show ->
            show.imageUrl?.takeIf { it.startsWith("http") }?.let { add(it) }
            show.presenters.forEach { presenter ->
                presenter.allPhotos.forEach { add(it) }
            }
        }
    }.distinct()

    suspend fun downloadImageUrlsPolitely(urls: List<String>) = coroutineScope {
        val semaphore = Semaphore(permits = 4)
        val downloadedAny = AtomicBoolean(false)
        urls.distinct().map { url ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val saved = cacheStorage.cacheImageIfMissing(url, repository.httpClient)
                    if (saved) downloadedAny.set(true)
                }
            }
        }.awaitAll()

        if (downloadedAny.get()) {
            _uiState.update { prev ->
                prev.copy(
                    cacheRevision = prev.cacheRevision + 1,
                    cacheStats = prev.cacheStats.copy(cachedImageCount = cacheStorage.countCachedImages())
                )
            }
        }
    }

    fun enrichWithGuideMetadata(
        data: StationNowData,
        guide: Map<String, List<ProgramInfo>>
    ): StationNowData {
        if (guide.isEmpty()) return data
        val allShows = guide.values.flatten()
        if (allShows.isEmpty()) return data

        fun mergeProgram(program: ProgramInfo?): ProgramInfo? {
            if (program == null) return null
            val normName = ScheduleMatcher.normalizeTitle(program.name)
            val match = allShows.firstOrNull { show ->
                (program.programId.isNotBlank() && show.programId.equals(program.programId, ignoreCase = true)) ||
                    (normName.isNotBlank() && ScheduleMatcher.normalizeTitle(show.name) == normName)
            } ?: return program

            val bestType = when {
                program.hasFeedShowType && program.showType.isNotBlank() -> program.showType
                match.hasFeedShowType && match.showType.isNotBlank() -> match.showType
                program.showType.isNotBlank() -> program.showType
                else -> match.showType
            }
            return program.copy(
                showType = bestType,
                hasFeedShowType = program.hasFeedShowType || match.hasFeedShowType,
                presenter = program.presenter.ifBlank { match.presenter },
                presenters = program.presenters.ifEmpty { match.presenters },
                description = program.description.ifBlank { match.description },
                imageUrl = program.imageUrl ?: match.imageUrl,
                url = program.url ?: match.url
            )
        }

        val effectiveCurrent = mergeProgram(data.currentProgram)
            ?: ScheduleMatcher.findScheduledOnAirShow(guide)
        if (!effectiveCurrent?.name.isNullOrBlank() && LiveStreamMetadataBus.currentShowName.value.isNullOrBlank()) {
            LiveStreamMetadataBus.updateCurrentShowName(effectiveCurrent.name)
            Alive905TileService.requestTileUpdate(application)
        }
        return data.copy(
            currentProgram = effectiveCurrent,
            nextProgram = mergeProgram(data.nextProgram)
        )
    }
}
