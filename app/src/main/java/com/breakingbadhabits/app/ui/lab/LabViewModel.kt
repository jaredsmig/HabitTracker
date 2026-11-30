package com.breakingbadhabits.app.ui.lab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.app.data.update.ApkInstaller
import com.breakingbadhabits.app.data.update.AppSwitcher
import com.breakingbadhabits.app.data.update.OtherApp
import com.breakingbadhabits.app.data.update.UpdateRepository
import com.breakingbadhabits.core.PreviewBuild
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LabUi(
    val builds: List<PreviewBuild> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val installingPr: Int? = null,
    val lab: OtherApp = OtherApp(false, null, null),
    val canInstall: Boolean = true,
)

/**
 * Feature builds: one per open PR. In the real app, picking one installs it into BBH Lab (a
 * separate app, so nothing touches your progress). In BBH Lab, picking one swaps the build Lab is
 * running. Either way Android asks you to confirm the install.
 */
@HiltViewModel
class LabViewModel @Inject constructor(
    private val updates: UpdateRepository,
    private val installer: ApkInstaller,
    private val switcher: AppSwitcher,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(LabUi())
    val ui: StateFlow<LabUi> = _ui.asStateFlow()

    val isLab = AppChannel.isLab
    val version: String = BuildConfig.VERSION_NAME
    val repo: String = BuildConfig.UPDATE_REPO

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, error = null, lab = switcher.lab(), canInstall = installer.canInstall()) }
            val result = updates.labBuilds()
            _ui.update { s ->
                result.fold(
                    onSuccess = { list -> s.copy(builds = list, loading = false) },
                    onFailure = { e -> s.copy(loading = false, error = e.message ?: "Couldn't reach GitHub") },
                )
            }
            result.getOrNull()?.maxOfOrNull { it.builtAt }?.let { settings.markBuildsSeen(it) }
        }
    }

    /** Is this build the one sitting in BBH Lab right now? */
    fun isInLab(build: PreviewBuild): Boolean =
        if (isLab) build.isCurrent else _ui.value.lab.installed && _ui.value.lab.labPr == build.pr

    /**
     * True when BBH Lab is on this PR but an older build of it: the PR got a new push since.
     * Version names are stamped by CI on both sides ("1.0.16-pr1-fast"), so they compare exactly.
     */
    fun isStale(build: PreviewBuild): Boolean {
        if (!isInLab(build) || build.versionName.isBlank()) return false
        val installed = if (isLab) version else _ui.value.lab.versionName
        return installed != null && installed != build.versionName
    }

    fun tryBuild(build: PreviewBuild) {
        val stale = isStale(build)
        if (!isLab && isInLab(build) && !stale) {
            switcher.openLab()
            return
        }
        if (_ui.value.installingPr != null || (isLab && build.isCurrent && !stale)) return
        viewModelScope.launch {
            _ui.update { it.copy(installingPr = build.pr) }
            try {
                if (!installer.install(build.apkAssetUrl, build.releaseUrl)) {
                    _ui.update { it.copy(error = "Couldn't start the install for PR #${build.pr}") }
                }
            } finally {
                _ui.update { it.copy(installingPr = null) }
            }
        }
    }

    fun openLab() = switcher.openLab()

    fun allowInstalls() = installer.openInstallPermissionSettings()

    fun openPr(pr: Int) = installer.openUrl("https://github.com/$repo/pull/$pr")
}
