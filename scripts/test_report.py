from datetime import datetime, timezone
from pathlib import Path
import json
import platform
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
suites = ET.Element('testsuites')
totals = dict(tests=0, failures=0, errors=0, skipped=0)
for path in sorted((root / 'target/test-reports').glob('TEST-*.xml')):
    source = ET.parse(path).getroot()
    if int(source.get('tests', '0')) == 0:
        continue
    suite = ET.SubElement(suites, 'testsuite', {
        key: value for key, value in source.attrib.items()
        if key in {'name', 'tests', 'failures', 'errors', 'skipped', 'time', 'timestamp'}
    })
    for key in totals:
        totals[key] += int(source.get(key, '0'))
    for case in source.findall('testcase'):
        cleaned = ET.SubElement(suite, 'testcase', dict(case.attrib))
        for result in case:
            if result.tag in {'failure', 'error', 'skipped'}:
                cleaned.append(result)
if totals['tests'] == 0:
    raise SystemExit('No executed tests in reports')
reports = root / 'reports'
reports.mkdir(exist_ok=True)
ET.indent(suites)
ET.ElementTree(suites).write(reports / 'junit.xml', encoding='utf-8', xml_declaration=True)
summary = {'timestamp': datetime.now(timezone.utc).isoformat(),
           'os': platform.system(), 'architecture': platform.machine(),
           'command': 'sh scripts/test.sh', 'compiler_flags': '-Xlint:all -Werror',
           **totals, 'passed': totals['tests'] - sum(totals[k] for k in ('failures', 'errors', 'skipped'))}
(reports / 'tests-summary.json').write_text(json.dumps(summary, indent=2) + '\n')
print(json.dumps(summary, indent=2))
