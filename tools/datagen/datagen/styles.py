"""weapon-styles.json: attack styles per weapon category, from the wiki's Module:CombatStyles.

The module (https://oldschool.runescape.wiki/w/Module:CombatStyles) renders the combat-options
tables on every weapon page and Weapons/Categories, so it is the wiki's own structured source. We
read its two data tables (WeaponStyles, WeaponTypes) with a small Lua table-constructor parser; the
rendering functions are ignored.
"""

import re

MODULE_PAGE = "Module:CombatStyles"
SOURCE = "https://oldschool.runescape.wiki/w/Module:CombatStyles"

_TOKEN = re.compile(r"""
	(?P<space>\s+|--[^\n]*)
	|(?P<string>'(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*")
	|(?P<name>[A-Za-z_][A-Za-z0-9_]*)
	|(?P<number>-?\d+(?:\.\d+)?)
	|(?P<punct>[{}\[\]=,])
""", re.VERBOSE)


class LuaError(ValueError):
	pass


def _tokens(text):
	pos, out = 0, []
	while pos < len(text):
		m = _TOKEN.match(text, pos)
		if not m:
			raise LuaError("unexpected Lua text at %d: %r" % (pos, text[pos:pos + 30]))
		pos = m.end()
		kind = m.lastgroup
		if kind == "space":
			continue
		value = m.group(kind)
		if kind == "string":
			value = re.sub(r"\\(.)", r"\1", value[1:-1])
		out.append((kind, value))
	return out


class _Parser:
	"""Parses one table constructor. Values: strings, numbers, nested tables, and references of the
	form ``Name['a']['b']`` resolved against already-parsed tables in ``env``."""

	def __init__(self, tokens, env):
		self.tokens, self.pos, self.env = tokens, 0, env

	def peek(self):
		return self.tokens[self.pos] if self.pos < len(self.tokens) else (None, None)

	def take(self, kind=None, value=None):
		tok = self.peek()
		if tok[0] is None or (kind and tok[0] != kind) or (value and tok[1] != value):
			raise LuaError("expected %s %s, got %r" % (kind, value, tok))
		self.pos += 1
		return tok[1]

	def value(self):
		kind, value = self.peek()
		if kind == "string":
			self.pos += 1
			return value
		if kind == "number":
			self.pos += 1
			return float(value) if "." in value else int(value)
		if kind == "punct" and value == "{":
			return self.table()
		if kind == "name":
			self.pos += 1
			if value in ("true", "false"):
				return value == "true"
			if value not in self.env:
				raise LuaError("unknown reference %s" % value)
			result = self.env[value]
			while self.peek() == ("punct", "["):
				self.take("punct", "[")
				result = result[self.value()]
				self.take("punct", "]")
			return result
		raise LuaError("unexpected token %r" % ((kind, value),))

	def table(self):
		self.take("punct", "{")
		keyed, listed = {}, []
		while self.peek() != ("punct", "}"):
			if self.peek() == ("punct", "["):
				self.take("punct", "[")
				key = self.value()
				self.take("punct", "]")
				self.take("punct", "=")
				keyed[key] = self.value()
			else:
				listed.append(self.value())
			if self.peek() == ("punct", ","):
				self.take("punct", ",")
		self.take("punct", "}")
		if keyed and listed:
			raise LuaError("mixed table")
		return keyed if keyed else listed


def parse_local_tables(source, names):
	"""Parse ``local <name> = {...}`` for each name, in order, so later tables can reference earlier ones."""
	env = {}
	for name in names:
		m = re.search(r"local\s+" + re.escape(name) + r"\s*=\s*\{", source)
		if not m:
			raise LuaError("table %s not found" % name)
		tokens = _tokens(source[m.end() - 1:_matching_brace(source, m.end() - 1) + 1])
		parser = _Parser(tokens, env)
		env[name] = parser.table()
		if parser.pos != len(tokens):
			raise LuaError("trailing tokens after %s" % name)
	return env


def _matching_brace(text, start):
	"""Index of the brace closing text[start] ('{'), skipping quoted strings and comments."""
	depth, i = 0, start
	while i < len(text):
		c = text[i]
		if c in "'\"":
			j = i + 1
			while text[j] != c:
				j += 2 if text[j] == "\\" else 1
			i = j
		elif text.startswith("--", i):
			i = text.index("\n", i)
		elif c == "{":
			depth += 1
		elif c == "}":
			depth -= 1
			if depth == 0:
				return i
		i += 1
	raise LuaError("unbalanced braces")


def key(name):
	"""Module weapon type ("2h Sword", "Multi-Melee") -> key matching equipment.category_key."""
	return re.sub(r"[^A-Z0-9]+", "_", name.upper()).strip("_")


_ATTACK_TYPES = {"stab": ("STAB", None), "slash": ("SLASH", None), "crush": ("CRUSH", None),
	"magic": ("MAGIC", None), "ranged": ("RANGED", None), "standard": ("RANGED", "STANDARD"),
	"heavy": ("RANGED", "HEAVY"), "light": ("RANGED", "LIGHT"), "none": ("NONE", None)}
_SKILL_ICON = re.compile(r"\[\[File:(\w+) icon\.png")
_BOOST = re.compile(r"^\+(\d+) (.+)$")


def parse_boost(text):
	"""'+3 Attack' -> {"ATTACK": 3}; '+1 Attack, Strength, Defence' -> each 1; 'None' -> {}."""
	text = text.strip()
	if text == "None":
		return {}
	m = _BOOST.match(text)
	if not m:
		raise ValueError("unrecognised boost %r" % text)
	return {s.strip().upper(): int(m.group(1)) for s in m.group(2).split(",")}


def build(module_source):
	env = parse_local_tables(module_source, ("WeaponStyles", "WeaponTypes"))
	categories = {}
	for type_name, entry in sorted(env["WeaponTypes"].items()):
		combat, rows = entry[0], entry[1:]
		styles = []
		for row in rows:
			if len(row) == 2:
				# Weapons without combat options (blaster): name and description only.
				styles.append({"name": row[0], "attackType": "NONE", "rangedType": None, "stance": "NONE",
					"experience": [], "boost": {}, "boostRaw": "None", "description": row[1]})
				continue
			name, attack_type, style = row
			if attack_type.lower() not in _ATTACK_TYPES:
				raise ValueError("unknown attack type %r in %s" % (attack_type, type_name))
			attack, ranged = _ATTACK_TYPES[attack_type.lower()]
			boost_raw = style["Boost"]
			styles.append({"name": name, "attackType": attack, "rangedType": ranged,
				"stance": key(style["Weapon Style"]),
				"experience": [s.upper() for s in _SKILL_ICON.findall(style["Experience"])],
				"boost": parse_boost(boost_raw), "boostRaw": boost_raw, "description": None})
		if type_name == "Salamander":
			# The module overrides this cell when rendering: Flare "behaves the same as Rapid, and does
			# not provide a +3 boost to ranged" although the in-game tooltip says Accurate.
			flare = next(s for s in styles if s["name"] == "Flare")
			flare["boost"], flare["boostRaw"] = {}, "None (module display override: behaves as Rapid)"
		categories[key(type_name)] = {"name": type_name, "combat": combat.upper(), "styles": styles}
	return categories
