"""Normalisation rules for messy upstream values. Every rule lives here and is unit-tested.

Unrecognised values become UNKNOWN / OTHER; we never guess. Raw values are kept
next to normalised ones in the output so the plugin can show the wiki's own wording.
"""

import html
import re

ATTACK_STYLES = ("STAB", "SLASH", "CRUSH", "MELEE", "RANGED", "MAGIC", "DRAGONFIRE", "TYPELESS", "OTHER")
_CONTROL = re.compile(r"[\x00-\x1f\x7f]")
_STYLE_SPLIT = re.compile(r"\||<br\s*/?>", re.IGNORECASE)
_NO_STYLE = {"", "n/a", "none"}
# Hybrid wiki categories ("Magical melee": a melee-looking attack resolved differently) do not fit a
# single combat type, so they are OTHER and the raw text is shown instead.
_HYBRID = ("magical melee", "magical ranged", "ranged magic", "ranged melee")


def clean_text(value):
	"""Strip control characters (the wiki data has stray DEL bytes) and surrounding whitespace."""
	if value is None:
		return None
	return _CONTROL.sub("", str(value)).strip()


_LINK = re.compile(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]")


def plain_text(value):
	"""Wiki text shown as-is: [[Page|label]] and [[Page]] links become their label."""
	cleaned = clean_text(value)
	return None if cleaned is None else _LINK.sub(r"\1", cleaned)


_BREAK = re.compile(r"\s*<br\s*/?>\s*", re.IGNORECASE)


def max_hit_text(wiki_values, calc_value):
	"""
	Every max hit the wiki infobox lists, joined with ", " (the DPS calc's copy keeps only the first, e.g. "60 (melee)"
	for General Graardor, whose infobox also gives "35 (ranged)"); line breaks inside one value become ", " too.
	Falls back to the calc's text when the wiki row has none.
	"""
	values = wiki_values if isinstance(wiki_values, list) else [wiki_values] if wiki_values else []
	parts = []
	for v in values + ([] if values else [calc_value]):
		for piece in _max_hit_pieces(clean_text(v) or ""):
			if piece and piece not in parts:
				parts.append(piece)
	return ", ".join(parts) or None


_REF_MARKER = re.compile(r"'\"`UNIQ--.*?-QINU`\"'")
_PLAINLIST = re.compile(r"<div[^>]*plainlist[^>]*>(.*?)</div>", re.IGNORECASE | re.DOTALL)
_TAG = re.compile(r"<[^>]+>")


def _max_hit_pieces(text):
	"""Rendered-wikitext leftovers: reference markers, entities, a {{plainlist}} of "*" bullets, line breaks."""
	text = html.unescape(_REF_MARKER.sub("", text)).replace("\u2009", "")
	text = _PLAINLIST.sub(lambda m: "<br>".join(m.group(1).split("*")), text)
	return [_TAG.sub("", p).strip() for p in _BREAK.split(text)]


def attack_style(token):
	"""Map one raw style string to an AttackStyle name, or None when it says "no attack"."""
	t = clean_text(token).lower()
	if t in _NO_STYLE:
		return None
	if t.startswith("typeless"):
		return "TYPELESS"
	if t == "dragonfire":
		return "DRAGONFIRE"
	if any(t.startswith(h) for h in _HYBRID):
		return "OTHER"
	for melee in ("stab", "slash", "crush"):
		if melee in t:
			return melee.upper()
	if "melee" in t:
		return "MELEE"
	if "ranged" in t:
		return "RANGED"
	if "magic" in t:
		return "MAGIC"
	return "OTHER"


def attack_styles(raw_list):
	"""Normalise a list of raw style strings. Returns (sorted unique styles, cleaned raw strings)."""
	raw = [clean_text(r) for r in (raw_list or []) if clean_text(r)]
	styles = set()
	for r in raw:
		for token in _STYLE_SPLIT.split(r):
			style = attack_style(token)
			if style:
				styles.add(style)
	return [s for s in ATTACK_STYLES if s in styles], raw


def poison(raw):
	"""Map the wiki 'poisonous' field to NONE|POISON|VENOM|DISEASE|UNKNOWN."""
	t = clean_text(raw)
	if t is None:
		return "UNKNOWN"
	t = t.lower()
	if t == "no":
		return "NONE"
	# Qualified "No (...)" answers describe conditional poison; they are not a plain no.
	if t.startswith("no"):
		return "UNKNOWN"
	if t.startswith("yes"):
		return "VENOM" if "venom" in t else "POISON"
	if "disease" in t:
		return "DISEASE"
	return "UNKNOWN"


def tri_state_immune(raw):
	t = clean_text(raw)
	if t is None:
		return "unknown"
	t = t.lower()
	if t == "immune":
		return "yes"
	if t == "not immune":
		return "no"
	return "unknown"


def weakness(raw):
	"""DPS-calc weakness {element, severity} -> {element, percent} or None."""
	if not raw or not raw.get("element") or raw["element"].lower() == "none":
		return None
	return {"element": raw["element"].upper(), "percent": raw["severity"]}


def burn_immunity(raw):
	return raw.upper() if raw else None


def id_list(raw_list):
	"""Parse wiki NPC id values ("415", "7241, 7242", "beta123") into sorted unique ints."""
	ids = set()
	for value in raw_list or []:
		for part in re.split(r"[,\s]+", str(value)):
			if part.isdigit():
				ids.add(int(part))
	return sorted(ids)


def slug(text):
	t = clean_text(text).lower().replace("'", "")
	return re.sub(r"[^a-z0-9]+", "-", t).strip("-")


def monster_key(name, version):
	return slug(name) + ("#" + slug(version) if version and clean_text(version) else "")


def task_name_key(name):
	"""Comparable form of a task name: wiki categories ("Aviansie") vs cache names ("Aviansies")."""
	t = re.sub(r"[^a-z]", "", clean_text(name).lower())
	return t[:-1] if t.endswith("s") else t


def amount(value):
	"""Cache amounts use -1 for "player chooses" (boss tasks); that is not a number of kills."""
	return None if value is None or value < 0 else value
