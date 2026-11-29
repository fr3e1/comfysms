/*
 * Copyright (C) 2026 ComfySMS contributors
 *
 * This file is part of ComfySMS, based on QUIK and QKSMS.
 *
 * ComfySMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * ComfySMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.common.util.extensions

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.Controller
import com.bluelinelabs.conductor.Router

/**
 * Registers a predictive-back aware callback for an activity that hosts a Conductor [router].
 * The callback is enabled only while the router has something to pop, so that at the root the system
 * handles back (and plays the back-to-home animation) itself.
 */
fun ComponentActivity.addRouterBackCallback(router: Router): OnBackPressedCallback {
    val callback = onBackPressedDispatcher.addCallback(this, router.backstackSize > 1) {
        router.handleBack()
    }
    router.addChangeListener(object : ControllerChangeHandler.ControllerChangeListener {
        override fun onChangeStarted(
            to: Controller?, from: Controller?, isPush: Boolean,
            container: ViewGroup, handler: ControllerChangeHandler
        ) {
            // A pop is about to leave the screen: the stack is already one smaller by now
        }

        override fun onChangeCompleted(
            to: Controller?, from: Controller?, isPush: Boolean,
            container: ViewGroup, handler: ControllerChangeHandler
        ) {
            callback.isEnabled = router.backstackSize > 1
        }
    })
    return callback
}
