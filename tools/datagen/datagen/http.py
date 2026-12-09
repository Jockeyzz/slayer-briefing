"""Cached, throttled HTTP fetching for the data generator.

Every response is stored under ``tools/datagen/.cache/http/`` (gitignored) together with a small
metadata file recording the URL and when it was fetched. A later run reads the cache instead of
the network, so a regeneration is reproducible and polite to the OSRS Wiki.
"""

import fcntl
import hashlib
import json
import os
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone

# Descriptive and free of personal details, as the wiki asks (docs/research/wiki-api.md).
USER_AGENT = "SlayerBriefing-datagen/0.1 (RuneLite plugin data generator; https://github.com/runelite/plugin-hub)"
MIN_INTERVAL_SECONDS = 1.0
MAX_ATTEMPTS = 4


class OfflineMiss(Exception):
	"""Raised in offline mode when a URL has never been fetched."""


class Fetcher:
	def __init__(self, cache_dir, offline=False, refresh_prefixes=(), sleep=time.sleep, clock=time.monotonic,
		opener=None):
		self.cache_dir = cache_dir
		self.offline = offline
		# URLs starting with one of these are re-fetched once per run even when cached (wiki refresh).
		self.refresh_prefixes = tuple(refresh_prefixes)
		self._refreshed = set()
		self._sleep = sleep
		self._clock = clock
		self._last_request = None
		self._open = opener or self._default_open
		# With the real clock, the 1 request/second limit holds across processes (parallel curation runs) through a
		# timestamp shared under a file lock; injected clocks (tests) keep the per-instance throttle.
		self._shared_throttle = os.path.join(cache_dir, ".throttle") if clock is time.monotonic else None
		self.network_requests = 0
		os.makedirs(cache_dir, exist_ok=True)

	def _paths(self, url):
		digest = hashlib.sha256(url.encode("utf-8")).hexdigest()[:32]
		return os.path.join(self.cache_dir, digest + ".body"), os.path.join(self.cache_dir, digest + ".meta.json")

	def _wants_refresh(self, url):
		return url.startswith(self.refresh_prefixes) and url not in self._refreshed

	def fetch(self, url):
		"""Return (body bytes, metadata dict) for url, from cache when possible."""
		body_path, meta_path = self._paths(url)
		if os.path.exists(body_path) and os.path.exists(meta_path) and not self._wants_refresh(url):
			with open(body_path, "rb") as f:
				body = f.read()
			with open(meta_path, "r", encoding="utf-8") as f:
				return body, json.load(f)
		if self.offline:
			raise OfflineMiss("not in cache (offline mode): " + url)
		body = self._fetch_network(url)
		meta = {"url": url, "fetchedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")}
		tmp = body_path + ".tmp"
		with open(tmp, "wb") as f:
			f.write(body)
		os.replace(tmp, body_path)
		with open(meta_path, "w", encoding="utf-8") as f:
			json.dump(meta, f, indent=1, sort_keys=True)
		self._refreshed.add(url)
		return body, meta

	def fetch_json(self, url):
		body, meta = self.fetch(url)
		return json.loads(body.decode("utf-8")), meta

	def cached_path(self, url):
		"""Fetch url (if needed) and return the path of the cached body, for large binary downloads."""
		self.fetch(url)
		return self._paths(url)[0]

	def _throttle(self):
		if self._shared_throttle is not None:
			self._throttle_shared()
			return
		if self._last_request is not None:
			wait = MIN_INTERVAL_SECONDS - (self._clock() - self._last_request)
			if wait > 0:
				self._sleep(wait)
		self._last_request = self._clock()

	def _throttle_shared(self):
		with open(self._shared_throttle, "a+") as f:
			fcntl.flock(f, fcntl.LOCK_EX)
			f.seek(0)
			text = f.read().strip()
			if text:
				wait = MIN_INTERVAL_SECONDS - (time.time() - float(text))
				if wait > 0:
					time.sleep(min(wait, MIN_INTERVAL_SECONDS))
			f.seek(0)
			f.truncate()
			f.write(repr(time.time()))

	def _fetch_network(self, url):
		last_error = None
		for attempt in range(MAX_ATTEMPTS):
			self._throttle()
			self.network_requests += 1
			try:
				return self._open(url)
			except urllib.error.HTTPError as e:
				# Client errors other than rate limiting will not get better by retrying.
				if e.code != 429 and e.code < 500:
					raise
				last_error = e
			except urllib.error.URLError as e:
				last_error = e
			self._sleep(2 ** attempt)
		raise last_error

	@staticmethod
	def _default_open(url):
		request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept-Encoding": "identity"})
		with urllib.request.urlopen(request, timeout=120) as response:
			return response.read()
