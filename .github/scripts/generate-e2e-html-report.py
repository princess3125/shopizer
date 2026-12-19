#!/usr/bin/env python3
"""Generate a self-contained Playwright Java E2E HTML Report from Surefire XML + screenshots/traces."""
import glob
import html
import os
import xml.etree.ElementTree as ET
from datetime import datetime, timezone

SUREFIRE_DIR = os.environ.get("E2E_SUREFIRE_DIR", "e2e-tests/target/surefire-reports")
ARTIFACTS_DIR = os.environ.get("E2E_ARTIFACTS_DIR", "e2e-tests/target/e2e-artifacts")
OUTPUT_HTML = os.path.join(ARTIFACTS_DIR, "playwright-report.html")

os.makedirs(ARTIFACTS_DIR, exist_ok=True)

cases = []
totals = {"tests": 0, "passed": 0, "failures": 0, "errors": 0, "skipped": 0, "time": 0.0}

for xml_path in sorted(glob.glob(os.path.join(SUREFIRE_DIR, "TEST-*.xml"))):
    try:
        root = ET.parse(xml_path).getroot()
    except Exception:
        continue
    totals["tests"] += int(root.attrib.get("tests", 0))
    totals["failures"] += int(root.attrib.get("failures", 0))
    totals["errors"] += int(root.attrib.get("errors", 0))
    totals["skipped"] += int(root.attrib.get("skipped", 0))
    totals["time"] += float(root.attrib.get("time", 0.0))

    for tc in root.findall("testcase"):
        cls = tc.attrib.get("classname", "").split(".")[-1]
        name = tc.attrib.get("name", "")
        dur = tc.attrib.get("time", "0")
        status = "PASS"
        detail = ""
        if tc.find("failure") is not None:
            status = "FAIL"
            detail = tc.find("failure").attrib.get("message", "") or (tc.find("failure").text or "")
        elif tc.find("error") is not None:
            status = "ERROR"
            detail = tc.find("error").attrib.get("message", "") or (tc.find("error").text or "")
        elif tc.find("skipped") is not None:
            status = "SKIPPED"
            detail = tc.find("skipped").attrib.get("message", "")
        cases.append((cls, name, dur, status, detail[:300]))

totals["passed"] = totals["tests"] - totals["failures"] - totals["errors"] - totals["skipped"]

screenshots = sorted(glob.glob(os.path.join(ARTIFACTS_DIR, "screenshots", "*.png")))
traces = sorted(glob.glob(os.path.join(ARTIFACTS_DIR, "traces", "*.zip")))

rows_html = []
for cls, name, dur, status, detail in cases:
    badge_color = {"PASS": "#16a34a", "FAIL": "#dc2626", "ERROR": "#dc2626", "SKIPPED": "#d97706"}.get(status, "#475569")
    rows_html.append(
        f"<tr><td><code>{html.escape(cls)}</code></td>"
        f"<td>{html.escape(name)}</td>"
        f"<td>{html.escape(dur)}s</td>"
        f"<td><span style='background:{badge_color};color:#fff;padding:2px 8px;border-radius:4px;font-weight:600'>{status}</span></td>"
        f"<td><small>{html.escape(detail)}</small></td></tr>"
    )

shots_html = []
for s in screenshots:
    rel = os.path.relpath(s, ARTIFACTS_DIR).replace("\\", "/")
    fname = os.path.basename(s)
    shots_html.append(
        f"<div class='card'><h4>{html.escape(fname)}</h4>"
        f"<a href='{html.escape(rel)}' target='_blank'><img src='{html.escape(rel)}' alt='{html.escape(fname)}'/></a></div>"
    )

traces_html = "".join(
    f"<li><a href='{html.escape(os.path.relpath(t, ARTIFACTS_DIR).replace(chr(92), '/'))}'>{html.escape(os.path.basename(t))}</a></li>"
    for t in traces
) or "<li>No failure traces recorded (all executed tests passed).</li>"

generated_at = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")

doc = f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8"/>
  <title>Shopizer Playwright Java E2E Test Report</title>
  <style>
    body {{ font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; margin: 24px; color: #1e293b; background: #f8fafc; }}
    h1, h2 {{ color: #0f172a; }}
    .kpi {{ display: flex; gap: 16px; margin: 16px 0 24px; flex-wrap: wrap; }}
    .kpi div {{ background: #fff; border: 1px solid #e2e8f0; border-radius: 8px; padding: 12px 20px; min-width: 110px; }}
    .kpi .num {{ font-size: 24px; font-weight: 700; display: block; }}
    table {{ width: 100%; border-collapse: collapse; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 2px rgba(0,0,0,.05); }}
    th, td {{ padding: 10px 12px; border-bottom: 1px solid #e2e8f0; text-align: left; }}
    th {{ background: #f1f5f9; font-weight: 600; }}
    .grid {{ display: grid; grid-template-columns: repeat(auto-fill, minmax(360px, 1fr)); gap: 16px; margin-top: 12px; }}
    .card {{ background: #fff; border: 1px solid #e2e8f0; border-radius: 8px; padding: 12px; }}
    .card img {{ width: 100%; border: 1px solid #cbd5e1; border-radius: 4px; }}
  </style>
</head>
<body>
  <h1>Playwright Java E2E Test Report — Shopizer</h1>
  <p>Generated: {generated_at}</p>
  <div class="kpi">
    <div><span class="num">{totals['tests']}</span>Total</div>
    <div><span class="num" style="color:#16a34a">{totals['passed']}</span>Passed</div>
    <div><span class="num" style="color:#dc2626">{totals['failures'] + totals['errors']}</span>Failed/Errors</div>
    <div><span class="num" style="color:#d97706">{totals['skipped']}</span>Skipped</div>
    <div><span class="num">{totals['time']:.1f}s</span>Duration</div>
  </div>
  <h2>Test Cases</h2>
  <table>
    <thead><tr><th>Class</th><th>Test Method</th><th>Time</th><th>Status</th><th>Details</th></tr></thead>
    <tbody>{''.join(rows_html) if rows_html else '<tr><td colspan="5">No test cases found.</td></tr>'}</tbody>
  </table>
  <h2>Evidence Screenshots ({len(screenshots)})</h2>
  <div class="grid">{''.join(shots_html) if shots_html else '<p>No screenshots captured.</p>'}</div>
  <h2>Playwright Traces ({len(traces)})</h2>
  <ul>{traces_html}</ul>
</body>
</html>
"""

with open(OUTPUT_HTML, "w", encoding="utf-8") as f:
    f.write(doc)

print(f"Generated Playwright HTML report: {OUTPUT_HTML} (tests={totals['tests']}, passed={totals['passed']}, screenshots={len(screenshots)})")
