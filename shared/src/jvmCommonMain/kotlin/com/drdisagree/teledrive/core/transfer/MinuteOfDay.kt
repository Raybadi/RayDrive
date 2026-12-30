package com.drdisagree.teledrive.core.transfer

import java.time.LocalTime

fun minuteOfDay(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
