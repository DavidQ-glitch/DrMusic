package com.drmusic.player.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drmusic.player.data.prefs.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: GithubRelease, val apk: GithubAsset) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data object Verifying : UpdateState
    data object Installing : UpdateState
    data object NeedsInstallPermission : UpdateState
    data class Error(val message: String) : UpdateState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repo: UpdateRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** true si el diálogo debe mostrarse (chequeo automático con resultado "disponible"). */
    private val _showDialog = MutableStateFlow(false)
    val showDialog: StateFlow<Boolean> = _showDialog.asStateFlow()

    private var autoChecked = false
    private val lastAvailable: UpdateState.Available?
        get() = _lastAvailable
    private var _lastAvailable: UpdateState.Available? = null

    init {
        viewModelScope.launch { _state.collect { if (it is UpdateState.Available) _lastAvailable = it } }
    }

    /** Chequeo silencioso al iniciar: como mucho cada 12 h y solo si el usuario lo permite. */
    fun autoCheck() {
        if (autoChecked) return
        autoChecked = true
        viewModelScope.launch {
            val s = settings.current()
            if (!s.checkUpdatesOnStart) return@launch
            val now = System.currentTimeMillis()
            if (now - settings.lastUpdateCheck() < 12 * 60 * 60 * 1000L) return@launch
            settings.setLastUpdateCheck(now)
            val r = repo.check()
            if (r is CheckResult.Available) {
                _state.value = UpdateState.Available(r.release, r.apk)
                _showDialog.value = true
            }
        }
    }

    fun checkNow() = viewModelScope.launch {
        _state.value = UpdateState.Checking
        settings.setLastUpdateCheck(System.currentTimeMillis())
        _state.value = when (val r = repo.check()) {
            is CheckResult.Available -> UpdateState.Available(r.release, r.apk).also { _showDialog.value = true }
            CheckResult.UpToDate -> UpdateState.UpToDate
            is CheckResult.Failed -> UpdateState.Error(r.reason)
        }
    }

    fun downloadAndInstall() {
        val available = _state.value as? UpdateState.Available ?: return
        _showDialog.value = true
        if (!repo.canInstall()) { _state.value = UpdateState.NeedsInstallPermission; return }
        viewModelScope.launch {
            try {
                _state.value = UpdateState.Downloading(0f)
                val file = repo.download(available.apk) { p -> _state.value = UpdateState.Downloading(p) }
                _state.value = UpdateState.Verifying
                repo.verify(file)?.let { reason ->
                    file.delete()
                    _state.value = UpdateState.Error(reason)
                    return@launch
                }
                _state.value = UpdateState.Installing
                repo.install(file)
            } catch (e: Exception) {
                _state.value = UpdateState.Error(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Reintenta con la última versión encontrada (p. ej. tras conceder el permiso de instalar apps). */
    fun retry() {
        val last = lastAvailable ?: run { checkNow(); return }
        _state.value = last
        downloadAndInstall()
    }

    fun dismissDialog() { _showDialog.value = false }
    fun openDialog() { _showDialog.value = true }
}
