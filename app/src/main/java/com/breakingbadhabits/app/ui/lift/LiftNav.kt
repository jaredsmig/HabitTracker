package com.breakingbadhabits.app.ui.lift

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.breakingbadhabits.core.Focus

/**
 * The Lift tab's pages. "lift" is the tab itself; everything under "lift/" is a page opened from
 * it, and hides the bottom bar (see AppRoot).
 */
object LiftRoutes {
    const val HOME = "lift"
    const val WORKOUT = "lift/workout"
    const val HISTORY = "lift/history"
    const val EXERCISES = "lift/exercises"
    const val COACH = "lift/coach"
    const val COACH_SETUP = "lift/coach/setup"
    const val GENERATE = "lift/generate?focus={focus}"
    fun generate(focus: Focus? = null) = if (focus == null) "lift/generate" else "lift/generate?focus=${focus.name}"
    fun routine(id: Long) = "lift/routine/$id"
    fun session(id: Long) = "lift/session/$id"
    fun finished(id: Long) = "lift/finished/$id"
    fun exercise(id: Long) = "lift/exercise/$id"
}

fun NavGraphBuilder.liftGraph(nav: NavHostController) {
    val idArg = listOf(navArgument("id") { type = NavType.LongType })
    // Leaves the workout page only if it is still open, so a late "nothing to show" can't pop
    // whatever page came after it.
    val leaveWorkout: () -> Unit = { nav.popBackStack(LiftRoutes.WORKOUT, inclusive = true) }

    composable(LiftRoutes.HOME) {
        LiftHomeScreen(
            onWorkout = { nav.navigate(LiftRoutes.WORKOUT) { launchSingleTop = true } },
            onRoutine = { nav.navigate(LiftRoutes.routine(it)) },
            onSession = { nav.navigate(LiftRoutes.session(it)) },
            onHistory = { nav.navigate(LiftRoutes.HISTORY) },
            onExercises = { nav.navigate(LiftRoutes.EXERCISES) },
            onCoachPlan = { nav.navigate(LiftRoutes.COACH) },
            onCoachSetup = { nav.navigate(LiftRoutes.COACH_SETUP) },
            onGenerate = { nav.navigate(LiftRoutes.generate(it)) },
        )
    }
    composable(
        LiftRoutes.GENERATE,
        arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) {
        GenerateWorkoutScreen(
            onBack = { nav.popBackStack() },
            onSetup = { nav.navigate(LiftRoutes.COACH_SETUP) },
            // The workout replaces this page, so Back from it lands on the Lift tab.
            onWorkout = { nav.navigate(LiftRoutes.WORKOUT) { popUpTo(LiftRoutes.HOME); launchSingleTop = true } },
        )
    }
    composable(LiftRoutes.COACH) {
        CoachPlanScreen(
            onBack = { nav.popBackStack() },
            onSetup = { nav.navigate(LiftRoutes.COACH_SETUP) },
            onWorkout = { nav.navigate(LiftRoutes.WORKOUT) { launchSingleTop = true } },
        )
    }
    composable(LiftRoutes.COACH_SETUP) {
        CoachSetupScreen(
            onDone = { nav.popBackStack() },
            // The first time, show the new plan.
            onFirstPlan = { nav.navigate(LiftRoutes.COACH) { popUpTo(LiftRoutes.HOME) } },
        )
    }
    composable(LiftRoutes.WORKOUT) {
        ActiveWorkoutScreen(
            onBack = leaveWorkout,
            // The summary replaces the workout page, so Back from it lands on the Lift tab.
            onFinished = { id -> nav.navigate(LiftRoutes.finished(id)) { popUpTo(LiftRoutes.HOME) } },
            onExercise = { nav.navigate(LiftRoutes.exercise(it)) },
        )
    }
    composable("lift/routine/{id}", arguments = idArg) {
        RoutineEditScreen(onDone = { nav.popBackStack() })
    }
    composable("lift/session/{id}", arguments = idArg) {
        WorkoutDetailScreen(
            justFinished = false,
            onBack = { nav.popBackStack() },
            onExercise = { nav.navigate(LiftRoutes.exercise(it)) },
        )
    }
    composable("lift/finished/{id}", arguments = idArg) {
        WorkoutDetailScreen(
            justFinished = true,
            onBack = { nav.popBackStack() },
            onExercise = { nav.navigate(LiftRoutes.exercise(it)) },
        )
    }
    composable("lift/exercise/{id}", arguments = idArg) {
        ExerciseDetailScreen(onBack = { nav.popBackStack() }, onSession = { nav.navigate(LiftRoutes.session(it)) })
    }
    composable(LiftRoutes.HISTORY) {
        WorkoutHistoryScreen(onBack = { nav.popBackStack() }, onSession = { nav.navigate(LiftRoutes.session(it)) })
    }
    composable(LiftRoutes.EXERCISES) {
        ExercisesScreen(onBack = { nav.popBackStack() }, onExercise = { nav.navigate(LiftRoutes.exercise(it)) })
    }
}
