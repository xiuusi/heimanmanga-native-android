package io.xiuusi.heimanmanga.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.BuildConfig
import io.xiuusi.heimanmanga.data.model.ReadingStats
import io.xiuusi.heimanmanga.data.repository.ImageCacheClearException
import io.xiuusi.heimanmanga.data.repository.ImageCacheInfo
import io.xiuusi.heimanmanga.data.repository.ImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.NativeRelease
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.data.repository.UpdateCheckResult
import io.xiuusi.heimanmanga.data.repository.UpdateRepository
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val UNKNOWN_VERSION = "未知"

enum class UpdatePhase {
    IDLE,
    CHECKING,
    NO_NATIVE_RELEASE,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    FAILED,
}

data class SettingsUiState(
    val stats: ReadingStats? = null,
    val statsLoading: Boolean = true,
    val statsError: Boolean = false,
    val clearingHistory: Boolean = false,
    val cacheInfo: ImageCacheInfo? = null,
    val cacheLoading: Boolean = true,
    val cacheError: Boolean = false,
    val clearingCache: Boolean = false,
    val updatePhase: UpdatePhase = UpdatePhase.IDLE,
    val availableRelease: NativeRelease? = null,
    val updateDialogVisible: Boolean = false,
    val notice: String? = null,
)

class SettingsViewModel(
    private val historyRepository: ReadingHistoryRepository,
    private val writeCoordinator: ReadingProgressWriteCoordinator,
    private val imageCacheRepository: ImageCacheRepository,
    private val updateRepository: UpdateRepository,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
    autoLoad: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState = _uiState.asStateFlow()
    private var statsGeneration = 0L
    private var statsJob: Job? = null
    private var cacheJob: Job? = null
    private var updateJob: Job? = null
    private var historyJob: Job? = null

    init {
        if (autoLoad) {
            refreshStats()
            refreshCacheInfo()
        }
    }

    fun refreshStats(showLoading: Boolean = true) {
        val generation = ++statsGeneration
        statsJob?.cancel()
        if (showLoading) {
            _uiState.update { it.copy(statsLoading = true, statsError = false) }
        } else {
            _uiState.update { it.copy(statsError = false) }
        }
        statsJob = viewModelScope.launch {
            loadStats(generation)
        }
    }

    fun clearHistory() {
        if (historyJob?.isActive == true) return
        ++statsGeneration
        statsJob?.cancel()
        _uiState.update { it.copy(clearingHistory = true, statsError = false) }
        historyJob = viewModelScope.launch {
            try {
                writeCoordinator.invalidateAndWrite(null) {
                    historyRepository.clearAll()
                }
                val generation = ++statsGeneration
                _uiState.update {
                    it.copy(
                        stats = ReadingStats(),
                        statsLoading = false,
                        statsError = false,
                        notice = "阅读历史已清除，收藏不受影响",
                    )
                }
                loadStats(generation, showLoading = false)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(notice = "清除阅读历史失败，请稍后重试") }
                refreshStats(showLoading = false)
            } finally {
                _uiState.update { it.copy(clearingHistory = false) }
            }
        }
    }

    fun refreshCacheInfo() {
        if (cacheJob?.isActive == true || _uiState.value.clearingCache) return
        _uiState.update { it.copy(cacheLoading = true, cacheError = false) }
        cacheJob = viewModelScope.launch {
            try {
                val info = imageCacheRepository.getInfo()
                _uiState.update {
                    it.copy(cacheInfo = info, cacheLoading = false, cacheError = false)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(cacheLoading = false, cacheError = true) }
            }
        }
    }

    fun clearImageCache() {
        if (_uiState.value.clearingCache) return
        cacheJob?.cancel()
        _uiState.update { it.copy(clearingCache = true, cacheError = false) }
        cacheJob = viewModelScope.launch {
            try {
                val info = imageCacheRepository.clear()
                _uiState.update {
                    it.copy(
                        cacheInfo = info,
                        cacheLoading = false,
                        cacheError = false,
                        notice = "图片缓存已清除",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: ImageCacheClearException) {
                _uiState.update {
                    it.copy(
                        cacheInfo = error.cacheInfo,
                        cacheLoading = false,
                        cacheError = true,
                        notice = "图片缓存未完全清除，请重试",
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        cacheLoading = false,
                        cacheError = true,
                        notice = "清除图片缓存失败，请稍后重试",
                    )
                }
            } finally {
                _uiState.update { it.copy(clearingCache = false) }
            }
        }
    }

    fun checkForUpdates() {
        if (updateJob?.isActive == true) return
        _uiState.update {
            it.copy(
                updatePhase = UpdatePhase.CHECKING,
                updateDialogVisible = false,
            )
        }
        updateJob = viewModelScope.launch {
            try {
                when (val result = updateRepository.check(currentVersion)) {
                    UpdateCheckResult.NoNativeRelease -> _uiState.update {
                        it.copy(
                            updatePhase = UpdatePhase.NO_NATIVE_RELEASE,
                            availableRelease = null,
                        )
                    }
                    UpdateCheckResult.UpToDate -> _uiState.update {
                        it.copy(
                            updatePhase = UpdatePhase.UP_TO_DATE,
                            availableRelease = null,
                        )
                    }
                    is UpdateCheckResult.UpdateAvailable -> _uiState.update {
                        it.copy(
                            updatePhase = UpdatePhase.UPDATE_AVAILABLE,
                            availableRelease = result.release,
                            updateDialogVisible = true,
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(updatePhase = UpdatePhase.FAILED, availableRelease = null)
                }
            }
        }
    }

    fun showUpdateDialog() {
        if (_uiState.value.availableRelease != null) {
            _uiState.update { it.copy(updateDialogVisible = true) }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(updateDialogVisible = false) }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(notice = message) }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun currentVersionLabel(): String =
        if (currentVersion.isBlank()) UNKNOWN_VERSION else currentVersion

    private suspend fun loadStats(generation: Long, showLoading: Boolean = true) {
        try {
            val stats = writeCoordinator.read { historyRepository.getReadingStats() }
            if (generation != statsGeneration) return
            _uiState.update {
                it.copy(stats = stats, statsLoading = false, statsError = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (generation != statsGeneration) return
            _uiState.update {
                it.copy(statsLoading = false, statsError = true)
            }
        }
    }
}

fun formatBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    if (safeBytes < 1024L) return "$safeBytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = safeBytes.toDouble()
    var unitIndex = -1
    do {
        value /= 1024.0
        unitIndex++
    } while (value >= 1024.0 && unitIndex < units.lastIndex)
    return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
}
