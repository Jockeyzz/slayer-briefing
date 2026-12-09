"""Builds locations.json and travel.json from the curated files and the wiki task pages.

Curated input (data/curated/): travel.json (methods), places.json (entrances), locations/<task>.json.
A location names the row of its task page's locations table ("row"); the row's mechanical facts (monster pins,
amount, multicombat, cannon, safespot) are read from the page by datagen.wikitable, so they are not retyped.
A location on a task without a table carries the same facts in "table" with a "tableSource".

Travel time estimate (labelled as an estimate everywhere it is shown), see ESTIMATE_RULE.
"""

import json
import os

from datagen import collision, sources, wikitable

# Wiki "Game tick": 0.6 seconds. Wiki "Energy": "two tiles per game tick while running".
TICK_SECONDS = 0.6
RUN_TILES_PER_TICK = 2
# Not sourced (no wiki page states them): plain estimates, the same for every method, so they shift all totals
# alike and only matter against a method that takes two teleports.
TELEPORT_TICKS = 5
TRANSITION_TICKS = 2
# WALK: "walk from <town>" - no teleport; the estimate starts at the town, so it does not include getting
# there and such routes rank after teleports (LocationAdvisor).
TELEPORTS_PER_KIND = {"SPELL": 1, "ITEM": 1, "TRANSPORT": 2, "WALK": 0}

ESTIMATE_RULE = (
	"Estimate, not measured. Walk = Chebyshev tiles between wiki map points (method arrival, entrances in "
	"places.json, then the nearest monster pin), run at 2 tiles per 0.6 s tick (wiki Energy, Game tick). Each "
	"transition (stairs, ladder, dungeon entrance) counts 2 ticks and each teleport 5 ticks (estimates); a fairy "
	"ring counts two teleports (house teleport, then the ring). A WALK method ('Walk from <town>') has no teleport: its "
	"estimate starts at the town, so it excludes getting there. Plane changes are counted as transitions only; "
	"stair positions are not modelled. walkComplete is false when a leg has no wiki coordinates (most dungeon "
	"interiors): walkSeconds then holds only the known legs. surfaceComplete is false when a leg outside a "
	"dungeon interior lacks coordinates; such routes are not timed against others. enterAt names a wiki-mapped point "
	"just inside a dungeon entrance: the step to it is a transition, and the walk continues from it to the monsters.")

CURATED_LOCATIONS = "locations"


def read_json(path):
	with open(path, "r", encoding="utf-8") as f:
		return json.load(f)


def load_curated(curated_dir):
	"""(travel methods, places, [(file name, task file)]) from the curated directory."""
	travel = read_json(os.path.join(curated_dir, "travel.json"))
	places = read_json(os.path.join(curated_dir, "places.json"))
	loc_dir = os.path.join(curated_dir, CURATED_LOCATIONS)
	task_files = []
	for name in sorted(os.listdir(loc_dir)):
		if name.endswith(".json"):
			task_files.append((name, read_json(os.path.join(loc_dir, name))))
	return travel, places, task_files


def load_tables(fetcher, task_files):
	"""{page: rows} for every task page a curated file names; TableError propagates with the page name."""
	tables = {}
	fetched = []
	for _, task_file in task_files:
		page = task_file.get("page")
		if page and page not in tables:
			text, fetched_at = sources.load_wikitext(fetcher, page)
			try:
				tables[page] = wikitable.parse(text)
			except wikitable.TableError as e:
				raise wikitable.TableError(page + ": " + str(e))
			fetched.append(fetched_at)
	return tables, fetched


def chebyshev(a, b):
	return max(abs(a[0] - b[0]), abs(a[1] - b[1]))


def _point(p):
	if p is None or p.get("x") is None or p.get("y") is None:
		return None
	return p["x"], p["y"]


def estimate(route, method, places, pins):
	"""{walkTiles, walkSeconds, transitions, walkComplete, surfaceComplete} for one route. surfaceComplete: every
	leg outside a dungeon interior has wiki coordinates, so routes can be compared on it."""
	tiles, complete = 0, True
	at = _point(method.get("arrival"))
	if at is None:
		complete = False
	for place_id in route["path"]:
		nxt = _point(places[place_id])
		if at is not None and nxt is not None:
			tiles += chebyshev(at, nxt)
		else:
			complete = False
		at = nxt
	if route.get("enterAt"):
		# Entering a dungeon: the step from the entrance to the mapped point inside is a transition, not a walk
		# (surface and dungeon coordinates are different map areas).
		at = _point(places[route["enterAt"]])
	if route["then"] == "walk":
		if at is not None and pins:
			tiles += min(chebyshev(at, p) for p in pins)
		else:
			complete = False
	surface = complete
	if route["then"] != "walk":
		complete = False  # inside a dungeon: no wiki coordinates for where the entrance leads
	transitions = route["transitions"]
	seconds = tiles / RUN_TILES_PER_TICK * TICK_SECONDS + transitions * TRANSITION_TICKS * TICK_SECONDS
	return {"walkTiles": tiles, "walkSeconds": round(seconds, 1), "transitions": transitions,
		"walkComplete": complete, "surfaceComplete": surface}


def cast_seconds(method):
	return round(TELEPORTS_PER_KIND[method["kind"]] * TELEPORT_TICKS * TICK_SECONDS, 1)


def map_points(row, routes, place_map, facts_source, paths):
	"""(points, pointsFrom, pointsSource, pointsCheck): where the task's monsters are, as wiki map pins with their
	plane; else the mapped entrances the routes lead to (the last place of each route path with coordinates); else
	none. Used to ask the Shortest Path plugin for a path, so every point is checked against where Shortest Path can
	lead a player (collision.check_points): pins it cannot reach are moved to the plane they are reachable on or
	dropped, and pointsCheck says what changed. Never an invented coordinate."""
	if "points" in row:
		points = [{"x": x, "y": y, "plane": plane} for x, y, plane in row["points"]]
	else:
		# A curated "table" has one plane for all its pins.
		points = [{"x": x, "y": y, "plane": row["plane"]} for x, y in sorted(set(tuple(p) for p in row["pins"]))]
	notes = []
	if points:
		points, note = collision.check_points(points, paths)
		if note:
			notes.append("pins: " + note)
		if points:
			return points, "monsters", facts_source, _check(notes)
	entrances, sources, dropped = [], [], 0
	for route in routes:
		mapped = [place_map[p] for p in route["path"] if _point(place_map[p]) is not None]
		if mapped:
			place = mapped[-1]
			point = {"x": place["x"], "y": place["y"], "plane": place["plane"]}
			if point in entrances:
				continue
			if not paths.reaches(point["x"], point["y"], point["plane"]):
				dropped += 1
				continue
			entrances.append(point)
			sources.append(place["source"])
	if dropped:
		notes.append("entrances: %d dropped, not reachable" % dropped)
	if entrances:
		return entrances, "entrance", " ".join(sorted(set(sources))), _check(notes)
	return [], None, None, _check(notes)


def _check(notes):
	return "; ".join(notes) + " (" + collision.SOURCE + ")" if notes else None


FLAGS = ("multiCombat", "cannon", "safespot")


def row_flags(row, loc):
	"""The row's yes/no/unknown flags, with a curated "flags" entry filling one the table leaves unknown
	(facts stated only in a monster or strategy page's text, each with its source and quote)."""
	out = {f: row[f] for f in FLAGS}
	for flag, fill in loc.get("flags", {}).items():
		out[flag] = fill["value"]
	return out


def _row(tables, page, label):
	for row in tables.get(page, []):
		if row["label"] == label:
			return row
	return None


def build(travel, places, task_files, tables, paths):
	"""(location records, method records, uncurated rows). Assumes the lint passed."""
	place_map = {p["id"]: p for p in places["places"]}
	method_map = {m["id"]: m for m in travel["methods"]}
	methods = []
	for m in sorted(travel["methods"], key=lambda m: m["id"]):
		methods.append({"id": m["id"], "name": m["name"], "kind": m["kind"], "destination": m["destination"],
			"arrival": m.get("arrival"), "castSeconds": cast_seconds(m), "requirements": m["requirements"],
			"source": m["source"]})

	records, uncurated = [], []
	for file_name, tf in task_files:
		slug = file_name[:-len(".json")]
		page = tf.get("page")
		page_url = sources.wiki_url(page) if page else None
		used_rows = set()
		for loc in tf["locations"]:
			if "row" in loc:
				row = _row(tables, page, loc["row"])
				used_rows.add(loc["row"])
				facts_source = page_url
			else:
				row = loc["table"]
				facts_source = loc["tableSource"]
			pins = [tuple(p) for p in row["pins"]]
			flags = row_flags(row, loc)
			multi = flags["multiCombat"]
			bursting = loc.get("goodForBursting", "no" if multi == "no" else "unknown")
			travel_out = []
			for route in loc["routes"]:
				est = estimate(route, method_map[route["methodId"]], place_map, pins)
				est["methodId"] = route["methodId"]
				travel_out.append(est)
			points, points_from, points_source, points_check = map_points(row, loc["routes"], place_map, facts_source,
				paths)
			records.append({
				"id": slug + "/" + loc["id"], "taskId": tf["taskId"], "bossSublistId": tf.get("bossSublistId"),
				"name": loc["name"],
				"konarAreaId": loc.get("konarAreaId"), "monsterKeys": sorted(loc["monsterKeys"]),
				"spawnCount": row["amount"], "multiCombat": multi, "cannon": flags["cannon"],
				"safespot": flags["safespot"], "goodForBursting": bursting,
				"wilderness": loc.get("wilderness", False), "taskOnly": loc.get("taskOnly", False),
				"requirements": loc.get("requirements", []), "travel": travel_out,
				"points": points, "pointsFrom": points_from, "pointsSource": points_source, "pointsCheck": points_check,
				"source": facts_source,
				"routesSource": loc.get("routesSource"),
			})
		for row in tables.get(page, []):
			if row["label"] not in used_rows:
				uncurated.append({"taskId": tf["taskId"], "page": page, "row": row["label"]})
	# Within a task, keep the curated file's order: curators list the places the page recommends first, and the
	# advice falls back to the first one when the player can reach none (id order put e.g. the Abyss first).
	order = {r["id"]: n for n, r in enumerate(records)}
	records.sort(key=lambda r: (r["taskId"], r["bossSublistId"] or 0, order[r["id"]]))
	return records, methods, uncurated


def needs_location(task):
	"""Tasks a player can hold: assigned by a master, or a boss the generic boss task lets them pick. The generic
	boss task itself has no monsters (the player picks one, and the game then reports that boss)."""
	return bool(task["monsterKeys"]) and (bool(task["masters"]) or task["bossSublistId"] is not None)


def report_lines(location_list, uncurated, task_list):
	"""Report section: coverage, tasks still without locations, table rows not curated yet."""
	covered = {(loc["taskId"], loc["bossSublistId"]) for loc in location_list}
	missing = [t for t in task_list if needs_location(t) and (t["id"], t["bossSublistId"]) not in covered]
	routes = [r for loc in location_list for r in loc["travel"]]
	by_from = {}
	for loc in location_list:
		by_from[loc["pointsFrom"]] = by_from.get(loc["pointsFrom"], 0) + 1
	tasks_with_points = {(loc["taskId"], loc["bossSublistId"]) for loc in location_list if loc["points"]}
	out = ["## Locations and travel", "",
		"- Locations: %d over %d tasks; routes: %d (%d with every walking leg on a wiki map)" % (
			len(location_list), len(covered), len(routes), sum(r["walkComplete"] for r in routes)),
		"- Map points (Shortest Path targets): %d locations with monster pins, %d with only a mapped entrance, "
		"%d with none; %d of %d tasks have at least one point" % (by_from.get("monsters", 0),
			by_from.get("entrance", 0), by_from.get(None, 0), len(tasks_with_points), len(covered)),
		"- Locations without any route yet: %d" % sum(not loc["travel"] for loc in location_list), "",
		"### Assigned tasks without locations (%d)" % len(missing), ""]
	out += ["- %d%s %s" % (t["id"], "" if t["bossSublistId"] is None else "/" + str(t["bossSublistId"]), t["name"])
		for t in sorted(missing, key=lambda t: (t["id"], t["bossSublistId"] or 0))]
	out += ["", "### Wiki table rows not curated yet (%d)" % len(uncurated), ""]
	out += ["- task %d, %s: %s" % (u["taskId"], u["page"], u["row"]) for u in uncurated]
	no_points = [loc["id"] for loc in location_list if not loc["points"]]
	out += ["", "### Locations without map points (%d)" % len(no_points), ""]
	out += ["- " + i for i in no_points]
	return out + [""]
