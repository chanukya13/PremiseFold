#!/usr/bin/env bash
# Explicit, billable opt-in. The only client destination is the local PremiseFold server.
set -euo pipefail
if [[ "${RUN_GEMINI_SMOKE:-}" != true || "${GEMINI_ENABLED:-}" != true || -z "${GEMINI_API_KEY:-}" ]]; then
  echo 'Skipped. Configure the backend key, enable Gemini and explicitly set RUN_GEMINI_SMOKE=true.'
  exit 2
fi
cd "$(dirname "$0")/.."
unset GEMINI_API_KEY GOOGLE_API_KEY DB_PASSWORD
python3 - <<'PY'
import json, os, pathlib, time, urllib.request, urllib.error, uuid

base = 'http://127.0.0.1:%d/api/v1/validation/' % int(os.getenv('PORT', '8080'))
sample = pathlib.Path('src/test/resources/mediqueue.json').read_bytes()
schema = json.loads(pathlib.Path('src/main/resources/prompts/startup-analysis-schema-v2.json').read_text())

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None

client = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect)

def check(ok, message):
    if not ok:
        raise SystemExit(message)

def send(path, expected, body=None):
    req = urllib.request.Request(base + path, data=body, headers={'Content-Type': 'application/json'})
    try:
        with client.open(req, timeout=105) as res:
            check(res.status == expected, 'Unexpected status %d' % res.status)
            return json.load(res)
    except urllib.error.HTTPError as error:
        raise SystemExit('HTTP %d on %s. Check the private server and debugging guide.' % (error.code, path))
    except (OSError, ValueError):
        raise SystemExit('Cannot read the local service response. Check the port and history before retrying.')

evaluation = send('evaluate', 200, sample)
key = str(uuid.UUID(evaluation['id']))
print('Saved fictional evaluation', key, flush=True)
check(evaluation['score'] == 75, 'Unexpected score')
path = key + '/ai-analysis'
start = time.monotonic()
created = send(path, 201, b'')
elapsed = time.monotonic() - start
check(created['status'] == 'COMPLETED' and created['evaluationId'] == key, 'Analysis incomplete')
report = created['report']
check(set(report) == set(schema['required']), 'Unexpected report sections')
check(len(report['scoringCritique']) == 8, 'Missing critiques')
check({x['factor']: x['founderRating'] for x in report['scoringCritique']} ==
      {x['key']: x['rating'] for x in evaluation['breakdown']}, 'Ratings changed')
check(send(path, 200) == created, 'Saved report differs')
check(send(key, 200) == evaluation, 'Saved evaluation changed')
print('Verified new report and GET, unchanged score 75/100, elapsed %.2fs' % elapsed)
print({k: created.get(k) for k in ('modelName', 'inputTokens', 'outputTokens', 'thinkingTokens')})
print('View the private report at', base + path)
PY
