package com.twoverse.app.notify

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.SoundChoice
import com.twoverse.app.domain.SoundRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether any Amoria screen is in front of the user. */
class Visibility : Application.ActivityLifecycleCallbacks {
    private var started = 0
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    override fun onActivityStarted(activity: Activity) {
        started++
        _visible.value = true
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        // Turning the phone restarts the screen; that is not leaving the app.
        if (started == 0 && !activity.isChangingConfigurations) _visible.value = false
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/** Plays a choice inside Amoria: previews in settings and the ringtone for incoming calls. */
fun SoundPlayer.preview(library: SoundLibrary, key: String, ref: SoundRef, ringtone: Boolean, volume: Float) =
    play(key, library.uri(ref, ringtone), library.phoneDefault(ringtone), ringtone, volume)

fun Ringer.ring(library: SoundLibrary, category: SoundCategory, choice: SoundChoice, volume: Float) = start(
    if (choice.soundOn) library.uri(SoundRef.parse(choice.sound), true) else null,
    library.phoneDefault(true), volume, choice.vibrate,
)
