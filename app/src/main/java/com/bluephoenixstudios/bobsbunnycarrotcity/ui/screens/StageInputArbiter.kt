package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

internal enum class StageInput { LEFT, RIGHT, BURROW, JUMP, SPECIAL, DRONE }
internal enum class StageInputSource { KEYBOARD, TOUCH }

/** Multiple input devices may own one action. A release by one source must not
 * cancel another source, and the same held action must not fire twice. */
internal class StageInputArbiter {
    private val keyboard=mutableSetOf<StageInput>()
    private val touch=mutableSetOf<StageInput>()

    fun active(action:StageInput):Boolean=action in keyboard || action in touch

    /** Return the aggregate rising edge, not individual source repeat events. */
    fun update(source:StageInputSource,action:StageInput,held:Boolean):Boolean {
        val before=active(action)
        val target=if(source==StageInputSource.KEYBOARD)keyboard else touch
        if(held)target.add(action) else target.remove(action)
        return !before && active(action)
    }

    fun clear() { keyboard.clear();touch.clear() }
}
