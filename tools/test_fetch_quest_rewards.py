#!/usr/bin/env python3
"""Unit tests for tools/fetch_quest_rewards.py."""

import unittest
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import fetch_quest_rewards as fqr  # noqa: E402


THE_FINAL_DAWN_SAMPLE = """
==Rewards==
{{Quest rewards
|qp = 3
|rewards =
* {{SCP|Thieving|55,000}} experience
* {{SCP|Runecraft|25,000}} experience
* {{SCP|Fletching|25,000}} experience
* [[Antique lamp (The Final Dawn)|Antique lamp]] granting 55,000 experience to any combat skill of at least level 40, including [[Prayer]]
* [[Arkan blade]]
* Access to [[Doom of Mokhaiotl]]
|music =
* [[The Final Dawn (music track)|The Final Dawn]]
}}
"""

MINIQUEST_SAMPLE = """
==Reward==
* {{SCP|Prayer|5,000}}
* [[Ghostly robes]]
* [[Book of knowledge]] (grants XP in any skill)
* Access to the [[Shadow Dungeon]]
"""

NO_REWARDS_SECTION_SAMPLE = """
==Walkthrough==
Talk to the NPC to finish.
"""

NON_ASCII_SAMPLE = """
==Rewards==
{{Quest rewards
|qp = 1
|rewards =
* 1 [[Quest point]]
* [[Iban\u2019s staff]] \u2013 recharged by [[Koftik]]
* [[Cr\u00e8me br\u00fbl\u00e9e]] (caf\u00e9 reward)
* {{Coins|5,000}}
* {{SCP|Attack}} [[Attack]] and {{SCP|Defence}} [[Defence]] training: Talk to Daero after the quest for bonus combat XP across multiple combat skills
}}
"""

QUEST_ITEM_REWARDS_SAMPLE = """
==Armour==
{| class="wikitable sortable"
!Quest
!Reward
|-
|[[Mage Arena I]]
|{{Plink|Saradomin cape}}, {{Plink|Zamorak cape}} or {{Plink|Guthix cape}}
|}

==Cosmetics==
{| class="wikitable sortable"
!Quest
!Reward
|-
|[[A Tail of Two Cats]]
|{{Plink|Doctor's hat}} or {{Plink|Nurse hat}}
|}
"""


class FetchQuestRewardsTest(unittest.TestCase):
    def test_parses_the_final_dawn_and_skips_xp_and_qp(self):
        rewards, ok = fqr.parse_item_rewards(THE_FINAL_DAWN_SAMPLE)
        self.assertTrue(ok)
        names = [r["name"] for r in rewards]
        self.assertIn("Arkan blade", names)
        self.assertIn("Access to Doom of Mokhaiotl", names)
        self.assertTrue(any("Antique lamp" in n for n in names))
        for n in names:
            self.assertNotIn("55,000 Thieving", n)
            self.assertNotIn("25,000 Runecraft", n)
            self.assertNotIn("25,000 Fletching", n)
        by_name = {r["name"]: r for r in rewards}
        self.assertEqual("item", by_name["Arkan blade"]["kind"])
        self.assertEqual("unlock", by_name["Access to Doom of Mokhaiotl"]["kind"])
        lamp = next(r for r in rewards if "Antique lamp" in r["name"])
        self.assertEqual("lamp", lamp["kind"])

    def test_parses_miniquest_singular_reward_section(self):
        rewards, ok = fqr.parse_item_rewards(MINIQUEST_SAMPLE)
        self.assertTrue(ok)
        by_name = {r["name"]: r for r in rewards}
        self.assertEqual("item", by_name["Ghostly robes"]["kind"])
        self.assertEqual("book", by_name["Book of knowledge"]["kind"])
        self.assertEqual("grants XP in any skill", by_name["Book of knowledge"]["note"])
        self.assertEqual("unlock", by_name["Access to the Shadow Dungeon"]["kind"])

    def test_reports_unparsed_when_no_rewards_section(self):
        rewards, ok = fqr.parse_item_rewards(NO_REWARDS_SECTION_SAMPLE)
        self.assertFalse(ok)
        self.assertEqual([], rewards)

    def test_normalizes_all_output_to_ascii_and_dedups_skill_words(self):
        rewards, ok = fqr.parse_item_rewards(NON_ASCII_SAMPLE)
        self.assertTrue(ok)
        self.assertTrue(len(rewards) >= 3)
        for entry in rewards:
            for key, val in entry.items():
                for ch in val:
                    self.assertTrue(32 <= ord(ch) <= 126, f"Non-ASCII char {ch!r} in {key}={val!r}")
        names = [r["name"] for r in rewards]
        self.assertTrue(any("Iban's staff" in n for n in names))
        self.assertIn("5,000 coins", names)
        self.assertTrue(any("Attack and Defence training" in n for n in names))
        self.assertFalse(any("Attack Attack" in n for n in names))

    def test_merges_quest_item_rewards_and_bucket_cosmetics_without_duplicates(self):
        graph = {
            "version": 12,
            "quests": [
                {
                    "id": 202,
                    "slug": "the_final_dawn",
                    "name": "The Final Dawn",
                    "rewards": [{"skill": "thieving", "xp": 55000}],
                },
                {
                    "id": 203,
                    "slug": "mage_arena_i",
                    "name": "Mage Arena I",
                    "rewards": [],
                },
                {
                    "id": 999,
                    "slug": "missing_quest",
                    "name": "Missing Quest",
                    "rewards": [],
                },
            ],
        }
        pages = {
            "The Final Dawn": {
                "timestamp": "2026-12-01T12:00:00Z",
                "wikitext": THE_FINAL_DAWN_SAMPLE,
            },
            "Mage Arena I": {
                "timestamp": "2026-12-01T12:00:00Z",
                "wikitext": "==Rewards==\nProse only.",
            },
            "Missing Quest": {"missing": True},
        }
        bucket_rows = [
            {
                "infobox_item.page_name": "Potato sack",
                "infobox_item.item_name": "Potato sack",
                "infobox_item.quest": "[[The Final Dawn]]",
                "infobox_bonuses.equipment_slot": "head",
            },
            {
                "infobox_item.page_name": "Arkan blade",
                "infobox_item.item_name": "Arkan blade",
                "infobox_item.quest": "[[The Final Dawn]]",
                "infobox_bonuses.equipment_slot": "weapon",
            },
            {
                "infobox_item.page_name": "Dog tag (unobtainable item)",
                "infobox_item.item_name": "null",
                "infobox_item.quest": "[[The Final Dawn]]",
                "infobox_bonuses.equipment_slot": "neck",
            },
        ]
        report = fqr.populate_quests_graph(
            graph,
            pages,
            quest_item_rewards_wikitext=QUEST_ITEM_REWARDS_SAMPLE,
            bucket_rows=bucket_rows,
        )
        self.assertEqual(3, report["total_quests"])
        self.assertEqual(2, report["quests_with_item_rewards"])
        self.assertEqual("2026-12-01T12:00:00Z", report["latest_revision_timestamp"])
        self.assertEqual(["Missing Quest"], report["unparsed_quests"])
        # Existing rewards[] untouched.
        self.assertEqual([{"skill": "thieving", "xp": 55000}], graph["quests"][0]["rewards"])
        # Potato sack merged from Bucket; Arkan blade not duplicated; null skipped.
        tfd_names = [r["name"] for r in graph["quests"][0]["item_rewards"]]
        self.assertIn("Potato sack", tfd_names)
        self.assertEqual(1, tfd_names.count("Arkan blade"))
        self.assertNotIn("Null", tfd_names)
        # Mage Arena I populated from Quest item rewards table.
        ma_names = [r["name"] for r in graph["quests"][1]["item_rewards"]]
        self.assertIn("Saradomin cape", ma_names)
        # Missing quest gets empty list, never null.
        self.assertEqual([], graph["quests"][2]["item_rewards"])


if __name__ == "__main__":
    unittest.main()
