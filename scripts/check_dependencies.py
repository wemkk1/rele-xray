"""Check resolved Android runtime dependencies and Cargo.lock against OSV."""

import json
import re
import sys
import tomllib
import urllib.request
from pathlib import Path

root = Path(__file__).resolve().parents[1]
cargo = tomllib.loads((root / "rust-core/Cargo.lock").read_text(encoding="utf-8"))
packages = {
    ("crates.io", item["name"], item["version"])
    for item in cargo["package"]
    if item.get("source", "").startswith("registry+")
}
gradle = sys.stdin.buffer.read().decode("utf-8", errors="replace")
if "FAILED" in gradle:
    raise SystemExit("Gradle reported unresolved runtime dependencies")
maven = set()
for line in gradle.splitlines():
    match = re.search(r"(?:\+---|\\---) ([^:\s]+):([^:\s]+):([^\s]+)(?: -> ([^\s]+))?", line)
    if match:
        group, artifact, requested, resolved = match.groups()
        version = resolved or requested
        if re.fullmatch(r"[0-9][A-Za-z0-9._+\-]*", version):
            maven.add(("Maven", f"{group}:{artifact}", version))
if not maven:
    raise SystemExit("No resolved Maven runtime dependencies found")
packages = sorted(packages | maven)
print(f"Checking {len(packages)} package versions ({len(maven)} Maven)", flush=True)

findings = 0
for offset in range(0, len(packages), 100):
    batch = packages[offset:offset + 100]
    request = urllib.request.Request(
        "https://api.osv.dev/v1/querybatch",
        data=json.dumps({"queries": [
            {"package": {"ecosystem": ecosystem, "name": name}, "version": version}
            for ecosystem, name, version in batch
        ]}).encode(),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(request, timeout=40) as response:
        results = json.load(response)["results"]
    if len(results) != len(batch):
        raise SystemExit("Incomplete advisory results")
    for (ecosystem, name, version), result in zip(batch, results):
        for vulnerability in result.get("vulns", []):
            findings += 1
            print(f"{ecosystem} {name} {version}: {vulnerability['id']}")
        if result.get("next_page_token"):
            raise SystemExit("Advisory response requires pagination")
print(f"Advisories matched: {findings}", flush=True)
sys.exit(bool(findings))
