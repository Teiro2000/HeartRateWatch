package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunCsvTest {

    private val walk = RunSummary(
        startedAtMillis = 1_000L, durationSeconds = 600, distanceMeters = 1_500f, avgPaceSecPerKm = 400,
        activityType = ActivityType.WALK, packWeightLb = 35f, stoppedSeconds = 0, reachedTarget = true
    )
    private val ride = RunSummary(
        startedAtMillis = 2_000L, durationSeconds = 1800, distanceMeters = 10_250.5f, avgPaceSecPerKm = 144,
        best1kmSeconds = 130, best5kmSeconds = 700, best10kmSeconds = 1500,
        activityType = ActivityType.BIKE, stoppedSeconds = 125
    )

    @Test
    fun savedSessionsReadBackUnchanged() {
        assertEquals(listOf(walk, ride), RunCsv.parse(RunCsv.serialize(listOf(walk, ride))))
    }

    @Test
    fun anExportWithItsHeaderReadsBack() {
        val export = RunCsv.HEADER + "\r\n" + RunCsv.serialize(listOf(walk, ride)).replace("\n", "\r\n") + "\r\n"
        assertEquals(listOf(walk, ride), RunCsv.parse(export))
    }

    @Test
    fun theHeaderNamesEveryColumnAndNoHeartRate() {
        assertEquals(RunCsv.serialize(listOf(ride)).split(",").size, RunCsv.HEADER.split(",").size)
        assertTrue("bpm" !in RunCsv.HEADER)
    }

    @Test
    fun aFourteenColumnLineWithHeartRateDropsOnlyTheHeartRate() {
        val old = "1000,600,100,120,90,1500.0,400,-1,-1,-1,WALK,35.0,0,true"
        assertEquals(listOf(walk), RunCsv.parse(old))
    }

    @Test
    fun aThirteenColumnLineHasNoStar() {
        val old = "2000,1800,150,170,120,10250.5,144,130,700,1500,BIKE,0.0,125"
        assertEquals(listOf(ride), RunCsv.parse(old))
    }

    @Test
    fun anElevenColumnOldLineIsNotMistakenForACurrentOne() {
        // The oldest format has as many columns as the current one: heart rate where the distance now is.
        val old = "3000,1200,150,170,120,5000.0,240,230,1190,-1,STATIONARY_BIKE"
        assertEquals(
            listOf(
                RunSummary(
                    startedAtMillis = 3_000L, durationSeconds = 1200, distanceMeters = 5_000f, avgPaceSecPerKm = 240,
                    best1kmSeconds = 230, best5kmSeconds = 1190, activityType = ActivityType.STATIONARY_BIKE
                )
            ),
            RunCsv.parse(old)
        )
    }

    @Test
    fun theHeaderOfAnOldExportIsSkippedToo() {
        val old = "started_at_millis,duration_seconds,avg_bpm,max_bpm,min_bpm,distance_meters,avg_pace_sec_per_km," +
            "best_1km_seconds,best_5km_seconds,best_10km_seconds,activity_type,pack_weight_lb,stopped_seconds,reached_target\n" +
            "1000,600,0,0,0,1500.0,400,-1,-1,-1,WALK,35.0,0,true"
        assertEquals(listOf(walk), RunCsv.parse(old))
    }

    @Test
    fun linesThatAreNotSessionsAreIgnored() {
        assertTrue(RunCsv.parse(null).isEmpty())
        assertTrue(RunCsv.parse("\nnot,a,session\n1,2,3,4,5,6,7,8,9,10,11,12\n").isEmpty())
    }
}
