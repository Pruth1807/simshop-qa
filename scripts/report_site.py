#!/usr/bin/env python3
"""Builds the front page for the published test reports.

Usage: report_site.py SITE_DIR
SITE_DIR holds the reports. Job results come from the RESULTS variable, which is the
`needs` object of the GitHub Actions job as JSON.
"""
import html
import json
import os
import sys
from datetime import datetime, timezone
from pathlib import Path

REPORTS = [
    ("java", "API, database and Selenium", "Cucumber report of the browser journeys", "java-report/cucumber.html"),
    ("playwright", "Playwright", "Network faults, accessibility, mobile, Firefox and WebKit", "playwright-report/index.html"),
    ("load", "Load test", "20 customers shopping at once, measured with JMeter", "load-report/checkout/index.html"),
    ("app", "App's own tests", "Run on every push. No separate report", None),
]

site = Path(sys.argv[1])
results = json.loads(os.environ.get("RESULTS", "{}"))
repo = os.environ.get("GITHUB_REPOSITORY", "")
commit = os.environ.get("GITHUB_SHA", "")[:7]
run_url = f"https://github.com/{repo}/actions/runs/{os.environ.get('GITHUB_RUN_ID', '')}"

rows = []
for job, title, about, page in REPORTS:
    result = results.get(job, {}).get("result", "unknown")
    label = {"success": "Passed", "failure": "Failed"}.get(result, "Did not finish")
    # A job that broke early may have no report, so only link to pages that exist.
    link = f'<a href="{page}">Open report</a>' if page and (site / page).is_file() else ""
    rows.append(f'<li><div><h2>{html.escape(title)}</h2><p>{html.escape(about)}</p>{link}</div>'
                f'<strong class="{"good" if result == "success" else "bad"}">{label}</strong></li>')

site.joinpath("index.html").write_text(f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>SimShop test reports</title>
<style>
body {{ font: 16px/1.5 system-ui, sans-serif; color: #17212b; background: #f3f6f8; margin: 0; }}
main {{ max-width: 44rem; margin: 0 auto; padding: 2rem 1rem; }}
h1 {{ margin: 0; }} h2 {{ font-size: 1.1rem; margin: 0; }} p {{ margin: .25rem 0; color: #55626f; }}
ul {{ list-style: none; padding: 0; }}
li {{ display: flex; justify-content: space-between; gap: 1rem; background: #fff; border: 1px solid #d5dce2; border-radius: .5rem; padding: 1rem; margin-bottom: .75rem; }}
a {{ color: #00625a; }} .good {{ color: #00625a; }} .bad {{ color: #a32018; }}
strong {{ white-space: nowrap; }}
</style>
</head>
<body><main>
<h1>SimShop test reports</h1>
<p>Commit {html.escape(commit)}, {datetime.now(timezone.utc):%d %B %Y, %H:%M} UTC.
<a href="{html.escape(run_url)}">See the full run</a> or <a href="https://github.com/{html.escape(repo)}">the code</a>.</p>
<ul>
{chr(10).join(rows)}
</ul>
</main></body>
</html>
""", encoding="utf-8")
