#!/usr/bin/env python3
"""Surface Gradle JUnit failures in the Actions summary and check annotations."""
import html
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

results = Path("app/build/test-results/testDebugUnitTest")
failures: list[str] = []
for report in sorted(results.glob("TEST-*.xml")):
    try:
        root = ET.parse(report).getroot()
    except ET.ParseError:
        continue
    for case in root.iter("testcase"):
        issue = next((child for child in case if child.tag in {"failure", "error"}), None)
        if issue is None:
            continue
        detail = " ".join((issue.attrib.get("message", ""), issue.text or "")).strip()
        failures.append(f"{case.attrib.get('classname', report.stem)}#{case.attrib.get('name', 'unknown')}: {detail}")
if not failures:
    raise SystemExit(0)
summary = Path(sys.argv[1])
with summary.open("a", encoding="utf-8") as output:
    output.write("\n### Failed JVM test cases\n")
    for failure in failures:
        output.write("- " + html.escape(failure) + "\n")
message = "; ".join(failures)[:3500]
for source, replacement in (("%", "%25"), ("\r", "%0D"), ("\n", "%0A"), (":", "%3A")):
    message = message.replace(source, replacement)
print(f"::error title=JVM unit test failures::{message}")
