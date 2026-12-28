package hu.maus145.dashboard.protocol

/**
 * Egyetlen igazságforrású (SSOT) bináris keret-enkódoló a 9600 bps HC-05 UART kapcsolathoz.
 */
object MausProtocol {

    fun encodeTuning(frame: TuningFrame): ByteArray {
        var flags = 0
        if (frame.mixMode == MixMode.SINGLE_STICK) flags = flags or (1 shl 0)
        if (frame.swapCh1Ch2) flags = flags or (1 shl 1)
        if (frame.revLeft) flags = flags or (1 shl 2)
        if (frame.revRight) flags = flags or (1 shl 3)
        if (frame.killSwitchActive) flags = flags or (1 shl 4)

        val ch1Trim = clampTrimByte(frame.ch1TrimUs)
        val ch2Trim = clampTrimByte(frame.ch2TrimUs)
        val deadband = frame.deadbandUs.coerceIn(
            ProtocolConstants.DEADBAND_MIN,
            ProtocolConstants.DEADBAND_MAX
        )
        val maxSpd = frame.maxSpeedPct.coerceIn(
            ProtocolConstants.MAX_SPD_MIN,
            ProtocolConstants.MAX_SPD_MAX
        )
        val mixRatio = frame.mixRatioPct.coerceIn(
            ProtocolConstants.MIX_RATIO_MIN,
            ProtocolConstants.MIX_RATIO_MAX
        )
        val slewRate = frame.slewRatePct.coerceIn(
            ProtocolConstants.SLEW_RATE_MIN,
            ProtocolConstants.SLEW_RATE_MAX
        )
        val auxCfg = ((frame.auxCh4.nibble and 0x0F) shl 4) or (frame.auxCh3.nibble and 0x0F)

        return byteArrayOf(
            ProtocolConstants.START_BYTE.toByte(),
            flags.coerceIn(0, ProtocolConstants.MAX_PAYLOAD_BYTE).toByte(),
            ch1Trim.toByte(),
            ch2Trim.toByte(),
            deadband.toByte(),
            maxSpd.toByte(),
            mixRatio.toByte(),
            slewRate.toByte(),
            auxCfg.coerceIn(0, ProtocolConstants.MAX_PAYLOAD_BYTE).toByte(),
            ProtocolConstants.END_BYTE.toByte()
        )
    }

    fun encodeEk2Tester(
        frame: Ek2TesterFrame,
        d9SafeClamp: Boolean = true
    ): ByteArray {
        val isD9 = frame.target == Ek2Target.D9_TURRET_SPINDLE
        val safeMode = if (isD9 && d9SafeClamp && frame.mode == Ek2Mode.TO_SWEEP) {
            Ek2Mode.NEUTRAL
        } else {
            frame.mode
        }

        var pulseX10 = frame.pulseX10Us.coerceIn(
            ProtocolConstants.PULSE_X10_MIN,
            ProtocolConstants.PULSE_X10_MAX
        )
        if (safeMode == Ek2Mode.NEUTRAL || safeMode == Ek2Mode.OFF) {
            pulseX10 = ProtocolConstants.PULSE_X10_NEUTRAL
        } else if (isD9 && d9SafeClamp) {
            pulseX10 = pulseX10.coerceIn(
                ProtocolConstants.D9_SAFE_X10_MIN,
                ProtocolConstants.D9_SAFE_X10_MAX
            )
        }

        val sweepSpd = frame.sweepSpeed.coerceIn(
            ProtocolConstants.SWEEP_SPD_MIN,
            ProtocolConstants.SWEEP_SPD_MAX
        )

        return byteArrayOf(
            ProtocolConstants.START_BYTE.toByte(),
            ProtocolConstants.CMD_TESTER_ID.toByte(),
            safeMode.code.toByte(),
            frame.target.code.toByte(),
            pulseX10.toByte(),
            sweepSpd.toByte(),
            ProtocolConstants.END_BYTE.toByte()
        )
    }

    fun encodeBenedini(frame: BenediniFrame): ByteArray {
        val pos = frame.encoderPos.coerceIn(
            ProtocolConstants.ENCODER_POS_MIN,
            ProtocolConstants.ENCODER_POS_MAX
        )
        val action = frame.action.code.coerceIn(0, ProtocolConstants.MAX_PAYLOAD_BYTE)
        return byteArrayOf(
            ProtocolConstants.START_BYTE.toByte(),
            ProtocolConstants.CMD_BENEDINI_ID.toByte(),
            pos.toByte(),
            action.toByte(),
            ProtocolConstants.END_BYTE.toByte()
        )
    }

    fun encodeSystem(command: SystemCommand): ByteArray {
        val cmdCode = command.code.coerceIn(0, ProtocolConstants.MAX_PAYLOAD_BYTE)
        return byteArrayOf(
            ProtocolConstants.START_BYTE.toByte(),
            ProtocolConstants.CMD_SYSTEM_ID.toByte(),
            cmdCode.toByte(),
            ProtocolConstants.END_BYTE.toByte()
        )
    }

    fun encodeDirectDrive(
        frame: DirectDriveFrame,
        d9SafeClamp: Boolean = true
    ): ByteArray {
        val d6 = frame.d6X10Us.coerceIn(
            ProtocolConstants.PULSE_X10_MIN,
            ProtocolConstants.PULSE_X10_MAX
        )
        val d7 = frame.d7X10Us.coerceIn(
            ProtocolConstants.PULSE_X10_MIN,
            ProtocolConstants.PULSE_X10_MAX
        )
        val d9 = if (d9SafeClamp) {
            frame.d9X10Us.coerceIn(
                ProtocolConstants.D9_SAFE_X10_MIN,
                ProtocolConstants.D9_SAFE_X10_MAX
            )
        } else {
            frame.d9X10Us.coerceIn(
                ProtocolConstants.PULSE_X10_MIN,
                ProtocolConstants.PULSE_X10_MAX
            )
        }
        return byteArrayOf(
            ProtocolConstants.START_BYTE.toByte(),
            ProtocolConstants.CMD_DIRECT_DRIVE_ID.toByte(),
            d6.toByte(),
            d7.toByte(),
            d9.toByte(),
            ProtocolConstants.END_BYTE.toByte()
        )
    }

    fun hasValidFraming(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        if ((bytes.first().toInt() and 0xFF) != ProtocolConstants.START_BYTE) return false
        if ((bytes.last().toInt() and 0xFF) != ProtocolConstants.END_BYTE) return false
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            if (v > ProtocolConstants.MAX_PAYLOAD_BYTE) return false
        }
        return true
    }

    private fun clampTrimByte(trimUs: Int): Int {
        val clampedTrim = trimUs.coerceIn(
            ProtocolConstants.TRIM_MIN_US,
            ProtocolConstants.TRIM_MAX_US
        )
        return (ProtocolConstants.TRIM_CENTER_BYTE + clampedTrim)
            .coerceIn(0, ProtocolConstants.MAX_PAYLOAD_BYTE)
    }
}
