#!/usr/bin/env python3
"""Fetch OSRS Wiki quest rewards and populate item_rewards in quests.json.

Combines three read-only Old School RuneScape Wiki sources:
1. Every quest page's {{Quest rewards}} template and ==Rewards== / ==Reward== section
   (direct items, unlocks, lamps, books, coins, areas, shops, spells).
2. The curated [[Quest item rewards]] tables (weapons, armour, miscellaneous items,
   cosmetics, coins, tradeable items) for items omitted from {{Quest rewards}}.
3. The OSRS Wiki Bucket API (infobox_item joined with infobox_bonuses) for equipable
   quest-linked items (such as post-quest cosmetic headwear like Potato sack from
   The Final Dawn).

Normalizes every string to printable ASCII and writes item_rewards onto every quest
without altering existing rewards[] XP entries.

Usage:
    python3 tools/fetch_quest_rewards.py
    python3 tools/fetch_quest_rewards.py --dry-run --audit
    python3 tools/fetch_quest_rewards.py --cache-out "$TMPDIR/wiki_cache.json"
    python3 tools/fetch_quest_rewards.py --cache-in "$TMPDIR/wiki_cache.json"
"""

from __future__ import annotations

import argparse
import html
import json
import re
import sys
import time
import unicodedata
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

API_URL = "https://oldschool.runescape.wiki/api.php"
USER_AGENT = "QuestRoutePlugin/1.0 (https://github.com/VinnyVanGogh/questpath-plugin)"
DEFAULT_QUESTS_JSON = Path("src/main/resources/com/vinnyvangogh/questroute/quests.json")
VALID_KINDS = ("item", "unlock", "lamp", "book", "other")

SKILLS = {
    "agility", "attack", "construction", "cooking", "crafting", "defence",
    "farming", "firemaking", "fishing", "fletching", "herblore", "hitpoints",
    "hunter", "magic", "mining", "prayer", "ranged", "runecraft",
    "runecrafting", "sailing", "slayer", "smithing", "strength", "thieving",
    "woodcutting",
}

ASCII_REPLACEMENTS = str.maketrans({
    "\u2018": "'",
    "\u2019": "'",
    "\u201a": "'",
    "\u201b": "'",
    "\u201c": '"',
    "\u201d": '"',
    "\u2013": "-",
    "\u2014": "-",
    "\u2015": "-",
    "\u2212": "-",
    "\u00a0": " ",
    "\u2026": "...",
    "\u00b7": "-",
    "\u2022": "-",
    "\u00d7": "x",
})

SECTION_HEADING_RE = re.compile(r"(?m)^==\s*([^=\n]+?)\s*==\s*$")
SUBSECTION_HEADING_RE = re.compile(r"(?m)^===\s*([^=\n]+?)\s*===\s*$")
BULLET_RE = re.compile(r"^([*#]+)\s*(.+)$")
COMMENT_RE = re.compile(r"<!--.*?-->", re.DOTALL)
REF_TAG_RE = re.compile(r"(?is)<ref\b[^>]*/>|<ref\b[^>]*>.*?</ref>")
BREAK_TAG_RE = re.compile(r"(?i)<br\s*/?>|</?(?:p|li|tr|div)\b[^>]*>")
HTML_TAG_RE = re.compile(r"<[^>]+>")
FILE_LINK_RE = re.compile(r"(?i)\[\[(?:File|Image):[^\]]*\]\]")
WIKI_LINK_RE = re.compile(r"\[\[([^\]|]+)(?:\|([^\]]*))?\]\]")
SCP_RE = re.compile(r"(?i)\{\{SCP\|([^|}]+)\|([^|}]+)(?:\|[^}]*)?\}\}")
SCP_SKILL_ONLY_RE = re.compile(r"(?i)\{\{SCP\|([^|}]+)(?:\|[^}]*)?\}\}")
COINS_RE = re.compile(r"(?i)\{\{coins\|([^|}]+)(?:\|[^}]*)?\}\}")
PLINK_RE = re.compile(r"(?i)\{\{plinkp?\|([^|}]+)(?:\|[^}]*?)?\}\}")
PLINK_TXT_RE = re.compile(r"(?i)\|txt=([^|}]+)")
EFN_RE = re.compile(r"(?is)\{\{(?:efn|note|refn)\|[^{}]*\}\}")
GENERIC_TEMPLATE_RE = re.compile(r"\{\{[^{}]*\}\}")
BOLD_ITALIC_RE = re.compile(r"'{2,}")
DUP_SKILL_RE = re.compile(
    r"\b(" + "|".join(sorted(SKILLS)) + r")\s+\1\b",
    re.IGNORECASE,
)

QUEST_POINT_RE = re.compile(
    r"^(?:\d+\s+)?quest\s+points?\b.*$",
    re.IGNORECASE,
)
PURE_XP_RE = re.compile(
    r"^(?:[\d,.]+\s+)?(?:(" + "|".join(sorted(SKILLS)) + r")\s+)?(?:[\d,.]+\s+)?"
    r"(" + "|".join(sorted(SKILLS)) + r")\s+(?:experience|xp)\b(?:\s*\([^)]*\))?\.?$",
    re.IGNORECASE,
)
SCP_XP_RE = re.compile(
    r"^[\d,.]+\s+(" + "|".join(sorted(SKILLS)) + r")(?:\s+(?:experience|xp))?\.?$",
    re.IGNORECASE,
)
TRAILING_PAREN_RE = re.compile(r"^(.*?)\s*\(([^()]{2,})\)\s*\.?$")

LAMP_RE = re.compile(r"\blamps?\b", re.IGNORECASE)
BOOK_RE = re.compile(
    r"\b(?:tomes?|books?|manuals?|scrolls?|journals?|grimoires?)\b",
    re.IGNORECASE,
)
UNLOCK_PREFIX_RE = re.compile(
    r"^(?:access\s+to|ability\s+to|the\s+ability\s+to|unlocks?|can\s+now|can\s+|"
    r"may\s+now|permission\s+to|use\s+of|entry\s+to|travel\s+to|fast\s+travel|"
    r"free\s+(?:access|use|passage|travel|teleport|entry|banking|smithing)|"
    r"reduced\s+|cheaper\s+|discounted\s+|additional\s+|extra\s+|improved\s+|"
    r"upgraded\s+|increased\s+|higher\s+|new\s+|full\s+access|partial\s+access|"
    r"the\s+option\s+to|shortcut|teleport(?:ation|s)?\s+to|ability\s+of)\b",
    re.IGNORECASE,
)
UNLOCK_CONTAINS_RE = re.compile(
    r"\b(?:spellbook|boss\b|minigame|shortcut|fairy\s+ring|spirit\s+tree|"
    r"slayer\s+(?:task|monster|dungeon|master)|dungeon\b|guild\b|altar\b|"
    r"shop\b|store\b|prayers?\b|spells?\b|teleports?\b|bank\b)\b",
    re.IGNORECASE,
)
OTHER_RE = re.compile(
    r"\b(?:kudos|favour|favor|reputation|music\s+track|combat\s+achievement|"
    r"diary|emote|cutscene|xp\s+bonus|experience\s+bonus)\b",
    re.IGNORECASE,
)

BUCKET_SKIP_NAME_RE = re.compile(
    r"(?i)(?:^null\b|category:|unobtainable|\(broken\)|\(damaged\)|\(locked\)|"
    r"\(l\)|\(bh\)|\(nz\)|\(i\)|\(ei\)|\(or\)|\(g\)|\(t\)|\(deadman\)|"
    r"\(speedrunning\)|\(last man standing\)|\(beta\)|\(historical\)|"
    r"placeholder|deprecated)",
)

# Short wiki aliases -> canonical quest names in quests.json.
QUEST_ALIASES = {
    "elemental workshop": "Elemental Workshop I",
    "desert treasure ii": "Desert Treasure II - The Fallen Empire",
    "lost tribe": "The Lost Tribe",
    "the digsite": "The Dig Site",
    "porcine of interest": "A Porcine of Interest",
    "fremennik trials": "The Fremennik Trials",
    "fremennik isles": "The Fremennik Isles",
    "fremennik exiles": "The Fremennik Exiles",
    "forgettable tale...": "Forgettable Tale...",
    "recipe for disaster/freeing king awowogei": "Recipe for Disaster",
    "recipe for disaster/freeing the mountain dwarf": "Recipe for Disaster",
    "recipe for disaster/freeing the goblins": "Recipe for Disaster",
    "recipe for disaster/freeing pirate pete": "Recipe for Disaster",
    "recipe for disaster/freeing the lumbridge guide": "Recipe for Disaster",
    "recipe for disaster/freeing evil dave": "Recipe for Disaster",
    "recipe for disaster/freeing skrach uglogwee": "Recipe for Disaster",
    "recipe for disaster/freeing sir amik varze": "Recipe for Disaster",
    "mourning's end part i": "Mourning's End Part I",
    "mourning's end part ii": "Mourning's End Part II",
}


def to_ascii(text: str) -> str:
    """Normalize text to clean printable ASCII."""
    s = html.unescape(text)
    s = s.translate(ASCII_REPLACEMENTS)
    s = unicodedata.normalize("NFKD", s)
    s = "".join(ch for ch in s if 32 <= ord(ch) <= 126)
    return re.sub(r"\s+", " ", s).strip()


def extract_template(wikitext: str, name: str) -> str:
    """Return the first balanced {{name ...}} template invocation (case-insensitive)."""
    pattern = re.compile(r"\{\{\s*" + re.escape(name) + r"(?=\s*[|}])", re.IGNORECASE)
    match = pattern.search(wikitext)
    if not match:
        return ""
    start = match.start()
    depth = 0
    i = start
    n = len(wikitext)
    while i < n:
        if wikitext.startswith("{{", i):
            depth += 1
            i += 2
        elif wikitext.startswith("}}", i):
            depth -= 1
            i += 2
            if depth == 0:
                return wikitext[start:i]
        else:
            i += 1
    return wikitext[start:]


def extract_template_param(template: str, param_name: str) -> str:
    """Extract a top-level |param_name=... value from a balanced template string."""
    if not template:
        return ""
    inner = template[2:-2] if template.endswith("}}") else template[2:]
    depth_brace = 0
    depth_bracket = 0
    parts: list[str] = []
    buf: list[str] = []
    i = 0
    n = len(inner)
    while i < n:
        if inner.startswith("{{", i):
            depth_brace += 1
            buf.append("{{")
            i += 2
        elif inner.startswith("}}", i):
            depth_brace = max(0, depth_brace - 1)
            buf.append("}}")
            i += 2
        elif inner.startswith("[[", i):
            depth_bracket += 1
            buf.append("[[")
            i += 2
        elif inner.startswith("]]", i):
            depth_bracket = max(0, depth_bracket - 1)
            buf.append("]]")
            i += 2
        elif inner[i] == "|" and depth_brace == 0 and depth_bracket == 0:
            parts.append("".join(buf))
            buf = []
            i += 1
        else:
            buf.append(inner[i])
            i += 1
    parts.append("".join(buf))

    target = param_name.lower()
    for part in parts[1:]:
        if "=" not in part:
            continue
        key, val = part.split("=", 1)
        if key.strip().lower() == target:
            return val.strip()
    return ""


def extract_section(wikitext: str, *names: str) -> str:
    """Return body text of the first matching ==Name== level-2 section."""
    wanted = {n.lower() for n in names}
    matches = list(SECTION_HEADING_RE.finditer(wikitext))
    for idx, match in enumerate(matches):
        heading = match.group(1).strip().lower()
        if heading not in wanted:
            continue
        start = match.end()
        end = matches[idx + 1].start() if idx + 1 < len(matches) else len(wikitext)
        return wikitext[start:end].strip()
    return ""


def strip_wiki_links(text: str) -> str:
    """Replace [[Target|Display]] with Display (or Target), dropping File/Image links."""
    def repl(match: re.Match[str]) -> str:
        target = match.group(1).strip()
        display = (match.group(2) or "").strip()
        if target.lower().startswith(("file:", "image:", "category:")):
            return ""
        if display:
            return display
        if "#" in target:
            return target.split("#", 1)[0].strip()
        return target

    return WIKI_LINK_RE.sub(repl, text)


def _replace_plink(match: re.Match[str]) -> str:
    full = match.group(0)
    txt_m = PLINK_TXT_RE.search(full)
    if txt_m:
        return txt_m.group(1).strip()
    return match.group(1).strip()


def clean_wikitext_line(raw: str) -> str:
    """Reduce one wiki bullet line to clean ASCII plain text."""
    s = COMMENT_RE.sub("", raw)
    s = REF_TAG_RE.sub("", s)
    s = EFN_RE.sub("", s)
    s = SCP_RE.sub(r"\2 \1", s)
    s = SCP_SKILL_ONLY_RE.sub(r"\1", s)
    s = COINS_RE.sub(r"\1 coins", s)
    s = PLINK_RE.sub(_replace_plink, s)
    s = BREAK_TAG_RE.sub(" ", s)
    s = FILE_LINK_RE.sub("", s)
    s = HTML_TAG_RE.sub("", s)
    s = strip_wiki_links(s)
    prev = None
    while prev != s:
        prev = s
        s = GENERIC_TEMPLATE_RE.sub(" ", s)
    s = BOLD_ITALIC_RE.sub("", s)
    s = s.replace("{{", " ").replace("}}", " ")
    s = DUP_SKILL_RE.sub(r"\1", s)
    return to_ascii(s)


def is_skip_line(text: str) -> bool:
    """Return True for pure quest-point or direct XP lines (handled by rewards[])."""
    if not text:
        return True
    low = text.lower().strip(" .:")
    if not low or low in ("none", "n/a", "nothing"):
        return True
    if QUEST_POINT_RE.match(low):
        return True
    if "lamp" not in low and "tome" not in low and "book" not in low:
        if PURE_XP_RE.match(low) or SCP_XP_RE.match(low):
            return True
        if re.match(r"^[\d,.]+\s+(?:experience|xp)\s+in\s+(?:" + "|".join(SKILLS) + r")\b\.?$", low):
            return True
    return False


def classify_reward(name: str, full_text: str) -> str:
    """Classify a reward entry into item|unlock|lamp|book|other."""
    low_name = name.lower()
    low_full = full_text.lower()
    if UNLOCK_PREFIX_RE.match(low_name) or UNLOCK_PREFIX_RE.match(low_full):
        return "unlock"
    if LAMP_RE.search(low_name) or LAMP_RE.search(low_full):
        return "lamp"
    if BOOK_RE.search(low_name):
        return "book"
    if OTHER_RE.search(low_name):
        return "other"
    if UNLOCK_CONTAINS_RE.search(low_name) and len(low_name.split()) >= 4:
        return "unlock"
    return "item"


def split_name_and_note(text: str) -> tuple[str, str]:
    """Split a cleaned bullet into a crisp searchable name and optional note."""
    cleaned = text.strip().rstrip(".")
    notes: list[str] = []

    # Split verbose wiki prose into crisp reward name + note when a clear
    # separator introduces explanation (colon, spaced dash, relative clause, or second sentence).
    if len(cleaned) > 75:
        for sep_re in (
            re.compile(r"^([^:]{3,80}):\s+(.+)$"),
            re.compile(r"^(.{3,80}?)\s+-\s+(.+)$"),
            re.compile(r"^(.{3,80}?),\s+(which\s+.+|allowing\s+.+|granting\s+.+|used\s+to\s+.+)$", re.IGNORECASE),
            re.compile(r"^(.{3,90}?)\.\s+(.+)$"),
        ):
            m = sep_re.match(cleaned)
            if m:
                cleaned = m.group(1).strip().rstrip(",;:")
                notes.append(m.group(2).strip())
                break

    match = TRAILING_PAREN_RE.match(cleaned)
    if match and match.group(1).strip():
        inner = match.group(2).strip()
        # Keep short canonical item suffixes like "(a)", "(b)", "(e)", "(top)", "(bottom)" in the name.
        if len(inner) > 6 and inner.lower() not in ("top", "bottom", "small", "medium", "large"):
            cleaned = match.group(1).strip()
            notes.insert(0, inner)

    # Trim bare leading articles ("A Potato sack" -> "Potato sack").
    name = re.sub(r"^(?:an?|the)\s+", "", cleaned, flags=re.IGNORECASE).strip()
    if not name:
        name = cleaned
    if name and name[0].islower():
        name = name[0].upper() + name[1:]
    note = "; ".join(n for n in notes if n)
    return name, note


def extract_reward_blocks(wikitext: str) -> tuple[list[str], bool]:
    """Return raw reward bullet blocks and whether any Rewards structure was found."""
    blocks: list[str] = []
    found_structure = False

    tpl = extract_template(wikitext, "Quest rewards")
    if tpl:
        found_structure = True
        rewards_param = extract_template_param(tpl, "rewards")
        if rewards_param:
            blocks.append(rewards_param)

    section = extract_section(wikitext, "Rewards", "Reward")
    if section:
        found_structure = True
        remainder = section
        if tpl and tpl in remainder:
            remainder = remainder.replace(tpl, "")
        if remainder.strip():
            blocks.append(remainder)

    return blocks, found_structure


def parse_item_rewards(wikitext: str) -> tuple[list[dict[str, str]], bool]:
    """Parse non-XP item/unlock/lamp/book/other rewards from quest wikitext.

    Returns (rewards_list, parsed_ok). parsed_ok is False when no Rewards template
    or ==Rewards== / ==Reward== section was found on the page.
    """
    blocks, found_structure = extract_reward_blocks(wikitext)
    if not found_structure:
        return [], False

    entries: list[dict[str, str]] = []
    seen: set[tuple[str, str]] = set()
    in_music_subsection = False

    for block in blocks:
        for raw_line in block.splitlines():
            stripped = raw_line.strip()
            if not stripped:
                continue
            sub_m = SUBSECTION_HEADING_RE.match(stripped)
            if sub_m:
                sub_title = sub_m.group(1).strip().lower()
                in_music_subsection = "music" in sub_title or "transcript" in sub_title
                continue
            if in_music_subsection:
                continue

            bullet_m = BULLET_RE.match(stripped)
            if not bullet_m:
                continue
            depth = len(bullet_m.group(1)) - 1
            text = clean_wikitext_line(bullet_m.group(2))
            if is_skip_line(text):
                continue

            if depth > 0 and len(text.split()) > 14 and not (
                LAMP_RE.search(text) or BOOK_RE.search(text) or UNLOCK_PREFIX_RE.match(text)
            ):
                continue

            name, note = split_name_and_note(text)
            if not name or is_skip_line(name):
                continue
            kind = classify_reward(name, text)
            if kind not in VALID_KINDS:
                kind = "other"

            key = (name.lower(), kind)
            if key in seen:
                continue
            seen.add(key)

            entry: dict[str, str] = {"name": name, "kind": kind}
            if note:
                entry["note"] = note
            entries.append(entry)

    return entries, True


def _resolve_quest_name(raw_quest: str, canonical_by_lower: dict[str, str]) -> str:
    """Resolve a wiki quest link/title to a canonical quest name in quests.json, or ''."""
    cleaned = to_ascii(strip_wiki_links(raw_quest)).strip()
    low = cleaned.lower()
    if low in canonical_by_lower:
        return canonical_by_lower[low]
    alias = QUEST_ALIASES.get(low)
    if alias and alias.lower() in canonical_by_lower:
        return canonical_by_lower[alias.lower()]
    if "/" in low:
        base = low.split("/", 1)[0].strip()
        if base in canonical_by_lower:
            return canonical_by_lower[base]
    return ""


def parse_quest_item_rewards_page(
    wikitext: str,
    canonical_by_lower: dict[str, str],
) -> dict[str, list[dict[str, str]]]:
    """Parse [[Quest item rewards]] tables into quest_name -> list of ItemReward dicts."""
    by_quest: dict[str, list[dict[str, str]]] = {}
    if not wikitext:
        return by_quest

    matches = list(SECTION_HEADING_RE.finditer(wikitext))
    for idx, match in enumerate(matches):
        section_name = match.group(1).strip().lower()
        if section_name not in ("weapons", "armour", "miscellaneous items", "cosmetics"):
            continue
        start = match.end()
        end = matches[idx + 1].start() if idx + 1 < len(matches) else len(wikitext)
        body = wikitext[start:end]

        for row in body.split("|-"):
            lines = [ln.strip() for ln in row.splitlines() if ln.strip().startswith("|") and not ln.strip().startswith("|}")]
            if not lines:
                continue
            if "||" in lines[0]:
                cells = [c.strip() for c in lines[0].lstrip("|").split("||", 1)]
                if len(cells) < 2:
                    continue
                quest_cell, reward_cell = cells[0], cells[1]
            elif len(lines) >= 2:
                quest_cell = lines[0].lstrip("|").strip()
                reward_cell = " ".join(ln.lstrip("|").strip() for ln in lines[1:])
            else:
                continue

            q_links = WIKI_LINK_RE.findall(quest_cell)
            if not q_links:
                continue
            quest_name = _resolve_quest_name(q_links[0][0], canonical_by_lower)
            if not quest_name:
                continue

            # Extract each {{plink|...}} / {{plinkp|...}} item name and any standalone [[...]] item links.
            raw_items: list[str] = []
            reward_clean = REF_TAG_RE.sub("", reward_cell)
            for pm in PLINK_RE.finditer(reward_clean):
                item_name = to_ascii(_replace_plink(pm))
                if item_name:
                    raw_items.append(item_name)
            stripped_plinks = PLINK_RE.sub("", reward_clean)
            for target, display in WIKI_LINK_RE.findall(stripped_plinks):
                if target.lower().startswith(("file:", "image:", "category:")):
                    continue
                item_name = to_ascii(display or target.split("#", 1)[0])
                if item_name:
                    raw_items.append(item_name)

            note = "cosmetic" if section_name == "cosmetics" else ""
            for item_name in raw_items:
                if not item_name or is_skip_line(item_name):
                    continue
                if item_name[0].islower():
                    item_name = item_name[0].upper() + item_name[1:]
                kind = classify_reward(item_name, item_name)
                entry: dict[str, str] = {"name": item_name, "kind": kind}
                if note and kind == "item":
                    entry["note"] = note
                by_quest.setdefault(quest_name, []).append(entry)

    return by_quest


def parse_bucket_equipable_items(
    bucket_rows: list[dict[str, Any]],
    canonical_by_lower: dict[str, str],
) -> dict[str, list[dict[str, str]]]:
    """Map OSRS Wiki Bucket equipable quest items into quest_name -> ItemReward dicts."""
    by_quest: dict[str, list[dict[str, str]]] = {}
    for row in bucket_rows:
        slot = to_ascii(str(row.get("infobox_bonuses.equipment_slot") or "")).lower()
        if not slot:
            continue
        raw_name = str(row.get("infobox_item.item_name") or row.get("infobox_item.page_name") or "")
        if BUCKET_SKIP_NAME_RE.search(raw_name):
            continue
        item_name = to_ascii(HTML_TAG_RE.sub("", strip_wiki_links(raw_name)))
        if not item_name or BUCKET_SKIP_NAME_RE.search(item_name):
            continue
        if item_name[0].islower():
            item_name = item_name[0].upper() + item_name[1:]

        raw_quest = str(row.get("infobox_item.quest") or "")
        links = WIKI_LINK_RE.findall(raw_quest)
        candidates = [target for target, _ in links] if links else [raw_quest]
        for cand in candidates:
            quest_name = _resolve_quest_name(cand, canonical_by_lower)
            if not quest_name:
                continue
            kind = classify_reward(item_name, item_name)
            entry: dict[str, str] = {"name": item_name, "kind": kind}
            if kind == "item":
                entry["note"] = f"{slot} slot"
            by_quest.setdefault(quest_name, []).append(entry)

    return by_quest


def _merge_rewards(existing: list[dict[str, str]], additions: list[dict[str, str]]) -> list[dict[str, str]]:
    """Append additions whose name is not already present (case-insensitive) in existing."""
    out = list(existing)
    existing_lower = [e["name"].lower() for e in out]
    for item in additions:
        low = item["name"].lower()
        # Skip if already exact-matched or clearly covered as a whole phrase in an existing entry.
        if any(low == ex or f" {low} " in f" {ex} " for ex in existing_lower):
            continue
        existing_lower.append(low)
        out.append(item)
    return out


def fetch_wiki_pages(titles: list[str], batch_size: int = 50, delay_s: float = 0.25) -> dict[str, dict[str, Any]]:
    """Fetch wikitext and revision metadata for a list of OSRS Wiki page titles."""
    result: dict[str, dict[str, Any]] = {}
    for start in range(0, len(titles), batch_size):
        batch = titles[start:start + batch_size]
        params = urllib.parse.urlencode({
            "action": "query",
            "titles": "|".join(batch),
            "prop": "revisions",
            "rvprop": "content|timestamp|ids",
            "rvslots": "main",
            "redirects": "1",
            "format": "json",
            "formatversion": "2",
        })
        req = urllib.request.Request(
            f"{API_URL}?{params}",
            headers={"User-Agent": USER_AGENT, "Accept": "application/json"},
        )
        with urllib.request.urlopen(req, timeout=30) as resp:
            payload = json.loads(resp.read().decode("utf-8"))

        query = payload.get("query", {})
        norm_map = {n["from"]: n["to"] for n in query.get("normalized", [])}
        redir_map = {r["from"]: r["to"] for r in query.get("redirects", [])}

        pages_by_title: dict[str, dict[str, Any]] = {}
        for page in query.get("pages", []):
            title = page.get("title", "")
            if page.get("missing"):
                pages_by_title[title] = {"missing": True}
                continue
            revs = page.get("revisions") or []
            if not revs:
                pages_by_title[title] = {"missing": True}
                continue
            rev = revs[0]
            content = rev.get("slots", {}).get("main", {}).get("content", "")
            pages_by_title[title] = {
                "title": title,
                "revid": rev.get("revid"),
                "timestamp": rev.get("timestamp", ""),
                "wikitext": content,
            }

        for orig in batch:
            cur = norm_map.get(orig, orig)
            seen_redir: set[str] = set()
            while cur in redir_map and cur not in seen_redir:
                seen_redir.add(cur)
                cur = redir_map[cur]
            result[orig] = pages_by_title.get(cur, {"missing": True})

        if start + batch_size < len(titles) and delay_s > 0:
            time.sleep(delay_s)

    return result


def fetch_bucket_quest_items() -> list[dict[str, Any]]:
    """Query OSRS Wiki Bucket API for equipable items tied to a quest (cosmetics, gear, etc.)."""
    out: list[dict[str, Any]] = []
    offset = 0
    limit = 500
    while True:
        query_str = (
            "bucket('infobox_item')"
            ".join('infobox_bonuses', 'infobox_item.page_name', 'infobox_bonuses.page_name')"
            ".select('infobox_item.page_name','infobox_item.item_name','infobox_item.quest',"
            "'infobox_bonuses.equipment_slot')"
            ".where('infobox_item.quest', '!=', 'No')"
            f".limit({limit}).offset({offset}).run()"
        )
        params = urllib.parse.urlencode({
            "action": "bucket",
            "query": query_str,
            "format": "json",
        })
        req = urllib.request.Request(
            f"{API_URL}?{params}",
            headers={"User-Agent": USER_AGENT, "Accept": "application/json"},
        )
        with urllib.request.urlopen(req, timeout=30) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
        if "error" in payload:
            raise RuntimeError(f"Bucket error: {payload['error']}")
        rows = payload.get("bucket") or []
        if not rows:
            break
        for row in rows:
            q = (row.get("infobox_item.quest") or "").strip()
            slot = (row.get("infobox_bonuses.equipment_slot") or "").strip()
            if q and slot and q.lower() not in ("no", "none", "n/a", "yes"):
                out.append(row)
        if len(rows) < limit:
            break
        offset += limit
        time.sleep(0.2)
    return out


def populate_quests_graph(
    graph: dict[str, Any],
    pages: dict[str, dict[str, Any]],
    quest_item_rewards_wikitext: str = "",
    bucket_rows: list[dict[str, Any]] | None = None,
) -> dict[str, Any]:
    """Attach item_rewards to every quest in graph in-place and return a summary report."""
    canonical_by_lower = {q["name"].lower(): q["name"] for q in graph.get("quests", []) if q.get("name")}
    curated_by_quest = parse_quest_item_rewards_page(quest_item_rewards_wikitext, canonical_by_lower)
    bucket_by_quest = parse_bucket_equipable_items(bucket_rows or [], canonical_by_lower)

    unparsed: list[str] = []
    latest_timestamp = ""
    quests_with_rewards = 0
    total_rewards = 0

    for quest in graph.get("quests", []):
        name = quest.get("name", "")
        page = pages.get(name)
        if not page or page.get("missing") or not page.get("wikitext"):
            rewards: list[dict[str, str]] = []
            parsed_ok = False
        else:
            ts = page.get("timestamp", "")
            if ts and ts > latest_timestamp:
                latest_timestamp = ts
            rewards, parsed_ok = parse_item_rewards(page["wikitext"])

        if not parsed_ok:
            unparsed.append(name)

        rewards = _merge_rewards(rewards, curated_by_quest.get(name, []))
        rewards = _merge_rewards(rewards, bucket_by_quest.get(name, []))
        quest["item_rewards"] = rewards

        if rewards:
            quests_with_rewards += 1
            total_rewards += len(rewards)

    return {
        "total_quests": len(graph.get("quests", [])),
        "quests_with_item_rewards": quests_with_rewards,
        "total_item_rewards": total_rewards,
        "latest_revision_timestamp": latest_timestamp,
        "unparsed_quests": unparsed,
    }


def audit_report(graph: dict[str, Any], pages: dict[str, dict[str, Any]], report: dict[str, Any]) -> str:
    """Return a human-readable quality audit of parsed quest rewards."""
    lines: list[str] = []
    by_kind: dict[str, int] = {}
    suspicious: list[str] = []
    empty_ok: list[tuple[str, str]] = []
    unparsed_set = set(report["unparsed_quests"])

    for q in graph.get("quests", []):
        name = q.get("name", "")
        rews = q.get("item_rewards", [])
        if name in ("The Final Dawn", "Mage Arena I", "Mage Arena II", "Rag and Bone Man II"):
            lines.append(f"=== {name} ===")
            lines.append(json.dumps(rews, indent=2))
        if not rews and name not in unparsed_set:
            wt = pages.get(name, {}).get("wikitext", "")
            sec = extract_section(wt, "Rewards", "Reward")[:200].replace("\n", " | ")
            empty_ok.append((name, sec))
        for r in rews:
            by_kind[r["kind"]] = by_kind.get(r["kind"], 0) + 1
            rname = r["name"]
            if any(tok in rname for tok in ("{{", "}}", "[[", "]]", "|", "<", ">")) or len(rname) > 120:
                suspicious.append(f"{name}: [{r['kind']}] {rname}")

    lines.append(f"\n=== Kinds ===\n{json.dumps(by_kind, indent=2)}")
    lines.append(f"\n=== Unparsed ({len(report['unparsed_quests'])}) ===")
    for name in report["unparsed_quests"]:
        lines.append(f"- {name}")
    lines.append(f"\n=== Parsed OK but empty ({len(empty_ok)}) ===")
    for name, sec in empty_ok:
        lines.append(f"- {name}: {sec}")
    lines.append(f"\n=== Suspicious entries ({len(suspicious)}) ===")
    for item in suspicious[:30]:
        lines.append(f"- {item}")
    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--quests-json", type=Path, default=DEFAULT_QUESTS_JSON)
    parser.add_argument("--cache-in", type=Path, default=None, help="Load fetched wiki bundle JSON instead of hitting the wiki")
    parser.add_argument("--cache-out", type=Path, default=None, help="Save fetched wiki bundle JSON to this path")
    parser.add_argument("--batch-size", type=int, default=50)
    parser.add_argument("--dry-run", action="store_true", help="Parse and report without writing quests.json")
    parser.add_argument("--audit", action="store_true", help="Print a detailed quality audit of parsed rewards")
    args = parser.parse_args(argv)

    graph = json.loads(args.quests_json.read_text(encoding="utf-8"))
    titles = [q["name"] for q in graph.get("quests", [])]

    if args.cache_in:
        bundle = json.loads(args.cache_in.read_text(encoding="utf-8"))
        pages = bundle.get("pages", bundle)
        qir_wikitext = bundle.get("quest_item_rewards_wikitext", "")
        bucket_rows = bundle.get("bucket_rows", [])
    else:
        all_titles = titles + ["Quest item rewards"]
        fetched = fetch_wiki_pages(all_titles, batch_size=args.batch_size)
        qir_page = fetched.pop("Quest item rewards", {})
        qir_wikitext = qir_page.get("wikitext", "")
        pages = fetched
        bucket_rows = fetch_bucket_quest_items()
        if args.cache_out:
            args.cache_out.write_text(
                json.dumps(
                    {
                        "pages": pages,
                        "quest_item_rewards_wikitext": qir_wikitext,
                        "quest_item_rewards_timestamp": qir_page.get("timestamp", ""),
                        "bucket_rows": bucket_rows,
                    },
                    indent=2,
                ),
                encoding="utf-8",
            )

    report = populate_quests_graph(
        graph,
        pages,
        quest_item_rewards_wikitext=qir_wikitext,
        bucket_rows=bucket_rows,
    )

    if not args.dry_run:
        args.quests_json.write_text(
            json.dumps(graph, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )

    print(json.dumps(report, indent=2))
    if args.audit:
        print(audit_report(graph, pages, report))
    return 0


if __name__ == "__main__":
    sys.exit(main())
