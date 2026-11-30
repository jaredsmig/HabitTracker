package com.breakingbadhabits.app.ui.lab

import androidx.lifecycle.ViewModel
import com.breakingbadhabits.app.data.update.BuildNotesRepository
import com.breakingbadhabits.app.data.update.BuildNotesState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Lab build notes for whichever screen shows them (the Lab banner, the Lab list). The notes
 * themselves are cached app-wide in [BuildNotesRepository], so every screen shares one fetch.
 */
@HiltViewModel
class BuildNotesViewModel @Inject constructor(
    private val repo: BuildNotesRepository,
) : ViewModel() {
    /** Notes by PR number. A PR that was never asked for is missing. */
    val notes: StateFlow<Map<Int, BuildNotesState>> = repo.state

    /** Fetches what isn't loaded yet. Cheap to call again: loaded parts are never re-fetched. */
    fun load(pr: Int, branch: String) = repo.request(pr, branch)
}
