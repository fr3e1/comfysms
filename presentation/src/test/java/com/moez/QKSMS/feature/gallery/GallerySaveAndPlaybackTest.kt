/*
 * Copyright (C) 2026 ComfySMS contributors.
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
package dev.octoshrimpy.quik.feature.gallery

import dev.octoshrimpy.quik.interactor.SaveImage
import dev.octoshrimpy.quik.repository.MessageRepository
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import org.junit.Assert.assertTrue
import org.junit.Test

class GallerySaveAndPlaybackTest {

    private fun repository(savePart: () -> Any?): MessageRepository = Proxy.newProxyInstance(
        MessageRepository::class.java.classLoader, arrayOf(MessageRepository::class.java)
    ) { _, method, _ ->
        check(method.name == "savePart") { "unexpected call ${method.name}" }
        savePart()
    } as MessageRepository

    private fun source(relative: String): String =
        listOf(File("../$relative"), File(relative)).first { it.isFile }.readText()

    private fun gallery(file: String) =
        source("presentation/src/main/java/com/moez/QKSMS/feature/gallery/$file")

    @Test fun saveFailsWhenThePartWasNotSaved() {
        SaveImage(repository { null }).buildObservable(1L).test()
            .assertError { it is IOException && it.message == "part not saved" }
    }

    @Test fun saveFailsWithTheRepositoryError() {
        val failure = IllegalStateException("disk full")
        SaveImage(repository { throw failure }).buildObservable(1L).test().assertError(failure)
    }

    @Test fun saveReportsFailureToTheUser() {
        val viewModel = gallery("GalleryViewModel.kt")
        assertTrue(viewModel.contains("saveImage.executeWithResult("))
        assertTrue(viewModel.contains("R.string.comfy_gallery_save_failed"))
    }

    @Test fun savingNeedsNoPermissionFromApi29() {
        val permissions = source("data/src/main/java/com/moez/QKSMS/manager/PermissionManagerImpl.kt")
        assertTrue(permissions.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||"))
    }

    @Test fun playersAreReleasedAndPaused() {
        val adapter = gallery("GalleryPagerAdapter.kt")
        listOf("onViewRecycled", "onViewDetachedFromWindow").forEach { callback ->
            val body = adapter.substringAfter("override fun $callback(").substringBefore("\n    }")
            assertTrue(callback, body.contains("releasePlayer(holder)"))
        }
        val activity = gallery("GalleryActivity.kt")
        listOf("fun onStop()", "fun onPageSelected(position: Int) {\n        pagerAdapter").forEach { start ->
            val body = activity.substringAfter(start, "").substringBefore("\n    }")
            assertTrue(start, body.contains("pauseAll()"))
        }
    }
}
