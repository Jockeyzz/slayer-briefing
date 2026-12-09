"""Which tiles the Shortest Path plugin can lead a player to, to check the map pins we hand it (the user saw
"Destination could not be reached", and paths into the wrong place).

Wiki map pins are not always game tiles: a {{Map}} with its own mapID can use the wiki map's own layout (Karuulm
Slayer Dungeon's pins sit ~130 tiles west of the dungeon), and many dungeon tables leave the floor at 0 when the
game has the area on another plane (Slayer Tower basement, God Wars Dungeon). A pin no one can stand on makes
Shortest Path stop short and say the destination cannot be reached.

Other pins are on walkable tiles but in a pocket no transport leads into (the same wiki-layout offsets, or a
dungeon Shortest Path does not know): the path stops short there too.

The data is Shortest Path's own (BSD-2-Clause) at a pinned commit: ``collision-map.zip`` (dumped from the game cache,
the very map its pathfinder searches) and its transport tables. From Lumbridge, walking plus every transport and
teleport in those tables with no requirement checked gives the tiles any player could be led to (``reached``). It
is an upper bound of what Shortest Path finds, and only read at generation time; nothing of it is bundled.
"""

import io
import zipfile
from collections import deque

SHORTEST_PATH_COMMIT = "46d876fb4b4a735a8165ea3499e84d36e225caf4"  # 2026-12-07
COLLISION_MAP_URL = ("https://raw.githubusercontent.com/Skretzo/shortest-path/" + SHORTEST_PATH_COMMIT
	+ "/src/main/resources/collision-map.zip")
SHORTEST_PATH_RESOURCES = ("https://raw.githubusercontent.com/Skretzo/shortest-path/" + SHORTEST_PATH_COMMIT
	+ "/src/main/resources/transports/")
# Every transport table its ResourceLoader reads (teleport_restrictions.tsv only groups teleports).
TRANSPORT_FILES = ("agility_shortcuts", "boats", "canoes", "charter_ships", "fairy_rings", "gnome_gliders",
	"hot_air_balloons", "magic_carpets", "magic_mushtrees", "minecarts", "quetzal_whistle", "quetzals",
	"seasonal_transports", "ships", "spirit_trees", "teleportation_boxes", "teleportation_items",
	"teleportation_levers", "teleportation_minigames", "teleportation_portals", "teleportation_portals_poh",
	"teleportation_spells", "teleportation_spells_home", "teleportation_spells_home_swapped",
	"teleportation_spells_swapped", "teleportation_tablets", "transports", "wilderness_obelisks")
SOURCE = "Shortest Path collision map and transports @" + SHORTEST_PATH_COMMIT[:7] + " (game cache)"
# Lumbridge, where new players start and everyone respawns by default.
START = (3222, 3218, 0)

REGION_SIZE = 64
FLAG_COUNT = 4
FLAG_NORTH = 0
FLAG_EAST = 1
PLANES = 4
# Shortest Path's default "unreachable target distance": a path ending this close to a target reaches it, and a
# blocked target falls back to walkable tiles this close (ShortestPathConfig.unreachableTargetDistance).
NEAR = 2


class CollisionMap:
	"""Tile flags per region, in Shortest Path's layout (SplitFlagMap): per tile four bits, north and east edge
	open plus two wall bits; a region file holds its planes one after another."""

	def __init__(self, regions):
		self._regions = regions

	@classmethod
	def from_zip(cls, data):
		regions = {}
		with zipfile.ZipFile(io.BytesIO(data)) as z:
			for name in z.namelist():
				x, y = (int(v) for v in name.split("_"))
				regions[(x, y)] = z.read(name)
		return cls(regions)

	def has_region(self, x, y):
		return (x // REGION_SIZE, y // REGION_SIZE) in self._regions

	def _flag(self, x, y, plane, flag):
		data = self._regions.get((x // REGION_SIZE, y // REGION_SIZE))
		if data is None:
			return False
		bit = ((plane * REGION_SIZE + y % REGION_SIZE) * REGION_SIZE + x % REGION_SIZE) * FLAG_COUNT + flag
		byte = bit >> 3
		return byte < len(data) and (data[byte] >> (bit & 7)) & 1 == 1

	def walkable(self, x, y, plane):
		"""Not blocked: at least one edge open (CollisionMap.isBlocked negated)."""
		return (self._flag(x, y, plane, FLAG_NORTH) or self._flag(x, y - 1, plane, FLAG_NORTH)
			or self._flag(x, y, plane, FLAG_EAST) or self._flag(x - 1, y, plane, FLAG_EAST))

	def near_walkable(self, x, y, plane):
		return any(self.walkable(x + dx, y + dy, plane) for dx in range(-NEAR, NEAR + 1)
			for dy in range(-NEAR, NEAR + 1))

	def moves(self, x, y, plane):
		"""Cardinal steps out of a tile (diagonals need both cardinals open, so they reach nothing more)."""
		if self._flag(x, y, plane, FLAG_NORTH):
			yield x, y + 1, plane
		if self._flag(x, y - 1, plane, FLAG_NORTH):
			yield x, y - 1, plane
		if self._flag(x, y, plane, FLAG_EAST):
			yield x + 1, y, plane
		if self._flag(x - 1, y, plane, FLAG_EAST):
			yield x - 1, y, plane


def _point(cell):
	parts = cell.split()
	if len(parts) != 3:
		return None
	try:
		return tuple(int(v) for v in parts)
	except ValueError:
		return None


def parse_transports(texts):
	"""(edges {origin: [destination]}, teleports [destination]) from Shortest Path transport tables. A table whose
	header starts "Origin" has origin and destination columns (a row without an origin goes anywhere: a
	teleport); one starting "Destination" lists teleports."""
	edges, teleports = {}, []
	for text in texts:
		mode = None
		for line in text.splitlines():
			if line.startswith("#"):
				head = line.lstrip("# ")
				if head.startswith("Origin\t"):
					mode = "origin"
				elif head.startswith("Destination\t"):
					mode = "destination"
				continue
			cells = line.split("\t")
			if mode == "origin" and len(cells) > 1:
				origin, dest = _point(cells[0]), _point(cells[1])
				if dest and origin:
					edges.setdefault(origin, []).append(dest)
				elif dest:
					teleports.append(dest)
			elif mode == "destination":
				dest = _point(cells[0])
				if dest:
					teleports.append(dest)
	return edges, teleports


class PathMap:
	"""Tiles Shortest Path could lead a player to: reached from START by walking, transports and teleports."""

	def __init__(self, cmap, edges, teleports, start=START):
		self._cmap = cmap
		self.reached = set()
		queue = deque()
		for tile in [start] + list(teleports):
			if tile not in self.reached:
				self.reached.add(tile)
				queue.append(tile)
		while queue:
			tile = queue.popleft()
			for nxt in list(cmap.moves(*tile)) + edges.get(tile, []):
				if nxt not in self.reached:
					self.reached.add(nxt)
					queue.append(nxt)

	def walkable(self, x, y, plane):
		return self._cmap.near_walkable(x, y, plane)

	def reaches(self, x, y, plane):
		"""Reached within Shortest Path's default 2 tiles (a path ending this close counts as arrived)."""
		return any((x + dx, y + dy, plane) in self.reached for dx in range(-NEAR, NEAR + 1)
			for dy in range(-NEAR, NEAR + 1))


def check_points(points, paths):
	"""(kept points, note) for one location's pins, in two questions.

	Is the set in game coordinates? Asked of the walkable tiles (``paths.walkable``): at least half the pins walkable
	on their own plane, or three quarters on one other plane (then the table's floor is wrong and they move there).
	Otherwise the few walkable ones are there by chance, the set uses another layout, and none is trusted.

	Can Shortest Path lead there? Of a trusted set, only the pins it reaches (``paths.reaches``) are kept; with none,
	the caller falls back to the entrances. Never a coordinate that is not a pin."""
	notes = []
	walk = [p for p in points if paths.walkable(p["x"], p["y"], p["plane"])]
	# When most pins are off, the few that land on a walkable tile do so by chance (Kalphite Cave's wiki pins,
	# mapID 42: 5 of 43 walkable, none of them in the cave).
	if walk and 2 * len(walk) >= len(points):
		trusted = walk
		if len(walk) < len(points):
			notes.append("%d of %d not walkable" % (len(points) - len(walk), len(points)))
	else:
		by_plane = {}
		for plane in range(PLANES):
			on = [p for p in points if paths.walkable(p["x"], p["y"], plane)]
			if on:
				by_plane[plane] = on
		ranked = sorted(by_plane.items(), key=lambda kv: -len(kv[1]))
		# Three quarters must agree: half lets scattered coincidences through (River Lum birds: 15 of 28 on plane 1,
		# outdoors; every real floor fix found, God Wars and Slayer Tower basement among them, had 80-100%).
		if not (ranked and 4 * len(ranked[0][1]) >= 3 * len(points) and (len(ranked) == 1
			or len(ranked[1][1]) < len(ranked[0][1]))):
			return [], "all %d pins dropped: %d walkable on their plane, %s" % (len(points), len(walk),
				"not a majority on any plane" if by_plane else "none on any plane")
		plane, on = ranked[0]
		trusted = [{"x": p["x"], "y": p["y"], "plane": plane} for p in on]
		notes.append("plane %d -> %d (%d of %d pins walkable there)" % (points[0]["plane"], plane, len(on),
			len(points)))
	kept = [p for p in trusted if paths.reaches(p["x"], p["y"], p["plane"])]
	if len(kept) < len(trusted):
		notes.append("%d of %d out of Shortest Path's reach" % (len(trusted) - len(kept), len(trusted)))
	return kept, "; ".join(notes) or None
