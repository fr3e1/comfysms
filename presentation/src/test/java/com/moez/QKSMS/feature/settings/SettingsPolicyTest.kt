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
package dev.octoshrimpy.quik.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyTest {

    @Test fun themeSourceRowHiddenBelowApi31() {
        assertFalse(SettingsPolicy.themeSourceRowVisible(30))
        assertFalse(SettingsPolicy.themeSourceRowVisible(23))
    }

    @Test fun themeSourceRowVisibleFromApi31() {
        assertTrue(SettingsPolicy.themeSourceRowVisible(31))
        assertTrue(SettingsPolicy.themeSourceRowVisible(36))
    }

    @Test fun loggingToggleFollowsDebugFlag() {
        assertTrue(SettingsPolicy.loggingToggleEnabled(true))
        assertFalse(SettingsPolicy.loggingToggleEnabled(false))
    }

    @Test fun dynamicSourceFallsBackToCustomBelowApi31() {
        assertEquals(0, SettingsPolicy.sanitizeThemeSource(1, 30))
    }

    @Test fun dynamicSourceKeptOnApi31() {
        assertEquals(1, SettingsPolicy.sanitizeThemeSource(1, 31))
    }

    @Test fun customSourceAlwaysKept() {
        assertEquals(0, SettingsPolicy.sanitizeThemeSource(0, 23))
        assertEquals(0, SettingsPolicy.sanitizeThemeSource(0, 36))
    }

    @Test fun optionLabelByIndex() {
        val labels = listOf("Lato", "System", "Serif")
        assertEquals("Lato", SettingsPolicy.optionLabel(labels, 0))
        assertEquals("Serif", SettingsPolicy.optionLabel(labels, 2))
    }

    @Test fun optionLabelUnknownIdUsesFirst() {
        val labels = listOf("Lato", "System")
        assertEquals("Lato", SettingsPolicy.optionLabel(labels, 9))
        assertEquals("Lato", SettingsPolicy.optionLabel(labels, -1))
    }

    @Test fun optionLabelEmptyListIsEmpty() {
        assertEquals("", SettingsPolicy.optionLabel(emptyList(), 0))
    }

    @Test fun backupLocationShowsFolderName() {
        assertEquals("Backups", SettingsPolicy.backupLocationSummary("Backups", "Set folder"))
    }

    @Test fun backupLocationFallsBackWhenUnsetOrBlank() {
        assertEquals("Set folder", SettingsPolicy.backupLocationSummary(null, "Set folder"))
        assertEquals("Set folder", SettingsPolicy.backupLocationSummary("  ", "Set folder"))
    }
}
