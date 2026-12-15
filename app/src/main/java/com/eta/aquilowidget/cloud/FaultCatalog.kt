package com.eta.aquilowidget.cloud

/**
 * Human-readable decoder for 3irobotix AIoT `fault`, `status`, `work_mode`,
 * `station_act`, `dust_action`, and tank state fields.
 *
 * Notice codes in the 21xx range are lifecycle status notices (e.g. 2105 = "Charging completed"),
 * NOT hardware faults.
 */
data class FaultInfo(
    val code: Int,
    val title: String,
    val detail: String = "",
    val isStatusNotice: Boolean = false,
)

object FaultCatalog {

    private val STATUS_NOTICES = setOf(
        2008, 2009, 2102, 2103, 2104, 2105, 2107, 2108, 2109, 2110, 2111, 2112, 2118,
    )

    private val FAULT_MAP: Map<Int, Pair<String, String>> = mapOf(
        100 to ("Hardware driver error" to "Restart the vacuum-mop."),
        500 to ("LiDAR timeout" to "Check that the laser turret can spin freely."),
        501 to ("Wheel lifted" to "Place the robot flat on the floor."),
        502 to ("Battery too low" to "Return the robot to the dock to charge."),
        503 to ("Dustbin missing" to "Install the dustbin firmly until it clicks."),
        504 to ("Compass sensor fault" to "Move away from strong magnetic interference."),
        505 to ("Failed to leave dock" to "Clear obstacles around the base station."),
        506 to ("Wall IR sensor error" to "Wipe the edge infrared sensors clean."),
        507 to ("Relocalization failed" to "Place the robot on the dock and retry."),
        508 to ("Uneven surface" to "Move the robot to a level floor or calibrate."),
        509 to ("Cliff sensor fault" to "Clean the bottom drop sensors."),
        510 to ("Bumper stuck" to "Tap the front bumper gently to free it."),
        511 to ("Return to dock failed" to "Clear obstacles along the path to the base."),
        512 to ("Place robot on dock" to "Manually place the robot onto the charging contacts."),
        513 to ("Navigation failed" to "Clear obstacles blocking the robot's path."),
        514 to ("Robot stuck" to "Free the robot from obstacles and resume."),
        515 to ("Dock clip exception" to "Check dock alignment and contacts."),
        516 to ("Battery temperature fault" to "Wait for battery temperature to normalize."),
        517 to ("System upgrading" to "Do not power off during firmware update."),
        518 to ("Waiting to charge" to "Charging before resuming cleaning."),
        519 to ("Main brush jammed" to "Remove tangled hair or debris from the roller."),
        520 to ("Side brush jammed" to "Check and clean the side brush."),
        521 to ("Water tank missing" to "Install the water tank properly."),
        522 to ("Mop pad missing" to "Attach the mop pad holder to mop."),
        523 to ("Dustbin full" to "Empty the dustbin or run dust collection."),
        524 to ("Power switch off" to "Turn on the robot's main power switch."),
        525 to ("Water tank empty" to "Refill the clean water tank."),
        526 to ("Mop pad dirty" to "Wash or replace the mop cloth."),
        527 to ("Dustbin full" to "Empty the dustbin before continuing."),
        529 to ("Tank or mop missing" to "Make sure the water tank and mop plate are installed."),
        530 to ("Battery temperature abnormal" to "Let the robot cool down or warm up."),
        531 to ("Battery temperature normal" to "Temperature has returned to normal."),
        533 to ("Standby timeout" to "Robot powered off after long standby."),
        534 to ("Low battery shutdown" to "Place robot on dock to recharge."),
        550 to ("Battery temperature abnormal" to "Wait for battery temperature to stabilize."),
        559 to ("Map creation failed" to "Clear obstacles in the navigation path."),
        560 to ("Side brush abnormal" to "Inspect the side brush for tangles."),
        561 to ("Vision sensor abnormal" to "Clean the front optical sensor."),
        562 to ("Edge IR sensor abnormal" to "Wipe the side infrared sensor."),
        563 to ("Dust compartment removed" to "Reinstall the dust compartment."),
        564 to ("2-in-1 tank removed" to "Reinstall the water/dust tank."),
        565 to ("Laser sensor obscured" to "Clear any object covering the LiDAR turret."),
        566 to ("Water tank removed" to "Reinstall the water tank."),
        567 to ("Brush motor overload" to "Clean the roller brush and bearings."),
        568 to ("Left wheel abnormal" to "Check the left drive wheel for debris."),
        569 to ("Right wheel abnormal" to "Check the right drive wheel for debris."),
        570 to ("Main brush abnormal" to "Inspect and clean the main brush."),
        572 to ("Inside restricted area" to "Move the robot out of the no-go zone."),
        573 to ("Suction fan abnormal" to "Clean the filter and restart the robot."),
        574 to ("LiDAR stuck" to "Check for hair or debris around the laser turret."),
        581 to ("Base clean water empty" to "Refill the base station fresh water tank."),
        582 to ("Base dirty water full" to "Empty the base station sewage tank."),
        583 to ("No fresh water tank" to "Install the clean water tank in the base."),
        584 to ("No dirty water tank" to "Install the sewage water tank in the base."),
        585 to ("No dirty water filter" to "Check the base washboard filter."),
        586 to ("Base dirty water full" to "Empty the base station sewage tank."),
        587 to ("Wash station disconnected" to "Check base station power and tray."),
        588 to ("Robot on carpet" to "Move off carpet to start mop mode."),
        589 to ("Couldn't reposition" to "Place on dock or recreate the map."),
        590 to ("Base empty fault" to "Close the base cover and check the filter."),
        591 to ("Dust bag full" to "Replace the base station dust bag."),
        592 to ("Filter cleaning" to "Wait a moment before starting dust collection."),
        593 to ("Base cover open" to "Close the base station top cover."),
        594 to ("Dust bag missing" to "Install a dust bag in the base station."),
        595 to ("Emptying failed" to "Ensure the robot is seated properly in the dock."),
        596 to ("Emptying failed" to "Ensure the robot is seated properly in the dock."),
        604 to ("Already emptying" to "Dust collection is already in progress."),
        611 to ("Couldn't reposition" to "Place robot on dock to relocalize."),
        612 to ("Map changed" to "Relocalization failed; place on dock."),
        645 to ("Roller missing" to "Install the mop roller properly."),
        646 to ("Roller abnormal" to "Inspect and clean the mop roller."),
        700 to ("Roller blocked" to "Check the mop roller for obstructions."),
        711 to ("Fresh water low" to "Refill or seat the clean water tank in the base."),
        712 to ("Dirty water full" to "Empty or seat the sewage tank in the base."),
        2000 to ("Dustbin full" to "Empty the dustbin."),
        2001 to ("Left brush blocked" to "Clean the left side brush."),
        2002 to ("Right brush blocked" to "Clean the right side brush."),
        2003 to ("Schedule skipped" to "Battery too low for scheduled clean."),
        2007 to ("Cleaning interrupted" to "Last cleaning cycle was interrupted."),
        2008 to ("Cleaning complete" to "Finished cleaning cycle."),
        2009 to ("Scheduled clean complete" to "Scheduled cleaning finished."),
        2010 to ("ToF sensor abnormal" to "Clean the front obstacle sensor."),
        2012 to ("Some areas unreachable" to "Doors or obstacles blocked part of the map."),
        2013 to ("Did not start from dock" to "Start from the base station for mop washing."),
        2014 to ("Carpet sensor abnormal" to "Clean the ultrasonic carpet sensor."),
        2015 to ("Base self-cleaning" to "Try again after base finishes self-clean."),
        2017 to ("Map creation failed" to "Do not move the base station while mapping."),
        2100 to ("Dock return interrupted" to "Return to dock was interrupted."),
        2101 to ("Charging interrupted" to "Robot moved off charging contacts."),
        2102 to ("Returning to dock" to "Heading back to base station."),
        2103 to ("Updating state" to "Robot is transitioning modes."),
        2104 to ("Returning to dock" to "User-initiated return to dock."),
        2105 to ("Charging completed" to "Battery is fully charged."),
        2106 to ("Charge-resume interrupted" to "Charge-and-resume cycle was interrupted."),
        2107 to ("Scheduled clean active" to "Running scheduled cleaning."),
        2108 to ("Relocalizing" to "Finding robot position on the floor map."),
        2109 to ("Deep cleaning" to "Second cleaning pass in progress."),
        2110 to ("Self-checking" to "Running startup diagnostics."),
        2111 to ("Creating map" to "Exploring rooms to build a floor map."),
        2112 to ("Creating map" to "Exploring rooms to build a floor map."),
        2114 to ("Clean dust compartment" to "Robot has cleaned for 15+ hours."),
        4002 to ("Map error" to "Reload or rebuild the floor map."),
    )

    fun decode(code: Int): FaultInfo? {
        if (code == 0) return null
        val entry = FAULT_MAP[code]
        val isNotice = code in STATUS_NOTICES
        return if (entry != null) {
            FaultInfo(code = code, title = entry.first, detail = entry.second, isStatusNotice = isNotice)
        } else {
            FaultInfo(
                code = code,
                title = if (isNotice) "Status #$code" else "Device Alert #$code",
                detail = "Code $code reported by robot firmware.",
                isStatusNotice = isNotice,
            )
        }
    }

    fun isActionableFault(code: Int): Boolean {
        return code != 0 && code !in STATUS_NOTICES
    }

    fun stationActionLabel(stationAct: Int, dustAction: Int, backToWash: Int): String? {
        return when {
            dustAction > 0 -> "Emptying dustbin"
            backToWash == 1 -> "Returning to wash mops"
            stationAct == 1 -> "Washing mop pads"
            stationAct == 2 -> "Air-drying mops"
            stationAct == 3 -> "Collecting dust"
            stationAct == 4 -> "Swapping water"
            stationAct == 5 -> "Emptying dustbin"
            stationAct == 11 -> "Cutting hair"
            stationAct > 0 -> "Base station busy"
            else -> null
        }
    }

    fun formatDurationMinutes(seconds: Int): String {
        if (seconds <= 0) return ""
        val mins = (seconds + 59) / 60
        return if (mins >= 60) {
            val h = mins / 60
            val m = mins % 60
            if (m > 0) "${h}h ${m}m" else "${h}h"
        } else {
            "${mins}m"
        }
    }

    // Standard 3irobotix work_mode sets (from PROTOCOL.md §6)
    private val WORK_MODES_CLEANING = setOf(1, 7, 25, 30, 36, 81)
    private val WORK_MODES_PAUSED = setOf(4, 9, 27, 31, 37, 82)
    private val WORK_MODES_RETURNING = setOf(5, 10, 11, 12, 21, 26, 32, 38, 47)
    private val WORK_MODES_ZONE = setOf(30, 31, 32, 35)

    fun isZoneWorkMode(workMode: Int): Boolean = workMode in WORK_MODES_ZONE

    fun isWorkModeCleaning(workMode: Int): Boolean = workMode in WORK_MODES_CLEANING
    fun isWorkModePaused(workMode: Int): Boolean = workMode in WORK_MODES_PAUSED
    fun isWorkModeReturning(workMode: Int): Boolean = workMode in WORK_MODES_RETURNING
}
