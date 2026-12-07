import sys, json
from http.server import HTTPServer, BaseHTTPRequestHandler

class MockHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        pass
    def do_GET(self):
        srv = f"srv-{self.server.server_port}"
        payload = {"server": srv, "path": self.path, "status": "HEALTHY"}
        body = json.dumps(payload).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("X-Backend-Server", srv)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)
    def do_POST(self):
        self.do_GET()

port = int(sys.argv[1])
server = HTTPServer(("127.0.0.1", port), MockHandler)
server.serve_forever()
