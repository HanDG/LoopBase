"""One approved subpath, preserving the existing domain and all other locations."""
import re
BLOCK='''
  # BEGIN LoopBase isolated route
  location = /loopbase { return 308 /loopbase/; }
  location = /loopbase/ { return 302 /loopbase/login.html; }
  location ^~ /loopbase/ {
    proxy_pass http://172.17.0.1:18090/;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Prefix /loopbase;
  }
  # END LoopBase isolated route
'''
def route(text):
    if len(re.findall(r'(?m)^\s*server\s*\{',text))!=1 or not re.search(r'server_name\s+techspacex\.tech\s*;',text):
        raise ValueError('Expected the single approved domain server')
    if '# BEGIN LoopBase isolated route' in text:
        if text.count(BLOCK)!=1:raise ValueError('Existing LoopBase route differs')
        return text
    if '/loopbase' in text:raise ValueError('Existing route must be reconciled, not overwritten')
    pos=text.rfind('\n}')
    if pos<0 or text[pos:].strip()!='}':raise ValueError('Unexpected server boundary')
    return text[:pos]+BLOCK+text[pos:]
