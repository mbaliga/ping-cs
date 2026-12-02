package com.asoc.ping.ui.models

import android.app.ActivityManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.ai.AsomProbe
import com.asoc.ping.data.ai.AsomStatus
import com.asoc.ping.data.ai.Catalogue
import com.asoc.ping.data.ai.ModelCatalogue
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.ai.ProviderPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ModelsUi(
    val catalogue: Catalogue = Catalogue(),
    val deviceRamMb: Long = 0,
    val asom: AsomStatus? = null,
    val checking: Boolean = false,
    val activePreset: ProviderPreset? = null,
    val activeModel: String? = null,
    val message: String? = null,
)

class ModelsViewModel(private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(ModelsUi())
    val ui: StateFlow<ModelsUi> = _ui.asStateFlow()
    private val probe = AsomProbe(c.okHttpClient)

    init {
        viewModelScope.launch {
            val cat = withContext(Dispatchers.IO) {
                runCatching { c.appContext.assets.open("models/catalogue.v1.json").use { ModelCatalogue.parse(it.readBytes().toString(Charsets.UTF_8)) } }.getOrDefault(Catalogue())
            }
            val mem = ActivityManager.MemoryInfo().also { (c.appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
            _ui.update { it.copy(catalogue = cat, deviceRamMb = mem.totalMem / (1024 * 1024)) }
            refreshActive()
        }
    }

    private fun refreshActive() {
        val preset = c.settingsStore.aiPreset?.let { runCatching { ProviderPreset.valueOf(it) }.getOrNull() }
        _ui.update { it.copy(activePreset = preset, activeModel = c.settingsStore.aiModel ?: preset?.defaultModel) }
    }

    /** One loopback request, on the user's tap. */
    fun checkAsom() {
        _ui.update { it.copy(checking = true) }
        viewModelScope.launch {
            val s = probe.check()
            _ui.update { it.copy(asom = s, checking = false) }
        }
    }

    /** Make an ASOM model the provider for every AI task. Suggestions stay PENDING until you accept them. */
    fun useAsomModel(id: String) {
        c.settingsStore.aiPreset = ProviderPreset.ASOM.name
        c.settingsStore.aiBaseUrl = null
        c.settingsStore.aiModel = id
        refreshActive()
        _ui.update { it.copy(message = "AI suggestions now come from $id on this phone") }
    }
}
