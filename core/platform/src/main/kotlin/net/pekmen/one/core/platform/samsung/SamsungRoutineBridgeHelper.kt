package net.pekmen.one.core.platform.samsung

import android.content.Context
import net.pekmen.one.core.model.BuiltInProfileSlug
import net.pekmen.one.core.model.FocusProfile
import net.pekmen.one.core.platform.R

object SamsungRoutineBridgeHelper {
    fun keyword(profile: FocusProfile, event: RoutineFocusEvent): String {
        val code = if (profile.builtInSlug == BuiltInProfileSlug.CUSTOM) profile.id else profile.builtInSlug.name
        return "PEKMEN_${code}_${event.name}"
    }

    fun oneUiSetupSteps(context: Context): List<String> = listOf(
        context.getString(R.string.routine_guide_step_trigger),
        context.getString(R.string.routine_guide_step_effects),
        context.getString(R.string.routine_guide_step_shortcut)
    )
}

enum class RoutineFocusEvent {
    FOCUS_START, FOCUS_RESUME, FOCUS_PAUSE, FOCUS_BREAK, FOCUS_END
}
