#!/usr/bin/env python3
"""Aggregate Surefire XML results across all 4 testing tiers and publish one unified GitHub Step Summary."""
import glob
import os
import xml.etree.ElementTree as ET

SUMMARY_FILE = os.environ.get("GITHUB_STEP_SUMMARY", "")
ARTIFACTS_ROOT = os.environ.get("ARTIFACTS_ROOT", "all-reports")

TIERS = [
    ("Tier 1 – Unit Tests", os.path.join(ARTIFACTS_ROOT, "tier1-unit-surefire-reports"), os.environ.get("UNIT_RESULT", "unknown")),
    ("Tier 2 – Integration Tests", os.path.join(ARTIFACTS_ROOT, "tier2-integration-surefire-reports"), os.environ.get("INTEGRATION_RESULT", "unknown")),
    ("Tier 3 – API Tests", os.path.join(ARTIFACTS_ROOT, "tier3-api-surefire-reports"), os.environ.get("API_RESULT", "unknown")),
    ("Tier 4 – E2E Tests (Playwright Java)", os.path.join(ARTIFACTS_ROOT, "tier4-e2e-reports-and-artifacts"), os.environ.get("E2E_RESULT", "unknown")),
]

CD_RESULT = os.environ.get("CD_RESULT", "skipped")


def parse_dir(root_dir):
    stats = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "time": 0.0, "files": 0}
    if not os.path.isdir(root_dir):
        return stats
    for xml_path in glob.glob(os.path.join(root_dir, "**", "TEST-*.xml"), recursive=True):
        try:
            root = ET.parse(xml_path).getroot()
            stats["tests"] += int(root.attrib.get("tests", 0))
            stats["failures"] += int(root.attrib.get("failures", 0))
            stats["errors"] += int(root.attrib.get("errors", 0))
            stats["skipped"] += int(root.attrib.get("skipped", 0))
            stats["time"] += float(root.attrib.get("time", 0.0))
            stats["files"] += 1
        except Exception:
            continue
    return stats


def badge(status):
    s = (status or "").lower()
    if s == "success":
        return "✅ PASS"
    if s == "failure":
        return "❌ FAIL"
    if s == "skipped":
        return "⏭️ SKIPPED"
    if s == "cancelled":
        return "🚫 CANCELLED"
    return f"⚠️ {status}"


lines = [
    "# 🎯 Multi-Tier Testing & CI/CD Unified Dashboard",
    "",
    "| Testing Tier | Total | Passed | Failed | Errors | Skipped | Duration | Job Status |",
    "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |",
]

grand = {"tests": 0, "passed": 0, "failures": 0, "errors": 0, "skipped": 0, "time": 0.0}

for label, path, job_status in TIERS:
    st = parse_dir(path)
    passed = max(0, st["tests"] - st["failures"] - st["errors"] - st["skipped"])
    grand["tests"] += st["tests"]
    grand["passed"] += passed
    grand["failures"] += st["failures"]
    grand["errors"] += st["errors"]
    grand["skipped"] += st["skipped"]
    grand["time"] += st["time"]
    lines.append(
        f"| **{label}** | {st['tests']} | {passed} | {st['failures']} | {st['errors']} | {st['skipped']} | {st['time']:.1f}s | {badge(job_status)} |"
    )

lines.append(
    f"| **TỔNG CỘNG (4 TẦNG)** | **{grand['tests']}** | **{grand['passed']}** | **{grand['failures']}** | **{grand['errors']}** | **{grand['skipped']}** | **{grand['time']:.1f}s** | — |"
)
lines.extend([
    "",
    f"- **Tier 5 – CD Delivery (Docker + Trivy + Smoke Test + GHCR):** {badge(CD_RESULT)}",
    "",
    "### 📦 Uploaded Evidence Artifacts",
    "- `tier1-unit-surefire-reports` — Surefire XML/TXT (Unit Tests)",
    "- `tier1-jacoco-coverage-reports` — JaCoCo HTML & CSV Coverage Reports",
    "- `tier1-spotbugs-reports` — SpotBugs Static Analysis XML",
    "- `tier2-integration-surefire-reports` — Surefire XML/TXT (Integration Tests)",
    "- `tier3-api-surefire-reports` — Surefire XML/TXT + `api-full-sweep.csv`",
    "- `tier4-e2e-reports-and-artifacts` — Surefire XML/TXT + `playwright-report.html` + Screenshots + Traces",
    "- `security-trivy-fs-report` & `security-trivy-image-report` — Trivy Security Scan Reports",
])

output = "\n".join(lines) + "\n"
print(output)
if SUMMARY_FILE:
    with open(SUMMARY_FILE, "a", encoding="utf-8") as f:
        f.write(output)
