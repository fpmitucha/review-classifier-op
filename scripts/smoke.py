from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import argparse
import json
import math
import platform
import socket
import subprocess
import sys
import tempfile
import time
import urllib.request
import uuid

parser = argparse.ArgumentParser(description='Изолированный запуск сервиса и HTTP-проверка')
parser.add_argument('--load', action='store_true', help='600 запросов за 60 секунд, 10 запросов/с')
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
(root / 'reports').mkdir(exist_ok=True)

def free_port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return sock.getsockname()[1]

def request(url, data=None):
    encoded = json.dumps(data, ensure_ascii=False).encode() if data is not None else None
    req = urllib.request.Request(url, encoded, {'Content-Type': 'application/json'})
    with urllib.request.urlopen(req, timeout=5) as response:
        return response.status, json.load(response)

def wait_ready(url, process):
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError('Process exited before becoming ready')
        try:
            request(url)
            return
        except OSError:
            time.sleep(0.1)
    raise RuntimeError('Startup timeout')

with tempfile.TemporaryDirectory(prefix='reviews-smoke-') as directory:
    temp = Path(directory)
    quality_port, api_port = free_port(), free_port()
    while quality_port == api_port:
        api_port = free_port()
    settings = dict(line.split('=', 1) for line in (root / 'config/application.properties').read_text().splitlines() if '=' in line)
    settings.update(SERVER_PORT=str(api_port), MODEL_PATH=str(root / 'config/demo-model.tsv'),
                    AUDIT_PATH=str(temp / 'audit.jsonl'), QUALITY_URL=f'http://127.0.0.1:{quality_port}/events')
    config = temp / 'application.properties'
    config.write_text('\n'.join(f'{key}={value}' for key, value in settings.items()))
    processes = []
    with (temp / 'service.log').open('wb') as log:
        try:
            stub = subprocess.Popen([sys.executable, 'scripts/quality_stub.py', '--port', str(quality_port)], cwd=root, stdout=log, stderr=log)
            processes.append(stub)
            wait_ready(f'http://127.0.0.1:{quality_port}/events', stub)
            service = subprocess.Popen(['sh', 'scripts/run.sh', str(config)], cwd=root, stdout=log, stderr=log)
            processes.append(service)
            endpoint = f'http://127.0.0.1:{api_port}'
            wait_ready(endpoint + '/health', service)
            sample = {'reviewId': str(uuid.uuid4()), 'text': 'Товар ужасный, сломался через день!', 'rating': 1}
            status, result = request(endpoint + '/reviews/classify', sample)
            assert status == 200 and result['critical'] and result['score'] == -6
            _, delivered = request(f'http://127.0.0.1:{quality_port}/events')
            assert len(delivered) == 1 and delivered[0]['reviewId'] == sample['reviewId']
            (root / 'reports/http-example.json').write_text(json.dumps({'request': sample, 'status': status, 'response': result}, ensure_ascii=False, indent=2))
            report = {'timestamp': datetime.now(timezone.utc).isoformat(), 'os': platform.system(),
                      'architecture': platform.machine(), 'smoke': 'passed', 'critical_event_delivered': True}
            if args.load:
                def one(index):
                    started = time.perf_counter()
                    code, response = request(endpoint + '/reviews/classify',
                        {'reviewId': str(uuid.uuid4()), 'text': 'Отличный товар, спасибо!', 'rating': 5})
                    assert code == 200 and response['sentiment'] == 'positive'
                    return (time.perf_counter() - started) * 1000
                futures = []
                start = time.monotonic()
                with ThreadPoolExecutor(max_workers=8) as pool:
                    for index in range(600):
                        delay = start + index / 10 - time.monotonic()
                        if delay > 0:
                            time.sleep(delay)
                        futures.append(pool.submit(one, index))
                    times = sorted(future.result() for future in futures)
                report['load'] = {'requests': len(times), 'target_rps': 10, 'concurrency_limit': 8,
                                  'elapsed_s': round(time.monotonic() - start, 3), 'errors': 0,
                                  'p50_ms': round(times[math.ceil(len(times) * .50) - 1], 3),
                                  'p95_ms': round(times[math.ceil(len(times) * .95) - 1], 3),
                                  'max_ms': round(max(times), 3), 'rating': 5,
                                  'text': 'Отличный товар, спасибо!'}
                assert len((temp / 'audit.jsonl').read_text().splitlines()) == 601
                assert report['load']['p95_ms'] <= 500
            assert sample['text'] not in (temp / 'audit.jsonl').read_text()
            report['audit_excludes_text'] = True
            (root / 'reports/smoke-load.json').write_text(json.dumps(report, ensure_ascii=False, indent=2))
            print(json.dumps(report, ensure_ascii=False, indent=2))
        finally:
            for process in reversed(processes):
                process.terminate()
                try:
                    process.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()
