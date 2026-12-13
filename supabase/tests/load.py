"""Read-only concurrency smoke test against the dedicated test environment."""
import concurrent.futures
import json
import os
import statistics
import time
import urllib.request
from threading import Barrier

URL = 'https://refkyejnsecuyjvmrhhr.supabase.co/rest/v1/rpc/library_catalog'
KEY = os.environ['PAGEWELL_TEST_PUBLISHABLE_KEY']

def browse(barrier):
    req = urllib.request.Request(URL, b'{}', {'apikey': KEY, 'Content-Type': 'application/json'})
    barrier.wait(timeout=10)
    start = time.monotonic()
    with urllib.request.urlopen(req, timeout=30) as response:
        assert isinstance(json.load(response), list)
    return time.monotonic() - start

for n in (10, 50, 100):
    barrier = Barrier(n)
    with concurrent.futures.ThreadPoolExecutor(n) as pool:
        jobs = [pool.submit(browse, barrier) for _ in range(n)]
        times = [j.result() for j in jobs if not j.exception()]
        print(n, 'clients,', len(times), 'successes, median seconds', statistics.median(times) if times else None, flush=True)
        assert len(times) == n
