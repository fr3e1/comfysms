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
package dev.octoshrimpy.quik.manager

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmPolicyTest {

    @Test fun belowApi31IsAlwaysExact() {
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(23, false))
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(30, false))
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(30, true))
    }

    @Test fun api31AndAboveWithPermissionIsExact() {
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(31, true))
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(36, true))
    }

    @Test fun api31AndAboveWithoutPermissionIsInexact() {
        assertEquals(AlarmPolicy.Mode.INEXACT, AlarmPolicy.choose(31, false))
        assertEquals(AlarmPolicy.Mode.INEXACT, AlarmPolicy.choose(36, false))
    }

    @Test fun boundaryIsApi31() {
        assertEquals(AlarmPolicy.Mode.EXACT, AlarmPolicy.choose(30, false))
        assertEquals(AlarmPolicy.Mode.INEXACT, AlarmPolicy.choose(31, false))
    }

}
