"""Reads the "Locations" / "Location comparison" table of a wiki "Slayer task/<task>" page.

The tables have the columns Location, Map (or Maplink), Amount, Multicombat, Cannonable, Safespottable, Notes
(docs/research/wiki-api.md). Only the mechanical facts are taken: the row label, the monster pins of the map
template, the first number of the Amount cell and the {{Yes}}/{{No}} flags. Anything else stays unknown.
"""

import re

_HEADING = re.compile(r"^(=+)\s*(Locations?|Location comparisons?)\s*=+\s*$", re.IGNORECASE | re.MULTILINE)
_PIN = re.compile(r"^\s*(\d{3,5})\s*,\s*(\d{3,5})\s*(?:,.*)?$")
_PLANE = re.compile(r"^\s*plane\s*=\s*(\d)\s*$")
_COLON = re.compile(r"^\s*(\d{3,5})\s*:\s*(\d{3,5})\s*(?:,.*)?$")
_XY = re.compile(r"^\s*x:\s*(\d+)\s*,\s*y:\s*(\d+)\s*(?:,.*)?$")
_X = re.compile(r"^\s*x\s*=\s*(\d+)\s*$")
_Y = re.compile(r"^\s*y\s*=\s*(\d+)\s*$")
_NUMBER = re.compile(r"\d+")


class TableError(Exception):
	pass


def split_top(text, sep):
	"""Split text on sep where it is outside {{templates}} and [[links]]."""
	parts, depth, start, i = [], 0, 0, 0
	while i < len(text):
		two = text[i:i + 2]
		if two in ("{{", "[["):
			depth += 1
			i += 2
			continue
		if two in ("}}", "]]"):
			depth = max(0, depth - 1)
			i += 2
			continue
		if depth == 0 and text.startswith(sep, i):
			parts.append(text[start:i])
			i += len(sep)
			start = i
			continue
		i += 1
	parts.append(text[start:])
	return parts


def _section(wikitext):
	m = _HEADING.search(wikitext)
	if not m:
		return None
	level = len(m.group(1))
	rest = wikitext[m.end():]
	end = re.search(r"^={1,%d}[^=].*=\s*$" % level, rest, re.MULTILINE)
	return rest[:end.start()] if end else rest


def _cells(row):
	"""Cells of one table row ("\n|a\n|b" or "|a||b"), split outside templates."""
	cells = []
	for line in split_top(row, "\n"):
		line = line.strip()
		if not line.startswith("|") or line.startswith("|}"):
			if cells and line and not line.startswith("!"):
				cells[-1] += "\n" + line
			continue
		cells.extend(c.strip() for c in split_top(line[1:], "||"))
	return cells


def templates(text, name):
	"""Parameter text of every top-level-or-nested {{name|...}} template, matching nested braces."""
	out = []
	for m in re.finditer(r"\{\{\s*" + re.escape(name) + r"\s*\|", text, re.IGNORECASE):
		depth, i = 1, m.end()
		while i < len(text) and depth:
			if text.startswith("{{", i):
				depth += 1
				i += 2
			elif text.startswith("}}", i):
				depth -= 1
				i += 2
			else:
				i += 1
		if depth == 0:
			out.append(text[m.end():i - 2])
	return out


def map_pins(cell):
	"""(plane, [(x, y)]) of every {{Map}} template in the cell; plane 0 unless a template says otherwise (the last
	template's plane wins: only the travel estimate uses these, and it ignores planes)."""
	points = map_points(cell)
	plane = points[-1][2] if points else 0
	return plane, [(x, y) for x, y, _ in points]


def map_points(cell):
	"""[(x, y, plane)] of every {{Map}} template in the cell, each pin on its own template's plane (default 0).
	A row may map several floors with one template per floor (Slayer task/Monkeys, Marim)."""
	pins = []
	for template in templates(cell, "Map"):
		x = y = None
		plane = 0
		before = len(pins)
		for param in split_top(template, "|"):
			if _PLANE.match(param):
				plane = int(_PLANE.match(param).group(1))
			elif _PIN.match(param):
				pins.append([int(_PIN.match(param).group(1)), int(_PIN.match(param).group(2))])
			elif _XY.match(param):
				pins.append([int(_XY.match(param).group(1)), int(_XY.match(param).group(2))])
			elif _COLON.match(param):
				pins.append([int(_COLON.match(param).group(1)), int(_COLON.match(param).group(2))])
			elif _X.match(param):
				x = int(_X.match(param).group(1))
			elif _Y.match(param):
				y = int(_Y.match(param).group(1))
		# x=/y= centre the map; they mark a point only when the template lists no pins of its own.
		if x is not None and y is not None and len(pins) == before:
			pins.append([x, y])
		# plane= may come after the pins in the template, so it is applied once the template is read.
		for pin in pins[before:]:
			pin.append(plane)
	return [tuple(p) for p in pins]


def flag(cell):
	text = re.sub(r"<[^>]+>", "", cell).strip()
	if text.lower() == "{{yes}}":
		return "yes"
	if text.lower() == "{{no}}":
		return "no"
	return "unknown"


def parse(wikitext):
	"""Rows of the page's locations table: [{label, plane, pins, points, amount, multiCombat, cannon, safespot}]."""
	section = _section(wikitext)
	if section is None:
		raise TableError("no Locations / Location comparison section")
	table = re.search(r"\{\|(.*?)\n\|\}", section, re.DOTALL)
	if not table:
		raise TableError("no table in the locations section")
	rows = re.split(r"\n\|-[^\n]*", table.group(1))
	# A header cell may carry attributes ('width="120px"|Amount'): the text is after the last bar.
	headers = [h.split("|")[-1].strip().lower() for h in re.findall(r"^!\s*(.*)$", rows[0], re.MULTILINE)]

	def column(*names):
		for i, h in enumerate(headers):
			if any(h.startswith(n) for n in names):
				return i
		raise TableError("no column %s in %s" % (names, headers))

	idx = {"label": column("location"), "map": column("map"), "amount": column("amount"),
		"multi": column("multicombat", "multi"), "cannon": column("cannon"), "safe": column("safespot")}
	out = []
	for row in rows[1:]:
		cells = _cells(row)
		if not cells:
			continue
		if len(cells) < len(headers) - 1:
			raise TableError("row %r has %d cells, expected %d" % (cells[:1], len(cells), len(headers)))
		plane, pins = map_pins(cells[idx["map"]])
		points = map_points(cells[idx["map"]])
		amount = _NUMBER.search(re.sub(r"\{\{[^}]*\}\}", lambda m: m.group(0) if "nowrap" in m.group(0) else "",
			cells[idx["amount"]]))
		out.append({
			"label": " ".join(cells[idx["label"]].split()),
			"plane": plane,
			"pins": sorted(set(pins)),
			"points": sorted(set(points)),
			"amount": int(amount.group(0)) if amount else None,
			"multiCombat": flag(cells[idx["multi"]]),
			"cannon": flag(cells[idx["cannon"]]),
			"safespot": flag(cells[idx["safe"]]),
		})
	return out
