"""Equip level requirements stated in wiki item-page text.

The cache's requirement params (434-437) are missing on some items whose pages state a level
(Dragon battleaxe, Dragon halberd, Iban's staff, Crystal bow). For those items only, we read the
page's own sentences about wielding/wearing/equipping. The extractor is measured against every item
that does have cache params; tools/datagen/report.md records that agreement.
"""

import re

_SKILL_NAMES = {
	"attack": "ATTACK", "defence": "DEFENCE", "strength": "STRENGTH", "hitpoints": "HITPOINTS",
	"ranged": "RANGED", "prayer": "PRAYER", "magic": "MAGIC", "cooking": "COOKING", "woodcutting": "WOODCUTTING",
	"fletching": "FLETCHING", "fishing": "FISHING", "firemaking": "FIREMAKING", "crafting": "CRAFTING",
	"smithing": "SMITHING", "mining": "MINING", "herblore": "HERBLORE", "agility": "AGILITY",
	"thieving": "THIEVING", "slayer": "SLAYER", "farming": "FARMING", "runecraft": "RUNECRAFT",
	"runecrafting": "RUNECRAFT", "hunter": "HUNTER", "construction": "CONSTRUCTION", "sailing": "SAILING",
}
_SKILL = r"(" + "|".join(sorted(list(_SKILL_NAMES) + ["combat"], key=len, reverse=True)) + r")"
# A skill written as a link ([[Attack]], [[Defence|defence]]) or as a plain word.
_SKILL_TOKEN = (r"(?:\[\[)?" + _SKILL + r"(?:\|[^\]]*)?(?:\]\])?(?![\w-])"
	# "+3 [[prayer bonus]]", "4 prayer per minute", "70 Magic damage": not a level.
	r"(?!\s*(?:bonus|points?|per|damage|experience|xp|boost)\b)")
_MORE = r"(?:\s*(?:,\s*(?:and\s+|or\s+)?|and\s+|or\s+)" + _SKILL_TOKEN + r")*"
_LEVEL_FIRST = re.compile(r"\b(\d{1,2})\s+(?:in\s+)?" + _SKILL_TOKEN + "(" + _MORE + ")", re.IGNORECASE)
_SKILL_FIRST = re.compile(_SKILL_TOKEN + r"\s+level\s+of\s+(?:at\s+least\s+)?(\d{1,2})\b", re.IGNORECASE)
_SCP = re.compile(r"\{\{SCP\|" + _SKILL + r"\|(\d{1,2})", re.IGNORECASE)
_EQUIP = re.compile(r"\b(wield|wielded|wielding|wear|worn|wearing|equip|equipped|equipping)\b", re.IGNORECASE)
# Sentences about making, buying or upgrading an item quote the levels needed for that, not to wear
# it; "outclassed by X, which also requires" quotes another item's levels.
_NOT_EQUIP = re.compile(r"\b(make|made|making|craft|crafted|crafting|create|created|creating|fletch|smith|"
	r"smithed|purchase|purchased|buy|bought|cast|casting|charge|charging|enchant|enchants|imbue|upgrade|"
	r"upgraded|attach|attached|combine|combined|repair|repaired|craftable|outclass\w*|also requires)\b",
	re.IGNORECASE)
# "... required to wield the [[Arclight]]": a sentence about wielding a different, linked item.
_OTHER_ITEM = re.compile(r"\b(?:wield|wear|equip)\w*\s+(?:the\s+|an?\s+)?\[\[([^\]|#]+)", re.IGNORECASE)
_TO_USE = re.compile(r"\s*to\s+use\b", re.IGNORECASE)
# "chop with the axe itself starting at level 58 Woodcutting": a threshold for an effect, not to wield.
_STARTING_AT = re.compile(r"starting\s+at\s+(?:level\s+)?$", re.IGNORECASE)
_SENTENCE = re.compile(r"(?<=[.!?])\s+|\n+")
_STRIP = re.compile(r"<ref[^>]*>.*?</ref>|<ref[^>]*/>|<!--.*?-->", re.DOTALL)


def equip_sentences(wikitext, page_name=None):
	text = _STRIP.sub("", wikitext or "")
	for sentence in _SENTENCE.split(text):
		s = sentence.strip()
		if not s or s.startswith(("|", "{{", "{|", "!", "*", "#", "[[File:", "[[Category:")):
			continue
		if not _EQUIP.search(s) or _NOT_EQUIP.search(s):
			continue
		other = _OTHER_ITEM.search(s)
		if other and page_name and other.group(1).strip().lower() != page_name.lower():
			continue
		yield s


def _put(found, skill, level):
	key = _SKILL_NAMES.get(skill.lower(), "COMBAT")
	found.setdefault(key, level)


def extract(wikitext, page_name=None):
	"""{SKILL: level} from the page's equip sentences ("COMBAT" for a combat level); {} when none
	states a level. Levels followed by "to use" (tool skills: "61 Woodcutting to use") are skipped."""
	found = {}
	for s in equip_sentences(wikitext, page_name):
		for m in _LEVEL_FIRST.finditer(s):
			if _TO_USE.match(s, m.end()) or _STARTING_AT.search(s[:m.start()]):
				continue
			level = int(m.group(1))
			_put(found, m.group(2), level)
			for skill in re.findall(_SKILL_TOKEN, m.group(3) or "", re.IGNORECASE):
				_put(found, skill, level)
		for m in _SKILL_FIRST.finditer(s):
			_put(found, m.group(1), int(m.group(2)))
		for m in _SCP.finditer(s):
			_put(found, m.group(1), int(m.group(2)))
	return found


_QUEST_LINK = re.compile(r"\bcomplet\w*\s+(?:of\s+)?(?:the\s+)?(?:entire\s+)?(?:quest\s+)?\[\[([^\]|#]+)", re.IGNORECASE)
# Partial completion (RFD subquests, Barbarian Training sections), diaries, or negations cannot be
# modelled as "quest FINISHED"; those sentences are left to curation.
_PARTIAL = re.compile(r"\b(sub-?quests?|section|partial\w*|through|up to|diary|not require|no longer|"
	r"if the player|any \d|four|five|six|seven|eight|upon|assuming)\b", re.IGNORECASE)


def quest_id(name):
	"""Wiki quest page name -> RuneLite Quest constant style ("Heroes' Quest" -> "HEROES_QUEST").
	The plugin resolves by Quest#getName first; this is a readable hint."""
	return re.sub(r"[^A-Z0-9]+", "_", name.upper().replace("'", "")).strip("_")


def extract_quests(wikitext, page_name, quest_pages):
	"""Quest names (from quest_pages, the wiki's Quest bucket) whose completion the page's equip
	sentences require. Returns (quests, skipped sentences that mention completion but were not used)."""
	found, skipped = [], []
	for s in equip_sentences(wikitext, page_name):
		links = [m.group(1).strip() for m in _QUEST_LINK.finditer(s)]
		if not links:
			continue
		quests = [q for q in links if q in quest_pages]
		if _PARTIAL.search(s) or not quests or len(quests) != len(links):
			skipped.append(s)
			continue
		for q in quests:
			if q not in found:
				found.append(q)
	return found, skipped
