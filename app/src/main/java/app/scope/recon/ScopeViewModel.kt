package app.scope.recon

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.scope.recon.data.Ap
import app.scope.recon.data.Archive
import app.scope.recon.data.Dossier
import app.scope.recon.data.LocalNode
import app.scope.recon.data.LocalSurvey
import app.scope.recon.data.ReconEngine
import app.scope.recon.data.ReconResult
import app.scope.recon.data.ReconStore
import app.scope.recon.data.Scanner
import app.scope.recon.data.WifiScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ScopeViewModel(app: Application) : AndroidViewModel(app) {

    private val _steps = MutableStateFlow<List<String>>(emptyList())
    val steps: StateFlow<List<String>> = _steps.asStateFlow()

    var scanning by mutableStateOf(false)
        private set

    /** True while the passive+active expansion is running after the base dossier. */
    var deepening by mutableStateOf(false)
        private set

    var deep by mutableStateOf(true)
        private set

    var dossier by mutableStateOf<Dossier?>(null)
        private set

    var recon by mutableStateOf<ReconResult?>(null)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var archive by mutableStateOf<List<Dossier>>(emptyList())
        private set

    var aps by mutableStateOf<List<Ap>>(emptyList())
        private set

    var lastQuery by mutableStateOf("")
        private set

    /** Live probe of the phone's own network, shown on the landing screen. */
    var localNode by mutableStateOf<LocalNode?>(null)
        private set

    var surveying by mutableStateOf(false)
        private set

    init {
        reloadArchive()
        surveyLocal()
    }

    fun surveyLocal() {
        if (surveying) return
        viewModelScope.launch {
            surveying = true
            try {
                localNode = LocalSurvey.run(getApplication())
            } catch (_: Exception) {
                localNode = LocalNode()
            } finally {
                surveying = false
            }
        }
    }

    fun setDeepMode(value: Boolean) {
        deep = value
    }

    fun runScan(raw: String) {
        if (scanning) return
        val q = raw.trim()
        if (q.isEmpty()) {
            error = "Enter a domain or URL"
            return
        }
        lastQuery = q
        viewModelScope.launch {
            scanning = true
            deepening = false
            error = null
            dossier = null
            recon = null
            _steps.value = emptyList()

            try {
                val base = Scanner { line -> _steps.update { it + line } }.scan(q)
                dossier = base
                Archive.save(getApplication(), base)
                reloadArchive()

                // Expansion is meaningless for a bare IP: there are no names to enumerate.
                val isIp = q.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))
                if (deep && !isIp) {
                    deepening = true
                    val result = ReconEngine { line -> _steps.update { it + line } }
                        .run(getApplication(), q, base)
                    recon = result
                    ReconStore.save(getApplication(), result)
                }
            } catch (e: Exception) {
                error = e.message ?: "Scan failed"
            } finally {
                scanning = false
                deepening = false
            }
        }
    }

    fun show(d: Dossier) {
        dossier = d
        recon = ReconStore.load(getApplication(), d.host)
        error = null
        lastQuery = d.host
    }

    fun clearResult() {
        dossier = null
        recon = null
        error = null
        _steps.value = emptyList()
    }

    fun refreshRadar() {
        aps = WifiScanner.snapshot(getApplication())
    }

    fun reloadArchive() {
        archive = Archive.load(getApplication())
    }

    fun delete(host: String) {
        Archive.remove(getApplication(), host)
        reloadArchive()
    }

    fun clearArchive() {
        Archive.clear(getApplication())
        reloadArchive()
    }
}
