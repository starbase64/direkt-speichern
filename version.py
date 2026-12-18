from pathlib import Path
import sys
version=sys.argv[1]
for folder in ['smali_classes3','smali_classes4']:
 hits=0
 for p in Path(folder).rglob('*.smali'):
  s=p.read_text()
  if 'Mobile Phone Proxy 1.3' in s:
   hits+=s.count('Mobile Phone Proxy 1.3')
   p.write_text(s.replace('Mobile Phone Proxy 1.3','Mobile Phone Proxy '+version))
 assert hits==1,folder
