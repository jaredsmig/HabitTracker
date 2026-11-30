package com.breakingbadhabits.app.data.update

import com.breakingbadhabits.core.BranchDiff
import com.breakingbadhabits.core.BuildNotes
import com.breakingbadhabits.core.NoteLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Something read from GitHub: still coming, here, or failed with a reason in plain words. */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

/** A feature build's notes (from its PR description) and how its branch differs from main. */
data class BuildNotesState(
    val notes: Loadable<List<NoteLine>> = Loadable.Loading,
    val diff: Loadable<BranchDiff.Summary> = Loadable.Loading,
)

/**
 * Release notes for Lab builds, read live from GitHub: `pulls/<n>` for the description and
 * `compare/main...<branch>` for the commits. Two calls per PR, made only when someone opens the
 * notes, then kept in memory for as long as the app runs. Unauthenticated GitHub calls are
 * limited to 60 an hour, so nothing here polls; a failed part is fetched again only when the
 * notes are opened again or "Try again" is tapped.
 */
@Singleton
class BuildNotesRepository @Inject constructor(
    private val github: GithubReleases,
) {
    private val _state = MutableStateFlow<Map<Int, BuildNotesState>>(emptyMap())
    val state: StateFlow<Map<Int, BuildNotesState>> = _state.asStateFlow()

    // Its own scope, not a screen's: leaving the screen mid-fetch mustn't strand a PR on "Loading".
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Fetches whatever isn't loaded or loading yet for [pr]. [branch] may be blank: the PR's own
     * branch is used then. Safe to call on every expand; loaded parts are never fetched again.
     */
    fun request(pr: Int, branch: String) {
        scope.launch { load(pr, branch) }
    }

    private suspend fun load(pr: Int, branch: String) {
        if (!github.enabled) {
            _state.update { it + (pr to BuildNotesState(off, off)) }
            return
        }
        var wantNotes = false
        var wantDiff = false
        _state.update { all ->
            val cur = all[pr]
            wantNotes = cur == null || cur.notes is Loadable.Failed
            wantDiff = cur == null || cur.diff is Loadable.Failed
            if (!wantNotes && !wantDiff) all
            else all + (pr to BuildNotesState(
                notes = if (wantNotes) Loadable.Loading else cur!!.notes,
                diff = if (wantDiff) Loadable.Loading else cur!!.diff,
            ))
        }
        if (!wantNotes && !wantDiff) return

        var headRef = ""
        if (wantNotes || branch.isBlank()) {
            val pull = runCatching { github.pull(pr) }
            pull.getOrNull()?.let { headRef = it.head.ref }
            if (wantNotes) set(pr) {
                it.copy(notes = pull.fold(
                    onSuccess = { p -> Loadable.Ready(BuildNotes.parse(p.body)) },
                    onFailure = { e -> Loadable.Failed(friendly(e, "notes")) },
                ))
            }
        }
        if (wantDiff) {
            val name = branch.ifBlank { headRef }
            val diff: Loadable<BranchDiff.Summary> = if (name.isBlank()) {
                Loadable.Failed("Couldn't tell which branch this build came from.")
            } else runCatching { github.compare("main", name) }.fold(
                onSuccess = { c ->
                    Loadable.Ready(BranchDiff.summarize(
                        commits = c.commits.map { BranchDiff.Commit(it.commit.message, it.parents.size) },
                        totalCommits = c.totalCommits,
                    ))
                },
                onFailure = { e -> Loadable.Failed(friendly(e, "changes")) },
            )
            set(pr) { it.copy(diff = diff) }
        }
    }

    private fun set(pr: Int, change: (BuildNotesState) -> BuildNotesState) =
        _state.update { all -> all + (pr to change(all[pr] ?: BuildNotesState())) }

    private fun friendly(e: Throwable, what: String): String = when {
        e is GithubHttpException && e.code == 404 ->
            if (what == "changes") "GitHub no longer has this branch. The PR may be closed."
            else "GitHub has no such PR. It may have been deleted."
        e is GithubHttpException -> e.message ?: "GitHub said ${e.code}"
        e is IOException -> "Couldn't reach GitHub. Check the connection and try again."
        else -> "Couldn't read the $what from GitHub."
    }

    private companion object {
        val off = Loadable.Failed("This test build isn't linked to GitHub, so it has no notes.")
    }
}
