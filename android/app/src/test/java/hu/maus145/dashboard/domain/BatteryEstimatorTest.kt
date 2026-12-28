package hu.maus145.dashboard.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryEstimatorTest {

    @Test
    fun applyCalibration_clampsFactorAndHandlesNaN() {
        assertEquals(12.0f * 1.15f, BatteryEstimator.applyCalibration(12.0f, 1.50f), 0.01f)
        assertEquals(12.0f * 0.85f, BatteryEstimator.applyCalibration(12.0f, 0.50f), 0.01f)
        assertEquals(0f, BatteryEstimator.applyCalibration(Float.NaN, 1.0f), 0.01f)
    }

    @Test
    fun estimatePercent_matchesChemistries() {
        assertEquals(100, BatteryEstimator.estimatePercent(12.6f, BatteryChemistry.LIPO_3S))
        assertEquals(0, BatteryEstimator.estimatePercent(9.6f, BatteryChemistry.LIPO_3S))
        assertEquals(50, BatteryEstimator.estimatePercent(11.1f, BatteryChemistry.LIPO_3S))
        assertEquals(100, BatteryEstimator.estimatePercent(14.5f, BatteryChemistry.NIMH_10S))
    }

    @Test
    fun evaluateVminAlarm_dualThreshold() {
        assertEquals(VminAlarmLevel.OK, BatteryEstimator.evaluateVminAlarm(10.5f, BatteryChemistry.LIPO_3S))
        assertEquals(VminAlarmLevel.WARNING, BatteryEstimator.evaluateVminAlarm(10.4f, BatteryChemistry.LIPO_3S))
        assertEquals(VminAlarmLevel.CRITICAL, BatteryEstimator.evaluateVminAlarm(9.4f, BatteryChemistry.LIPO_3S))
    }

    @Test
    fun evaluateVminAlarm_followsBatteryType() {
        assertEquals(VminAlarmLevel.OK, BatteryEstimator.evaluateVminAlarm(7.4f, BatteryChemistry.LIPO_2S))
        assertEquals(VminAlarmLevel.WARNING, BatteryEstimator.evaluateVminAlarm(6.9f, BatteryChemistry.LIPO_2S))
        assertEquals(VminAlarmLevel.CRITICAL, BatteryEstimator.evaluateVminAlarm(6.3f, BatteryChemistry.LIPO_2S))
        assertEquals(VminAlarmLevel.CRITICAL, BatteryEstimator.evaluateVminAlarm(7.4f, BatteryChemistry.LIPO_3S))
        assertEquals(VminAlarmLevel.WRONG_BATTERY, BatteryEstimator.evaluateVminAlarm(9.6f, BatteryChemistry.LIPO_2S))
        assertEquals(VminAlarmLevel.NO_DATA, BatteryEstimator.evaluateVminAlarm(0f, BatteryChemistry.LIPO_2S))
    }
}
