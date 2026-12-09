import io
import os
import tempfile
import unittest
import urllib.error

from datagen import http


class FakeClock:
	def __init__(self):
		self.now = 100.0
		self.sleeps = []

	def clock(self):
		return self.now

	def sleep(self, seconds):
		self.sleeps.append(seconds)
		self.now += seconds


class FetcherTest(unittest.TestCase):
	def setUp(self):
		self.tmp = tempfile.TemporaryDirectory()
		self.clock = FakeClock()
		self.calls = []

	def tearDown(self):
		self.tmp.cleanup()

	def fetcher(self, responses, **kwargs):
		def opener(url):
			self.calls.append(url)
			result = responses.pop(0)
			if isinstance(result, Exception):
				raise result
			return result
		return http.Fetcher(self.tmp.name, sleep=self.clock.sleep, clock=self.clock.clock, opener=opener, **kwargs)

	def test_second_fetch_comes_from_cache(self):
		f = self.fetcher([b"body"])
		self.assertEqual(f.fetch("https://x/a")[0], b"body")
		body, meta = f.fetch("https://x/a")
		self.assertEqual(body, b"body")
		self.assertEqual(meta["url"], "https://x/a")
		self.assertEqual(len(self.calls), 1)

	def test_cache_survives_a_new_fetcher_and_offline_mode(self):
		self.fetcher([b"body"]).fetch("https://x/a")
		offline = self.fetcher([], offline=True)
		self.assertEqual(offline.fetch("https://x/a")[0], b"body")
		with self.assertRaises(http.OfflineMiss):
			offline.fetch("https://x/other")

	def test_requests_are_at_least_one_second_apart(self):
		f = self.fetcher([b"1", b"2"])
		f.fetch("https://x/1")
		self.clock.now += 0.25
		f.fetch("https://x/2")
		self.assertEqual(self.clock.sleeps, [0.75])

	def test_retries_server_errors_then_succeeds(self):
		error = urllib.error.HTTPError("https://x/a", 503, "busy", {}, io.BytesIO())
		f = self.fetcher([error, urllib.error.URLError("reset"), b"ok"])
		self.assertEqual(f.fetch("https://x/a")[0], b"ok")
		self.assertEqual(len(self.calls), 3)

	def test_does_not_retry_client_errors(self):
		f = self.fetcher([urllib.error.HTTPError("https://x/a", 404, "missing", {}, io.BytesIO())])
		with self.assertRaises(urllib.error.HTTPError):
			f.fetch("https://x/a")
		self.assertEqual(len(self.calls), 1)
		self.assertFalse(os.listdir(self.tmp.name))

	def test_refresh_prefix_refetches_once_per_run(self):
		self.fetcher([b"old"]).fetch("https://wiki/api?q")
		f = self.fetcher([b"new"], refresh_prefixes=("https://wiki/",))
		self.assertEqual(f.fetch("https://wiki/api?q")[0], b"new")
		self.assertEqual(f.fetch("https://wiki/api?q")[0], b"new")
		self.assertEqual(len(self.calls), 2)

	def test_user_agent_is_descriptive_without_personal_details(self):
		self.assertIn("SlayerBriefing-datagen", http.USER_AGENT)
		self.assertNotIn("@", http.USER_AGENT)


if __name__ == "__main__":
	unittest.main()
