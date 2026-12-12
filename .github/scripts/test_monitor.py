from contextlib import redirect_stdout
from io import StringIO
import unittest
from unittest.mock import Mock
import monitor


def ok(url):
    return {
        "/": '<div id="root"></div><script src="/assets/index-abc.js"></script>',
        "/assets/index-abc.js": monitor.API + "/auth/refresh",
        "/health": "OK", "/health/ready": "READY",
    }.get(url.split(".app")[-1] if url.startswith(monitor.WEB) else url[len(monitor.API):],
          '{"data":{"content":[]}}')


class MonitorTest(unittest.TestCase):
    def test_empty_lists_are_valid(self):
        self.assertEqual(monitor.check(ok), [])

    def test_startup_retries(self):
        pause = Mock()
        attempts = iter(["Starting up", "OK"])
        self.assertEqual(monitor.run(lambda u: next(attempts) if u.endswith("/health") else ok(u), pause), 0)
        pause.assert_called_once_with(35)

    def test_persistent_dependency_failure(self):
        pause = Mock()
        log = StringIO()
        with redirect_stdout(log):
            result = monitor.run(lambda u: "private error" if u.endswith("/ready") else ok(u), pause)
        self.assertEqual(result, 1)
        self.assertEqual(pause.call_count, 2)
        self.assertIn("::error::", log.getvalue())
        self.assertNotIn("private", log.getvalue())

    def test_html_fallback_cannot_pass_as_javascript_or_data(self):
        def fallback(url):
            if "index-" in url or "/api/" in url:
                return "<html></html>"
            return ok(url)
        self.assertEqual(len(monitor.check(fallback)), 3)


if __name__ == "__main__":
    unittest.main()
