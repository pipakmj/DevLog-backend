"""Check public DevLog responses. Never log bodies, headers, or authentication data."""
import json
import re
import time
import urllib.request
from urllib.error import HTTPError

WEB = "https://dev-log-frontend-eob7.vercel.app"
API = "https://devlog-backend-uezt.onrender.com"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def read(url):
    req = urllib.request.Request(url, headers={"User-Agent": "DevLog/availability", "Cache-Control": "no-cache"})
    with urllib.request.build_opener(NoRedirect).open(req, timeout=90) as result:
        if result.status != 200:
            raise ValueError()
        return result.read(2_000_000).decode("utf-8")


def web(get):
    html = get(WEB + "/")
    asset = re.search(r'src="(/assets/index-[a-zA-Z0-9_-]+\.js)"', html)
    if not asset or 'id="root"' not in html:
        return False
    js = get(WEB + asset[1])
    return API in js and "/auth/refresh" in js and not js.lstrip().startswith("<")


def listing(body):
    return isinstance(json.loads(body)["data"]["content"], list)


def check(get=read):
    tests = {
        "Website": lambda: web(get),
        "Backend": lambda: get(API + "/health").strip() == "OK",
        "Database and Redis": lambda: get(API + "/health/ready").strip() == "READY",
        "Public posts": lambda: listing(get(API + "/api/posts?page=0&size=10")),
        "Public projects": lambda: listing(get(API + "/api/project/all?page=0&size=9")),
    }
    failed = []
    for name, test in tests.items():
        try:
            if not test():
                raise ValueError()
            print(name, "OK", flush=True)
            continue
        except HTTPError as error:
            reason = f"HTTP {error.code}"
        except (KeyError, TypeError, ValueError):
            reason = "unexpected response"
        except OSError:
            reason = "connection error"
        except Exception:
            reason = "request failed"
        failed.append(f"{name} ({reason})")
        if name == "Backend":
            break  # A sleeping service can take a minute to start.
    return failed


def run(get=read, sleep=time.sleep):
    for delay in (0, 35, 60):
        if delay:
            sleep(delay)
        failures = check(get)
        if not failures:
            return 0
        print("Retryable check:", ", ".join(failures), flush=True)
    print("::error::DevLog unavailable: " + ", ".join(failures))
    return 1


if __name__ == "__main__":
    raise SystemExit(run())
