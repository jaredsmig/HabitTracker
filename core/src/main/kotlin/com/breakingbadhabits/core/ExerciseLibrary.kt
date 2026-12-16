package com.breakingbadhabits.core

/** The muscle group an exercise mainly works, for filtering the library. */
enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    CORE("Core"),
    FULL_BODY("Full body"),
    ;

    companion object {
        fun of(name: String): MuscleGroup = entries.firstOrNull { it.name == name } ?: FULL_BODY
    }
}

enum class Equipment(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    EZ_BAR("EZ bar"),
    SMITH("Smith machine"),
    BAND("Band"),
    OTHER("Other"),
    ;

    companion object {
        fun of(name: String): Equipment = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

data class LibraryExercise(val id: Long, val name: String, val muscle: MuscleGroup, val equipment: Equipment)

/**
 * The built-in exercises. They are written into the exercises table by id whenever the Lift tab
 * opens, so a renamed or added lift reaches the phone with the next build. The ids are fixed
 * forever: logged sets point at them. Only ever add new ones at the end, with new ids. Custom
 * exercises get ids from [CUSTOM_BASE] up, so the two can never collide.
 */
object ExerciseLibrary {
    const val CUSTOM_BASE = 100_000L

    fun isBuiltIn(id: Long): Boolean = id in 1 until CUSTOM_BASE

    private fun e(id: Long, name: String, muscle: MuscleGroup, equipment: Equipment) =
        LibraryExercise(id, name, muscle, equipment)

    val all: List<LibraryExercise> = listOf(
        // Chest
        e(1, "Bench Press (Barbell)", MuscleGroup.CHEST, Equipment.BARBELL),
        e(2, "Incline Bench Press (Barbell)", MuscleGroup.CHEST, Equipment.BARBELL),
        e(3, "Decline Bench Press (Barbell)", MuscleGroup.CHEST, Equipment.BARBELL),
        e(4, "Bench Press (Dumbbell)", MuscleGroup.CHEST, Equipment.DUMBBELL),
        e(5, "Incline Bench Press (Dumbbell)", MuscleGroup.CHEST, Equipment.DUMBBELL),
        e(6, "Chest Fly (Dumbbell)", MuscleGroup.CHEST, Equipment.DUMBBELL),
        e(7, "Cable Fly", MuscleGroup.CHEST, Equipment.CABLE),
        e(8, "Chest Press (Machine)", MuscleGroup.CHEST, Equipment.MACHINE),
        e(9, "Pec Deck", MuscleGroup.CHEST, Equipment.MACHINE),
        e(10, "Push-up", MuscleGroup.CHEST, Equipment.BODYWEIGHT),
        e(11, "Chest Dip", MuscleGroup.CHEST, Equipment.BODYWEIGHT),
        e(12, "Bench Press (Smith Machine)", MuscleGroup.CHEST, Equipment.SMITH),
        // Back
        e(13, "Deadlift (Barbell)", MuscleGroup.BACK, Equipment.BARBELL),
        e(14, "Bent Over Row (Barbell)", MuscleGroup.BACK, Equipment.BARBELL),
        e(15, "Pendlay Row (Barbell)", MuscleGroup.BACK, Equipment.BARBELL),
        e(16, "T-Bar Row", MuscleGroup.BACK, Equipment.BARBELL),
        e(17, "One Arm Row (Dumbbell)", MuscleGroup.BACK, Equipment.DUMBBELL),
        e(18, "Pull-up", MuscleGroup.BACK, Equipment.BODYWEIGHT),
        e(19, "Chin-up", MuscleGroup.BACK, Equipment.BODYWEIGHT),
        e(20, "Lat Pulldown (Cable)", MuscleGroup.BACK, Equipment.CABLE),
        e(21, "Seated Cable Row", MuscleGroup.BACK, Equipment.CABLE),
        e(22, "Seated Row (Machine)", MuscleGroup.BACK, Equipment.MACHINE),
        e(23, "Straight Arm Pulldown (Cable)", MuscleGroup.BACK, Equipment.CABLE),
        e(24, "Back Extension", MuscleGroup.BACK, Equipment.BODYWEIGHT),
        e(25, "Inverted Row", MuscleGroup.BACK, Equipment.BODYWEIGHT),
        e(26, "Shrug (Barbell)", MuscleGroup.BACK, Equipment.BARBELL),
        e(27, "Shrug (Dumbbell)", MuscleGroup.BACK, Equipment.DUMBBELL),
        // Shoulders
        e(28, "Overhead Press (Barbell)", MuscleGroup.SHOULDERS, Equipment.BARBELL),
        e(29, "Shoulder Press (Dumbbell)", MuscleGroup.SHOULDERS, Equipment.DUMBBELL),
        e(30, "Arnold Press (Dumbbell)", MuscleGroup.SHOULDERS, Equipment.DUMBBELL),
        e(31, "Shoulder Press (Machine)", MuscleGroup.SHOULDERS, Equipment.MACHINE),
        e(32, "Lateral Raise (Dumbbell)", MuscleGroup.SHOULDERS, Equipment.DUMBBELL),
        e(33, "Lateral Raise (Cable)", MuscleGroup.SHOULDERS, Equipment.CABLE),
        e(34, "Front Raise (Dumbbell)", MuscleGroup.SHOULDERS, Equipment.DUMBBELL),
        e(35, "Rear Delt Fly (Dumbbell)", MuscleGroup.SHOULDERS, Equipment.DUMBBELL),
        e(36, "Reverse Pec Deck", MuscleGroup.SHOULDERS, Equipment.MACHINE),
        e(37, "Face Pull (Cable)", MuscleGroup.SHOULDERS, Equipment.CABLE),
        e(38, "Upright Row (Barbell)", MuscleGroup.SHOULDERS, Equipment.BARBELL),
        // Biceps
        e(39, "Bicep Curl (Barbell)", MuscleGroup.BICEPS, Equipment.BARBELL),
        e(40, "Bicep Curl (Dumbbell)", MuscleGroup.BICEPS, Equipment.DUMBBELL),
        e(41, "Hammer Curl (Dumbbell)", MuscleGroup.BICEPS, Equipment.DUMBBELL),
        e(42, "Preacher Curl (EZ Bar)", MuscleGroup.BICEPS, Equipment.EZ_BAR),
        e(43, "Incline Curl (Dumbbell)", MuscleGroup.BICEPS, Equipment.DUMBBELL),
        e(44, "Bicep Curl (Cable)", MuscleGroup.BICEPS, Equipment.CABLE),
        e(45, "Concentration Curl (Dumbbell)", MuscleGroup.BICEPS, Equipment.DUMBBELL),
        // Triceps
        e(46, "Triceps Pushdown (Cable)", MuscleGroup.TRICEPS, Equipment.CABLE),
        e(47, "Overhead Triceps Extension (Cable)", MuscleGroup.TRICEPS, Equipment.CABLE),
        e(48, "Overhead Triceps Extension (Dumbbell)", MuscleGroup.TRICEPS, Equipment.DUMBBELL),
        e(49, "Skullcrusher (EZ Bar)", MuscleGroup.TRICEPS, Equipment.EZ_BAR),
        e(50, "Close Grip Bench Press (Barbell)", MuscleGroup.TRICEPS, Equipment.BARBELL),
        e(51, "Triceps Dip", MuscleGroup.TRICEPS, Equipment.BODYWEIGHT),
        e(52, "Triceps Kickback (Dumbbell)", MuscleGroup.TRICEPS, Equipment.DUMBBELL),
        // Forearms
        e(53, "Wrist Curl (Barbell)", MuscleGroup.FOREARMS, Equipment.BARBELL),
        e(54, "Farmer's Walk (Dumbbell)", MuscleGroup.FOREARMS, Equipment.DUMBBELL),
        // Quads
        e(55, "Squat (Barbell)", MuscleGroup.QUADS, Equipment.BARBELL),
        e(56, "Front Squat (Barbell)", MuscleGroup.QUADS, Equipment.BARBELL),
        e(57, "Goblet Squat (Dumbbell)", MuscleGroup.QUADS, Equipment.DUMBBELL),
        e(58, "Leg Press (Machine)", MuscleGroup.QUADS, Equipment.MACHINE),
        e(59, "Hack Squat (Machine)", MuscleGroup.QUADS, Equipment.MACHINE),
        e(60, "Leg Extension (Machine)", MuscleGroup.QUADS, Equipment.MACHINE),
        e(61, "Bulgarian Split Squat (Dumbbell)", MuscleGroup.QUADS, Equipment.DUMBBELL),
        e(62, "Lunge (Dumbbell)", MuscleGroup.QUADS, Equipment.DUMBBELL),
        e(63, "Step-up (Dumbbell)", MuscleGroup.QUADS, Equipment.DUMBBELL),
        e(64, "Squat (Smith Machine)", MuscleGroup.QUADS, Equipment.SMITH),
        // Hamstrings
        e(65, "Romanian Deadlift (Barbell)", MuscleGroup.HAMSTRINGS, Equipment.BARBELL),
        e(66, "Romanian Deadlift (Dumbbell)", MuscleGroup.HAMSTRINGS, Equipment.DUMBBELL),
        e(67, "Lying Leg Curl (Machine)", MuscleGroup.HAMSTRINGS, Equipment.MACHINE),
        e(68, "Seated Leg Curl (Machine)", MuscleGroup.HAMSTRINGS, Equipment.MACHINE),
        e(69, "Good Morning (Barbell)", MuscleGroup.HAMSTRINGS, Equipment.BARBELL),
        // Glutes
        e(70, "Hip Thrust (Barbell)", MuscleGroup.GLUTES, Equipment.BARBELL),
        e(71, "Glute Bridge", MuscleGroup.GLUTES, Equipment.BODYWEIGHT),
        e(72, "Hip Abduction (Machine)", MuscleGroup.GLUTES, Equipment.MACHINE),
        e(73, "Cable Kickback", MuscleGroup.GLUTES, Equipment.CABLE),
        e(74, "Sumo Deadlift (Barbell)", MuscleGroup.GLUTES, Equipment.BARBELL),
        // Calves
        e(75, "Standing Calf Raise (Machine)", MuscleGroup.CALVES, Equipment.MACHINE),
        e(76, "Seated Calf Raise (Machine)", MuscleGroup.CALVES, Equipment.MACHINE),
        e(77, "Calf Raise (Dumbbell)", MuscleGroup.CALVES, Equipment.DUMBBELL),
        // Core
        e(78, "Plank", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        e(79, "Crunch", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        e(80, "Hanging Leg Raise", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        e(81, "Cable Crunch", MuscleGroup.CORE, Equipment.CABLE),
        e(82, "Ab Wheel Rollout", MuscleGroup.CORE, Equipment.OTHER),
        e(83, "Russian Twist", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        e(84, "Sit-up", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        // Full body
        e(85, "Kettlebell Swing", MuscleGroup.FULL_BODY, Equipment.KETTLEBELL),
        e(86, "Power Clean (Barbell)", MuscleGroup.FULL_BODY, Equipment.BARBELL),
        e(87, "Thruster (Barbell)", MuscleGroup.FULL_BODY, Equipment.BARBELL),
        e(88, "Burpee", MuscleGroup.FULL_BODY, Equipment.BODYWEIGHT),
        // Added for the coach: home-gym and no-gear choices for each movement.
        e(89, "Bodyweight Squat", MuscleGroup.QUADS, Equipment.BODYWEIGHT),
        e(90, "Reverse Lunge", MuscleGroup.QUADS, Equipment.BODYWEIGHT),
        e(91, "Single Leg Glute Bridge", MuscleGroup.GLUTES, Equipment.BODYWEIGHT),
        e(92, "Pike Push-up", MuscleGroup.SHOULDERS, Equipment.BODYWEIGHT),
        e(93, "Superman", MuscleGroup.BACK, Equipment.BODYWEIGHT),
        e(94, "Pullover (Dumbbell)", MuscleGroup.BACK, Equipment.DUMBBELL),
        e(95, "Single Leg Romanian Deadlift (Dumbbell)", MuscleGroup.HAMSTRINGS, Equipment.DUMBBELL),
        e(96, "Floor Press (Dumbbell)", MuscleGroup.CHEST, Equipment.DUMBBELL),
        e(97, "Dead Bug", MuscleGroup.CORE, Equipment.BODYWEIGHT),
        e(98, "Renegade Row (Dumbbell)", MuscleGroup.BACK, Equipment.DUMBBELL),
    )

    /**
     * Search: every word typed must appear somewhere in the name, muscle or equipment, in any
     * order and any case. [muscle] narrows to one group; null means all.
     */
    fun <T> search(items: List<T>, query: String, muscle: MuscleGroup?, fields: (T) -> Triple<String, MuscleGroup, Equipment>): List<T> {
        val words = query.lowercase().split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        return items.filter { item ->
            val (name, m, eq) = fields(item)
            if (muscle != null && m != muscle) return@filter false
            val hay = "$name ${m.label} ${eq.label}".lowercase()
            words.all { it in hay }
        }
    }
}
