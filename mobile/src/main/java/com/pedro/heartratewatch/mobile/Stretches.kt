package com.pedro.heartratewatch.mobile

import java.time.LocalDate
import kotlin.random.Random

/** The part of the body a stretch works on. A day's routine takes one stretch from each area, in this order. */
enum class StretchArea(val label: String) {
    UPPER_BACK("Upper back mobility"),
    CHEST("Chest and shoulders"),
    BACK("Back strength"),
    CORE("Core stability"),
    SIDES("Sides of the trunk"),
    HIPS("Hips and legs")
}

/** One move. [seconds] is how long to do it, on each side when [perSide]. [videoId] is a YouTube demonstration of it. */
data class Stretch(
    val id: String,
    val name: String,
    val area: StretchArea,
    val seconds: Int,
    val perSide: Boolean,
    val how: String,
    val videoId: String = ""
) {
    val videoUrl: String get() = "https://www.youtube.com/watch?v=$videoId"
}

/** Gentle stretches and mobility moves. The two-sided ones are done evenly on both sides. */
object Stretches {

    private fun move(id: String, name: String, area: StretchArea, seconds: Int, how: String, perSide: Boolean = false) =
        Stretch(id, name, area, seconds, perSide, how)

    /** A video of each move being done, picked from search results by its title. */
    private val VIDEO_IDS: Map<String, String> = mapOf(
        "cat_cow" to "1Y0YjXS9sKI",
        "thread_needle" to "uenqxybA9kU",
        "open_book" to "917w2gqZwZQ",
        "towel_extension" to "4TAdFE6VbVE",
        "chin_tuck" to "w4kf1ceqyQs",
        "doorway" to "069o76BafTk",
        "wall_angels" to "1UU4VvklQ44",
        "clasped_opener" to "UdU4XnU855Q",
        "wall_chest" to "c8ln_nWYMyM",
        "upper_trap" to "2BjJr20DN5c",
        "bird_dog" to "Y_NGGmPH8zA",
        "prone_y" to "DQFTp5n0uh0",
        "scap_squeeze" to "QN1oZVMMRjE",
        "prone_cobra" to "keErJXdp2lE",
        "swimmers" to "csPd3HMkRpQ",
        "dead_bug" to "8NBNM8haZx0",
        "side_plank" to "UurF0EhHFLg",
        "glute_bridge" to "4cogaFyhWA0",
        "pelvic_tilt" to "44D6Xc2Fkek",
        "front_plank_easy" to "pw-Rgw36ZJA",
        "child_side" to "YTAwpiX2Dsg",
        "standing_side" to "6ybJI7jsAK4",
        "seated_side" to "uY3OnQ1nb9I",
        "banana" to "Zpa0Gwu9HBA",
        "hip_flexor" to "F55tzqJggAY",
        "hamstring" to "UzYGpvw1IHg",
        "figure_four" to "cgK1yy_xjeM",
        "knees_chest" to "LugNxxfIdvo"
    )

    val ALL: List<Stretch> = (with(StretchArea.UPPER_BACK) {
        listOf(
            move("cat_cow", "Cat-cow", this, 60, "On hands and knees, slowly round your whole back up, then let it sink while lifting your chest. Move with your breath."),
            move("thread_needle", "Thread the needle", this, 30, "On hands and knees, slide one arm under your body, palm up, until that shoulder rests near the floor. Breathe into your upper back.", perSide = true),
            move("open_book", "Open book", this, 30, "Lie on your side, knees bent, arms straight in front. Open the top arm across to the other side, following it with your eyes. Keep your knees together.", perSide = true),
            move("towel_extension", "Towel back extension", this, 60, "Lie on your back with a rolled towel across your shoulder blades, hands behind your head. Let your upper back relax over it."),
            move("chin_tuck", "Chin tucks", this, 45, "Sit or stand tall and draw your chin straight back, making a double chin. Hold two seconds, release, repeat.")
        )
    } + with(StretchArea.CHEST) {
        listOf(
            move("doorway", "Doorway chest stretch", this, 45, "Forearms on the door frame, elbows at shoulder height. Step through gently until the front of your chest stretches."),
            move("wall_angels", "Wall angels", this, 60, "Back, head and hips against a wall. Slide your arms up and down in a W-to-Y shape without letting your lower back arch away."),
            move("clasped_opener", "Clasped-hands opener", this, 30, "Clasp your hands behind your back, draw your shoulders back and down, and lift your hands a little. Keep your ribs down."),
            move("wall_chest", "One-arm wall stretch", this, 30, "Place one palm on a wall behind you at shoulder height and slowly turn your body away from it.", perSide = true),
            move("upper_trap", "Neck side stretch", this, 25, "Sit tall and let one ear drop towards that shoulder. Keep the other shoulder heavy.", perSide = true)
        )
    } + with(StretchArea.BACK) {
        listOf(
            move("bird_dog", "Bird dog", this, 40, "On hands and knees, reach one arm and the opposite leg out long, hips level. Hold a few seconds and return. The side is the leg you lift.", perSide = true),
            move("prone_y", "Prone Y raise", this, 45, "Lie face down, arms overhead in a Y. Lift your arms a few centimetres using your upper back, hold two seconds, lower."),
            move("scap_squeeze", "Shoulder blade squeezes", this, 45, "Elbows by your sides, squeeze your shoulder blades back and down, hold three seconds, relax."),
            move("prone_cobra", "Prone cobra", this, 30, "Lie face down, arms by your sides. Lift your chest slightly, turn your palms outward and keep your neck long."),
            move("swimmers", "Slow swimmers", this, 45, "Lie face down and alternately raise the opposite arm and leg a little, slowly and with control.")
        )
    } + with(StretchArea.CORE) {
        listOf(
            move("dead_bug", "Dead bug", this, 60, "On your back, arms up, knees bent over hips. Lower the opposite arm and leg while your lower back stays in contact with the floor, then switch."),
            move("side_plank", "Side plank (knees or feet)", this, 20, "Prop on one forearm, body in a straight line from head to knees or feet.", perSide = true),
            move("glute_bridge", "Glute bridge", this, 45, "On your back, knees bent. Squeeze your glutes and lift your hips until your body is straight from knees to shoulders. Hold or repeat slowly."),
            move("pelvic_tilt", "Pelvic tilts", this, 45, "On your back, knees bent, gently flatten your lower back into the floor, then release. Slow and small."),
            move("front_plank_easy", "Easy front plank", this, 30, "On forearms and knees or toes, brace your stomach and keep a straight line. Breathe throughout.")
        )
    } + with(StretchArea.SIDES) {
        listOf(
            move("child_side", "Child's pose side reach", this, 30, "Sit back on your heels, arms forward, then walk both hands to one side to stretch the other side of your back.", perSide = true),
            move("standing_side", "Standing side reach", this, 30, "Stand tall, reach one arm overhead and lean away from it without twisting.", perSide = true),
            move("seated_side", "Seated side bend", this, 30, "Sit cross-legged, one hand on the floor, and arch the other arm over towards that side.", perSide = true),
            move("banana", "Lying banana stretch", this, 30, "Lie on your back, arms overhead, and walk your feet and hands to one side so your body makes a gentle curve.", perSide = true)
        )
    } + with(StretchArea.HIPS) {
        listOf(
            move("hip_flexor", "Half-kneeling hip flexor", this, 30, "Kneel on one knee, tuck your hips under and shift forward until the front of the back leg's hip stretches. The side is the knee on the floor.", perSide = true),
            move("hamstring", "Lying hamstring stretch", this, 30, "On your back, loop a towel around one foot and raise that straight leg until you feel the back of your thigh.", perSide = true),
            move("figure_four", "Figure-four glute stretch", this, 30, "On your back, cross one ankle over the other knee and draw the bottom leg towards you.", perSide = true),
            move("knees_chest", "Knees to chest", this, 45, "On your back, hug both knees in and rock gently, letting your lower back relax.")
        )
    }).withVideos()

    fun byId(id: String): Stretch? = ALL.firstOrNull { it.id == id }

    private fun List<Stretch>.withVideos() = map { it.copy(videoId = VIDEO_IDS[it.id].orEmpty()) }

    /** Random stretches, none of them in [previous] (so no day repeats the one before): one for each area. */
    fun pickRoutine(previous: Collection<String> = emptyList(), random: Random = Random.Default): List<Stretch> =
        StretchArea.entries.map { area ->
            val options = ALL.filter { it.area == area }
            options.filter { it.id !in previous }.ifEmpty { options }.random(random)
        }

    /** Roughly how long a routine takes, in whole minutes. */
    fun minutes(routine: List<Stretch>): Int =
        (routine.sumOf { it.seconds * (if (it.perSide) 2 else 1) + 10 } + 30) / 60

    /**
     * Days in a row with the stretches done, ending today -- or yesterday, since today's can still be
     * done. Any earlier gap ends the streak.
     */
    fun streakDays(done: Set<LocalDate>, today: LocalDate = LocalDate.now()): Int {
        var day = if (today in done) today else today.minusDays(1)
        var days = 0
        while (day in done) {
            days++
            day = day.minusDays(1)
        }
        return days
    }
}
