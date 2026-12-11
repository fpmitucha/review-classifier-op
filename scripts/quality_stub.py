from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import argparse
import json
import threading
import uuid

parser = argparse.ArgumentParser(description='Локальный имитатор службы качества, данные хранятся в памяти')
parser.add_argument('--port', type=int, default=8091)
args = parser.parse_args()
events = {}
lock = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != '/events':
            self.send_error(404)
            return
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if not 0 < length <= 8192:
                raise ValueError('Invalid length')
            event = json.loads(self.rfile.read(length))
            key = str(uuid.UUID(self.headers.get('Idempotency-Key', '')))
            if key != event['reviewId'] or event.get('critical') is not True or 'text' in event:
                raise ValueError('Invalid event')
        except (ValueError, KeyError, TypeError):
            self.send_error(400)
            return
        with lock:
            events.setdefault(key, event)
        self.send_response(204)
        self.end_headers()

    def do_GET(self):
        if self.path != '/events':
            self.send_error(404)
            return
        with lock:
            body = json.dumps(list(events.values())).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, format, *args):
        pass

print(f'Quality stub: http://127.0.0.1:{args.port}/events', flush=True)
ThreadingHTTPServer(('127.0.0.1', args.port), Handler).serve_forever()
