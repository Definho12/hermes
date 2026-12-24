# A file server that understands "Range" (jump to the middle of a file), like real video sites.
import os, re, sys, http.server

class H(http.server.SimpleHTTPRequestHandler):
    def send_head(self):
        path = self.translate_path(self.path)
        if os.path.isdir(path) or not os.path.exists(path):
            return super().send_head()
        size = os.path.getsize(path)
        m = re.match(r"bytes=(\d*)-(\d*)", self.headers.get("Range", ""))
        f = open(path, "rb")
        if not m:
            self.send_response(200)
            self.send_header("Content-Type", self.guess_type(path)); self.send_header("Content-Length", str(size))
            self.send_header("Accept-Ranges", "bytes"); self.end_headers()
            self._left = size
            return f
        a = int(m.group(1)) if m.group(1) else max(0, size - int(m.group(2)))
        b = int(m.group(2)) if m.group(1) and m.group(2) else size - 1
        b = min(b, size - 1)
        self.send_response(206)
        self.send_header("Content-Type", self.guess_type(path)); self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Range", f"bytes {a}-{b}/{size}"); self.send_header("Content-Length", str(b - a + 1))
        self.end_headers()
        f.seek(a); self._left = b - a + 1
        return f

    def copyfile(self, src, dst):
        left = getattr(self, "_left", None)
        while left is None or left > 0:
            chunk = src.read(65536 if left is None else min(65536, left))
            if not chunk: break
            try: dst.write(chunk)
            except (BrokenPipeError, ConnectionResetError): break
            if left is not None: left -= len(chunk)

os.chdir(sys.argv[1])
http.server.ThreadingHTTPServer(("0.0.0.0" if len(sys.argv) > 3 else "127.0.0.1", int(sys.argv[2])), H).serve_forever()
