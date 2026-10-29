"""Test-only response-loss boundary. Forwards actual UI requests; never manufactures business success."""
import http.server,json,socket,urllib.request,urllib.error
from pathlib import Path
owned=Path('/tmp/loopbase-wp71-native-20261029')
class Proxy(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def do_GET(self):self.forward()
    def do_POST(self):self.forward()
    def do_PUT(self):self.forward()
    def forward(self):
        data=self.rfile.read(int(self.headers.get('Content-Length','0'))) if self.command in {'POST','PUT'} else None
        headers={k:v for k,v in self.headers.items() if k.lower() not in {'host','connection','content-length'}}
        req=urllib.request.Request('http://127.0.0.1:18971'+self.path,data=data,headers=headers,method=self.command)
        try:response=urllib.request.urlopen(req,timeout=30)
        except urllib.error.HTTPError as error:response=error
        content=response.read();flag=owned/'drop-next-response'
        if self.command in {'POST','PUT'}:
            body=json.loads(data)
            with (owned/'requests.jsonl').open('a') as log:log.write(json.dumps({'path':self.path,'operationId':body.get('operationId'),'status':response.code})+'\n')
        if self.command in {'POST','PUT'} and 200<=response.code<300 and flag.exists() and flag.read_text().strip()==self.path:
            flag.unlink()
            body=json.loads(data)
            (owned/'dropped-response.json').write_text(json.dumps({'path':self.path,'operationId':body.get('operationId'),'upstreamStatus':response.code}))
            self.connection.shutdown(socket.SHUT_RDWR);self.connection.close();return
        self.send_response(response.code)
        for k,v in response.headers.items():
            if k.lower() not in {'transfer-encoding','connection','content-length'}:self.send_header(k,v)
        self.send_header('Content-Length',str(len(content)));self.end_headers();self.wfile.write(content)
http.server.ThreadingHTTPServer(('0.0.0.0',18972),Proxy).serve_forever()
