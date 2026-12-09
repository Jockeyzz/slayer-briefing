"""Item selectors used by the curated files (effects, requirement overrides, spell weapons).

A selector picks calc equipment records by exact ``name`` or full-match ``namePattern``, optionally
narrowed by calc ``versions`` (include) or ``excludeVersions``. A selector that matches nothing is a
curation error, so resolving raises instead of silently tagging nothing.
"""

import re


class SelectorError(ValueError):
	pass


def _matches_name(selector, name):
	if "name" in selector:
		return name == selector["name"]
	if "namePattern" in selector:
		return re.fullmatch(selector["namePattern"], name) is not None
	raise SelectorError("selector needs name or namePattern: %r" % (selector,))


def _matches_version(selector, version):
	if "versions" in selector and version not in selector["versions"]:
		return False
	return version not in selector.get("excludeVersions", ())


def resolve(selector, records):
	"""Ids of the calc records (dicts with id/name/version) that selector picks. Raises if none."""
	ids = sorted(r["id"] for r in records if _matches_name(selector, r["name"]) and _matches_version(selector, r["version"]))
	if not ids:
		raise SelectorError("selector matches no equipment record: %r" % (selector,))
	return ids


def resolve_all(selectors, records):
	ids = set()
	for selector in selectors:
		ids.update(resolve(selector, records))
	return sorted(ids)
