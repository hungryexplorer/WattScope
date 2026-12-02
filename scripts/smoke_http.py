"""Exercise the packaged app on a disposable loopback deployment (Python 3.9+)."""

import argparse
import csv
import io
import json
import uuid
from datetime import datetime, timezone, timedelta
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import ProxyHandler, Request, build_opener


ROOT = Path(__file__).resolve().parents[1]
DAY = {"from": "2025-06-01T16:00:00Z", "to": "2025-06-02T16:00:00Z"}
DEMO_WEEK = {"from": DAY["from"], "to": "2025-06-08T16:00:00Z"}
API = "/api/v1"


def equal(actual, expected):
    if actual != expected:
        raise AssertionError(f"Expected {expected!r}, got {actual!r}")


class Smoke:
    def __init__(self, base):
        address = urlsplit(base)
        if address.scheme != "http" or address.hostname != "127.0.0.1":
            raise ValueError("Use the HTTP address of the disposable loopback deployment.")
        self.base = base.rstrip("/")
        self.opener = build_opener(ProxyHandler({}))

    def fetch(self, path, status=200, headers=None, data=None, method=None):
        request = Request(self.base + path, headers=headers or {}, data=data, method=method)
        try:
            response = self.opener.open(request, timeout=45)
        except HTTPError as error:
            response = error
        with response:
            body = response.read()
            if response.status != status:
                raise AssertionError(f"{request.get_method()} {path}: "
                                     f"expected HTTP {status}, got {response.status}: {body[:300]!r}")
            return response.headers, body

    def get(self, path, query=None):
        if query:
            path += "?" + urlencode(query)
        return json.loads(self.fetch(API + path)[1])

    def create(self, meter):
        self.fetch(API + "/meters", status=201, headers={
            "Content-Type": "application/json", "X-WattScope-Request": "1",
        }, data=json.dumps({"id": meter, "name": meter}).encode("utf-8"))

    def upload(self, meter, content, status=200):
        boundary = "wattscope-" + uuid.uuid4().hex
        body = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="readings.csv"\r\n'
                'Content-Type: text/csv\r\n\r\n').encode() + content + f"\r\n--{boundary}--\r\n".encode()
        headers, result = self.fetch(f"{API}/meters/{meter}/imports/csv", status=status, headers={
            "Content-Type": "multipart/form-data; boundary=" + boundary, "X-WattScope-Request": "1",
        }, data=body)
        if status != 200:
            equal(headers.get_content_type(), "application/problem+json")
        return json.loads(result)

    def verify(self):
        equal(json.loads(self.fetch("/health/ready")[1]), {"status": "UP"})
        headers, page = self.fetch("/")
        equal(headers.get_content_type(), "text/html")
        if b"<html" not in page.lower():
            raise AssertionError("Missing HTML entry page")
        headers, _ = self.fetch("/history")
        equal(headers.get_content_type(), "text/html")
        demo = self.get("/meters/demo-home/summary", DEMO_WEEK)
        equal((demo["energyKwh"], demo["observedSlots"], demo["latest"]["avgPowerW"]),
              ("108.20400", 672, 238))
        for meter in ("smoke-lab", "smoke-roundtrip"):
            summary = self.get(f"/meters/{meter}/summary", DAY)
            equal((summary["expectedSlots"], summary["observedSlots"], summary["energyKwh"],
                   summary["sourceCounts"], summary["latest"]["avgPowerW"]),
                  (96, 4, "1.10000", {"CSV": 4, "SIMULATED": 0}, 2000))
            for tariff, amount in [("example-flat", "0.66"), ("example-tou", "0.90")]:
                report = self.get(f"/meters/{meter}/cost", dict(DAY, tariffId=tariff))
                equal(report["estimatedCost"], amount)
        print("Readiness, SPA, 672 demo readings, CSV round trip, coverage and both tariffs passed.")

    def rejection(self, path, status, **kwargs):
        headers, data = self.fetch(path, status=status, **kwargs)
        equal(headers.get_content_type(), "application/problem+json")
        problem = json.loads(data)
        equal(problem["status"], status)
        for key in ("type", "title", "code", "detail", "requestId"):
            if not isinstance(problem[key], str) or not problem[key]:
                raise AssertionError(f"Problem response is missing {key!r}.")

    def prepare(self):
        self.create("smoke-lab")
        content = (ROOT / "examples" / "four-intervals.csv").read_bytes()
        for inserted, skipped in [(4, 0), (0, 4)]:
            equal(self.upload("smoke-lab", content),
                  {"received": 4, "inserted": inserted, "skipped": skipped, "source": "CSV"})
        headers, exported = self.fetch(f"{API}/meters/smoke-lab/export.csv?" + urlencode(DAY))
        equal(headers.get_content_type(), "text/csv")
        if b"\r" in exported or not headers.get("Content-Disposition", "").startswith("attachment"):
            raise AssertionError("Export must be an LF-only CSV attachment.")
        with io.StringIO(exported.decode("utf-8")) as stream:
            equal(list(csv.reader(stream)), [
                ["interval_start", "avg_power_w"], ["2025-06-01T23:45:00Z", "800"],
                ["2025-06-02T00:00:00Z", "1200"], ["2025-06-02T09:45:00Z", "400"],
                ["2025-06-02T10:00:00Z", "2000"],
            ])
        self.create("smoke-roundtrip")
        equal(self.upload("smoke-roundtrip", exported)["inserted"], 4)
        self.rejection(API + "/meters/absent-meter", 404)
        body = b'{"id":"guard","name":"Guard"}'
        for extra in ({}, {"Origin": "http://outside.invalid", "X-WattScope-Request": "1"}):
            self.rejection(API + "/meters", 403, data=body, headers=dict({"Content-Type": "application/json"}, **extra))
        self.rejection(API + "/meters/guard", 404)
        self.verify()
        self.scale()

    def scale(self):
        self.create("smoke-scale")
        start = datetime(2024, 1, 1, tzinfo=timezone.utc)
        def line(index):
            timestamp = (start + timedelta(minutes=15 * index)).strftime("%Y-%m-%dT%H:%M:%SZ")
            return f"{timestamp},400\n".encode()
        content = b"interval_start,avg_power_w\n" + b"".join(line(index) for index in range(10000))
        self.upload("smoke-scale", content + line(10000), status=413)
        self.upload("smoke-scale", b" " * (2 * 1024 * 1024 + 1), status=413)
        query = {"from": "2024-01-01T00:00:00Z", "to": "2025-01-01T00:00:00Z"}
        equal(self.get("/meters/smoke-scale/summary", query)["observedSlots"], 0)
        equal(self.upload("smoke-scale", content)["inserted"], 10000)
        report = self.get("/meters/smoke-scale/series", dict(query, bucket="DAY"))
        equal(sum(item["observedSlots"] for item in report["items"]), 10000)
        self.rejection(API + "/meters/smoke-scale/summary?" + urlencode(dict(query, to="2025-01-01T00:15:00Z")), 422)
        print("Upload boundaries, atomic rejection and the 366-day query passed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=["prepare", "verify", "unavailable"])
    parser.add_argument("url")
    arguments = parser.parse_args()
    smoke = Smoke(arguments.url)
    if arguments.phase == "prepare":
        smoke.prepare()
    elif arguments.phase == "verify":
        smoke.verify()
    else:
        smoke.fetch("/health/ready", status=503)
