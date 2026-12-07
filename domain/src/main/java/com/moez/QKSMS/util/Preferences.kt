/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.util

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.f2prateek.rx.preferences2.Preference
import com.f2prateek.rx.preferences2.RxSharedPreferences
import dev.octoshrimpy.quik.common.util.extensions.versionCode
import io.reactivex.Observable
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Preferences @Inject constructor(
    context: Context,
    private val rxPrefs: RxSharedPreferences,
    private val sharedPrefs: SharedPreferences
) {

    companion object {
        const val NIGHT_MODE_SYSTEM = 0
        const val NIGHT_MODE_OFF = 1
        const val NIGHT_MODE_ON = 2
        const val NIGHT_MODE_AUTO = 3

        const val TEXT_SIZE_SMALL = 0
        const val TEXT_SIZE_NORMAL = 1
        const val TEXT_SIZE_LARGE = 2
        const val TEXT_SIZE_LARGER = 3
        const val TEXT_SIZE_SUPER = 4

        const val NOTIFICATION_PREVIEWS_ALL = 0
        const val NOTIFICATION_PREVIEWS_NAME = 1
        const val NOTIFICATION_PREVIEWS_NONE = 2

        const val NOTIFICATION_ACTION_NONE = 0
        const val NOTIFICATION_ACTION_ARCHIVE = 1
        const val NOTIFICATION_ACTION_DELETE = 2
        const val NOTIFICATION_ACTION_BLOCK = 3
        const val NOTIFICATION_ACTION_CALL = 4
        const val NOTIFICATION_ACTION_READ = 5
        const val NOTIFICATION_ACTION_REPLY = 6
        const val NOTIFICATION_ACTION_SPEAK = 7

        const val SEND_DELAY_NONE = 0
        const val SEND_DELAY_SHORT = 1
        const val SEND_DELAY_MEDIUM = 2
        const val SEND_DELAY_LONG = 3

        const val SWIPE_ACTION_NONE = 0
        const val SWIPE_ACTION_ARCHIVE = 1
        const val SWIPE_ACTION_DELETE = 2
        const val SWIPE_ACTION_BLOCK = 3
        const val SWIPE_ACTION_CALL = 4
        const val SWIPE_ACTION_READ = 5
        const val SWIPE_ACTION_UNREAD = 6
        const val SWIPE_ACTION_SPEAK = 7

        const val BLOCKING_MANAGER_QKSMS = 0
        const val BLOCKING_MANAGER_CC = 1
        const val BLOCKING_MANAGER_SIA = 2
        const val BLOCKING_MANAGER_CB = 3

        const val MESSAGE_LINK_HANDLING_BLOCK = 0
        const val MESSAGE_LINK_HANDLING_ALLOW = 1
        const val MESSAGE_LINK_HANDLING_ASK = 2

        const val THEME_SOURCE_CUSTOM = 0
        const val THEME_SOURCE_DYNAMIC = 1

        const val BUBBLE_STYLE_ROUNDED = 0   // QUIK look (default)
        const val BUBBLE_STYLE_MODERN = 1    // Google Messages-like
        const val BUBBLE_STYLE_SQUARE = 2
        const val BUBBLE_STYLE_PILL = 3

        const val FONT_LATO = 0
        const val FONT_SYSTEM = 1
        const val FONT_SERIF = 2
        const val FONT_MONO = 3
        const val FONT_CONDENSED = 4

        const val CHAT_BG_NONE = 0
        const val CHAT_BG_SOLID = 1
        const val CHAT_BG_GRADIENT = 2
        const val CHAT_BG_IMAGE = 3
        const val CHAT_BG_INHERIT = -1          // per-thread only: use the global background
        const val TRISTATE_INHERIT = -1         // per-thread opt-ins
        const val TRISTATE_OFF = 0
        const val TRISTATE_ON = 1
        const val CHAT_BG_DIM_MAX = 80          // percent
        const val CHAT_BG_BLUR_MAX = 25         // BoxBlur radius on the 1/4-scale bitmap
        const val CHAT_BG_ZOOM_MIN = 1.0f
        const val CHAT_BG_ZOOM_MAX = 3.0f
        const val CHAT_BG_LUMA_UNKNOWN = -1f
        const val CHAT_BG_SEED_NONE = 0

        const val ENTER_NEWLINE = 0
        const val ENTER_SEND = 1

        const val TIMESTAMP_GROUPED = 0
        const val TIMESTAMP_ALWAYS = 1
        const val TIMESTAMP_TAP = 2

        const val AVATAR_SHAPE_CIRCLE = 0
        const val AVATAR_SHAPE_ROUNDED_SQUARE = 1

        const val COLOR_AUTO = 0                    // bubble colour sentinel: "use the theme default"
        const val LED_OFF = 0
        const val LED_DEFAULT = 0xFFFFFFFF.toInt()  // white, as upstream setLights(Color.WHITE, ...)
    }

    // Internal
    val didSetReferrer = rxPrefs.getBoolean("didSetReferrer", false)
    val night = rxPrefs.getBoolean("night", false)
    val canUseSubId = rxPrefs.getBoolean("canUseSubId", true)
    val version = rxPrefs.getInteger("version", context.versionCode)
    val changelogVersion = rxPrefs.getInteger("changelogVersion", context.versionCode)
    val hasAskedForNotificationPermission = rxPrefs.getBoolean("hasAskedForNotificationPermission", false)
    val notificationPermissionHintDismissed = rxPrefs.getBoolean("notificationPermissionHintDismissed", false)
    val backupDirectory = rxPrefs.getObject("backupDirectory", Uri.EMPTY, UriPreferenceConverter())
    @Deprecated("This should only be accessed when migrating to @blockingManager")
    val sia = rxPrefs.getBoolean("sia", false)

    // User configurable
    val sendAsGroup = rxPrefs.getBoolean("sendAsGroup", true)
    val nightMode = rxPrefs.getInteger("nightMode", when (Build.VERSION.SDK_INT >= 29) {
        true -> NIGHT_MODE_SYSTEM
        false -> NIGHT_MODE_OFF
    })
    val nightStart = rxPrefs.getString("nightStart", "18:00")
    val nightEnd = rxPrefs.getString("nightEnd", "6:00")
    val black = rxPrefs.getBoolean("black", false)
    val autoColor = rxPrefs.getBoolean("autoColor", true)
    val systemFont = rxPrefs.getBoolean("systemFont", false)
    val showStt = rxPrefs.getBoolean("showStt", true)
    val showSttOffsetX = rxPrefs.getFloat("showSttOffsetX", Float.MIN_VALUE)
    val showSttOffsetY = rxPrefs.getFloat("showSttOffsetY", Float.MIN_VALUE)
    val textSize = rxPrefs.getInteger("textSize", TEXT_SIZE_NORMAL)
    val blockingManager = rxPrefs.getInteger("blockingManager", BLOCKING_MANAGER_QKSMS)
    val drop = rxPrefs.getBoolean("drop", false)
    val silentNotContact = rxPrefs.getBoolean("silentNotContact", false)
    val notifAction1 = rxPrefs.getInteger("notifAction1", NOTIFICATION_ACTION_READ)
    val notifAction2 = rxPrefs.getInteger("notifAction2", NOTIFICATION_ACTION_REPLY)
    val notifAction3 = rxPrefs.getInteger("notifAction3", NOTIFICATION_ACTION_NONE)
    val qkreply = rxPrefs.getBoolean("qkreply", Build.VERSION.SDK_INT < Build.VERSION_CODES.N)
    val qkreplyTapDismiss = rxPrefs.getBoolean("qkreplyTapDismiss", true)
    val sendDelay = rxPrefs.getInteger("sendDelay", SEND_DELAY_NONE)
    val swipeRight = rxPrefs.getInteger("swipeRight", SWIPE_ACTION_ARCHIVE)
    val swipeLeft = rxPrefs.getInteger("swipeLeft", SWIPE_ACTION_ARCHIVE)
    val autoEmoji = rxPrefs.getBoolean("autoEmoji", true)
    val delivery = rxPrefs.getBoolean("delivery", false)
    val signature = rxPrefs.getString("signature", "")
    val unicode = rxPrefs.getBoolean("unicode", false)
    val mobileOnly = rxPrefs.getBoolean("mobileOnly", false)
    val autoDelete = rxPrefs.getInteger("autoDelete", 0)
    val longAsMms = rxPrefs.getBoolean("longAsMms", false)
    val mmsSize = rxPrefs.getInteger("mmsSize", 300)
    val messageLinkHandling = rxPrefs.getInteger("messageLinkHandling", MESSAGE_LINK_HANDLING_ASK)
    val disableScreenshots = rxPrefs.getBoolean("disableScreenshots", false)
    val logging = rxPrefs.getBoolean("logging", false)
    val unreadAtTop = rxPrefs.getBoolean("unreadAtTop", false)

    val autoDeduplicate = rxPrefs.getBoolean("autoDeduplicateMessages", false)

    val themeSource = rxPrefs.getInteger("themeSource",
        if (Build.VERSION.SDK_INT >= 31) THEME_SOURCE_DYNAMIC else THEME_SOURCE_CUSTOM)
    val bubbleStyle = rxPrefs.getInteger("bubbleStyle", BUBBLE_STYLE_ROUNDED)
    val bubbleInColor = rxPrefs.getInteger("bubbleInColor", COLOR_AUTO)
    val bubbleOutColor = rxPrefs.getInteger("bubbleOutColor", COLOR_AUTO)
    val fontFamily = rxPrefs.getInteger("fontFamily", FONT_LATO)
    val chatBackground = rxPrefs.getInteger("chatBackground", CHAT_BG_NONE)
    val chatBackgroundColor = rxPrefs.getInteger("chatBackgroundColor", 0xFFECEFF1.toInt())
    val chatBackgroundImageVersion = rxPrefs.getLong("chatBackgroundImageVersion", 0L)
    val enterBehavior = rxPrefs.getInteger("enterBehavior", ENTER_NEWLINE)
    val timestampMode = rxPrefs.getInteger("timestampMode", TIMESTAMP_GROUPED)
    val avatarsInChat = rxPrefs.getBoolean("avatarsInChat", true)
    val avatarsInList = rxPrefs.getBoolean("avatarsInList", true)
    val avatarShape = rxPrefs.getInteger("avatarShape", AVATAR_SHAPE_CIRCLE)
    val animations = rxPrefs.getBoolean("animations", true)
    val reactionsEnabled = rxPrefs.getBoolean("reactionsEnabled", true)

    init {
        // Migrate from old night mode preference to new one, now that we support android Q night mode
        val nightModeSummary = rxPrefs.getInteger("nightModeSummary")
        if (nightModeSummary.isSet) {
            nightMode.set(when (nightModeSummary.get()) {
                0 -> NIGHT_MODE_OFF
                1 -> NIGHT_MODE_ON
                2 -> NIGHT_MODE_AUTO
                else -> NIGHT_MODE_OFF
            })
            nightModeSummary.delete()
        }

        // Migrate the legacy "system font" switch to the font family choice
        if (!rxPrefs.getInteger("fontFamily").isSet) {
            fontFamily.set(PreferenceMigrations.fontFamilyFromLegacy(systemFont.get()))
        }
    }

    /**
     * Returns a stream of preference keys for changing preferences
     */
    val keyChanges: Observable<String> = Observable.create<String> { emitter ->
        // Making this a lambda would cause it to be GCd
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null)
                emitter.onNext(key)
        }

        emitter.setCancellable {
            sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }

        sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
    }.share()

    fun theme(
        recipientId: Long = 0,
        default: Int = rxPrefs.getInteger("theme", 0xFF0097A7.toInt()).get()
    ): Preference<Int> {
        return when (recipientId) {
            0L -> rxPrefs.getInteger("theme", 0xFF0097A7.toInt())
            else -> rxPrefs.getInteger("theme_$recipientId", default)
        }
    }

    fun notifications(threadId: Long = 0): Preference<Boolean> {
        val default = rxPrefs.getBoolean("notifications", true)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getBoolean("notifications_$threadId", default.get())
        }
    }

    fun notificationPreviews(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("notification_previews", 0)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("notification_previews_$threadId", default.get())
        }
    }

    fun wakeScreen(threadId: Long = 0): Preference<Boolean> {
        val default = rxPrefs.getBoolean("wake", false)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getBoolean("wake_$threadId", default.get())
        }
    }

    fun vibration(threadId: Long = 0): Preference<Boolean> {
        val default = rxPrefs.getBoolean("vibration", true)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getBoolean("vibration$threadId", default.get())
        }
    }

    fun ringtone(threadId: Long = 0): Preference<String> {
        val default = rxPrefs.getString("ringtone", Settings.System.DEFAULT_NOTIFICATION_URI.toString())

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getString("ringtone_$threadId", default.get())
        }
    }

    fun ledColor(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("ledColor", LED_DEFAULT)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("ledColor_$threadId", default.get())
        }
    }

    fun chatBackground(threadId: Long = 0): Preference<Int> {
        val default = chatBackground

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackground_$threadId", CHAT_BG_INHERIT)
        }
    }

    fun chatBackgroundColor(threadId: Long = 0): Preference<Int> {
        val default = chatBackgroundColor

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundColor_$threadId", chatBackgroundColor.get())
        }
    }

    fun chatBackgroundImageVersion(threadId: Long = 0): Preference<Long> {
        val default = chatBackgroundImageVersion

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getLong("chatBackgroundImageVersion_$threadId", 0L)
        }
    }

    fun chatBackgroundDim(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("chatBackgroundDim", 0)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundDim_$threadId", 0)
        }
    }

    fun chatBackgroundBlur(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("chatBackgroundBlur", 0)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundBlur_$threadId", 0)
        }
    }

    fun chatBackgroundFocusX(threadId: Long = 0): Preference<Float> {
        val default = rxPrefs.getFloat("chatBackgroundFocusX", 0.5f)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getFloat("chatBackgroundFocusX_$threadId", 0.5f)
        }
    }

    fun chatBackgroundFocusY(threadId: Long = 0): Preference<Float> {
        val default = rxPrefs.getFloat("chatBackgroundFocusY", 0.5f)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getFloat("chatBackgroundFocusY_$threadId", 0.5f)
        }
    }

    fun chatBackgroundZoom(threadId: Long = 0): Preference<Float> {
        val default = rxPrefs.getFloat("chatBackgroundZoom", CHAT_BG_ZOOM_MIN)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getFloat("chatBackgroundZoom_$threadId", CHAT_BG_ZOOM_MIN)
        }
    }

    fun chatBackgroundLuma(threadId: Long = 0): Preference<Float> {
        val default = rxPrefs.getFloat("chatBackgroundLuma", CHAT_BG_LUMA_UNKNOWN)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getFloat("chatBackgroundLuma_$threadId", CHAT_BG_LUMA_UNKNOWN)
        }
    }

    fun chatBackgroundSeed(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("chatBackgroundSeed", CHAT_BG_SEED_NONE)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundSeed_$threadId", CHAT_BG_SEED_NONE)
        }
    }

    fun chatBackgroundAutoDim(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("chatBackgroundAutoDim", TRISTATE_OFF)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundAutoDim_$threadId", TRISTATE_INHERIT)
        }
    }

    /** Per-thread only: hash of the thread's recipients when its background was set (L1); "" = none recorded. */
    fun chatBackgroundFingerprint(threadId: Long): Preference<String> =
        rxPrefs.getString("chatBackgroundFingerprint_$threadId", "")

    fun chatBackgroundMatchColors(threadId: Long = 0): Preference<Int> {
        val default = rxPrefs.getInteger("chatBackgroundMatchColors", TRISTATE_OFF)

        return when (threadId) {
            0L -> default
            else -> rxPrefs.getInteger("chatBackgroundMatchColors_$threadId", TRISTATE_INHERIT)
        }
    }
}
