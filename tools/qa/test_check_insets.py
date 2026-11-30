# Copyright (C) 2026 ComfySMS contributors
#
# This file is part of ComfySMS, based on QUIK and QKSMS.
#
# ComfySMS is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# ComfySMS is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
"""Tests for check_insets.find_overlaps: python3 -I -m unittest discover -s tools/qa -p 'test_*.py'"""
import sys
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import check_insets  # noqa: E402

STATUS = ("statusBars", (0, 0, 1080, 132))
PKG = "app.x"


def overlaps(xml):
    return check_insets.find_overlaps(ET.fromstring(xml), PKG, [STATUS])


class FindOverlapsTest(unittest.TestCase):
    def test_side_panel_background_with_clear_children_passes(self):
        xml = (f'<hierarchy><node package="{PKG}" clickable="true" text="" bounds="[0,0][840,2400]">'
               f'<node package="{PKG}" clickable="true" text="Inbox" bounds="[0,200][840,300]"/></node></hierarchy>')
        self.assertEqual([], overlaps(xml))

    def test_child_inside_panel_overlapping_bar_fails(self):
        xml = (f'<hierarchy><node package="{PKG}" clickable="true" text="" bounds="[0,0][840,2400]">'
               f'<node package="{PKG}" clickable="false" text="Inbox" bounds="[0,50][840,150]"/></node></hierarchy>')
        self.assertEqual(1, len(overlaps(xml)))

    def test_clickable_leaf_without_text_overlapping_bar_fails(self):
        xml = f'<hierarchy><node package="{PKG}" clickable="true" text="" bounds="[0,0][200,200]"/></hierarchy>'
        self.assertEqual(1, len(overlaps(xml)))

    def test_clickable_icon_only_row_under_bar_fails(self):
        xml = (f'<hierarchy><node package="{PKG}" clickable="true" text="" bounds="[0,0][1080,200]">'
               f'<node package="{PKG}" clickable="false" text="" bounds="[0,0][100,100]"/></node></hierarchy>')
        self.assertEqual(1, len(overlaps(xml)))

    def test_text_under_bar_fails_and_other_package_ignored(self):
        xml = (f'<hierarchy><node package="{PKG}" text="Title" bounds="[10,10][300,100]"/>'
               f'<node package="other" text="x" bounds="[0,0][5,5]"/></hierarchy>')
        self.assertEqual(1, len(overlaps(xml)))


if __name__ == "__main__":
    unittest.main()
