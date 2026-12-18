from pathlib import Path
import re
root=Path(__file__).parent/'decoded'
def method(path, signature, body):
 s=path.read_text(); pattern=r'\.method '+re.escape(signature)+r'\n.*?\.end method'; s,n=re.subn(pattern,lambda _:'.method '+signature+'\n'+body+'\n.end method',s,count=1,flags=re.S);assert n==1,signature;path.write_text(s)
p=root/'smali_classes3/com/stepanic/mobilephoneproxy'
method(p/'HttpProxyHandler.smali','private final openUpstream(Ljava/lang/String;I)Ljava/net/Socket;', '''    .locals 2
    :try_start
    invoke-static {p1, p2}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->open(Ljava/lang/String;I)Ljava/net/Socket;
    move-result-object v0
    :try_end
    .catch Ljava/lang/Exception; {:try_start .. :try_end} :failed
    return-object v0
    :failed
    move-exception v0
    invoke-static {p1, p2, v0}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->failure(Ljava/lang/String;ILjava/lang/Throwable;)V
    const/4 v0, 0x0
    return-object v0''')
s=(p/'ProxyService.smali').read_text()
a=s.index('    .line 166\n',s.index('.method private final registerCellularCallback'))
b=s.index('.end method',a)
s=s[:a]+'    return-void\n'+s[b:]
needle='    invoke-virtual {v2, v0, v5}, Landroid/net/ConnectivityManager;->requestNetwork(Landroid/net/NetworkRequest;Landroid/net/ConnectivityManager$NetworkCallback;)V'
assert s.count(needle)==1
s=s.replace(needle,'''    invoke-static {v2}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->initialize(Landroid/net/ConnectivityManager;)V
    :strict_request_start
'''+needle+'''
    :strict_request_end
    .catch Ljava/lang/Exception; {:strict_request_start .. :strict_request_end} :strict_request_failed
    goto :strict_request_done
    :strict_request_failed
    move-exception v6
    const-string v3, "Mobilfunk-Anforderung"
    const/4 v4, 0x0
    invoke-static {v3, v4, v6}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->failure(Ljava/lang/String;ILjava/lang/Throwable;)V
    :strict_request_done''')
# Always close tracked sockets and clear network on stop, also after a failed start.
needle='.method private final stopProxy()V\n    .locals '
assert needle in s
s=re.sub(r'(\.method private final stopProxy\(\)V\n    \.locals \d+\n)',r'\1\n    invoke-static {}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->stop()V\n',s,count=1)
# Remove the old early exit so failed starts also release callbacks and wake locks.
start=s.index('.method private final stopProxy()V')
a=s.index('    .line 130',start);b=s.index('    :cond_0',a)
s=s[:a]+s[b:]
s=s.replace('const-string v7, "Mobile Phone Proxy"','const-string v7, "Mobile Phone Proxy 1.3"')
s=s.replace(' — tunneling via cellular',' — nur Mobilfunk, kein Fallback')
(p/'ProxyService.smali').write_text(s)
f=p/'ProxyService$registerCellularCallback$cb$1.smali';s=f.read_text()
for methodname in ['onAvailable','onLost']:
 sig='.method public '+methodname+'(Landroid/net/Network;)V\n    .locals 2\n'
 assert sig in s
 call='available' if methodname=='onAvailable' else 'lost'
 s=s.replace(sig,sig+'\n    invoke-static {p1}, Lcom/stepanic/mobilephoneproxy/StrictCellular;->'+call+'(Landroid/net/Network;)V\n')
f.write_text(s)
# Give this build an unmistakable label in the existing UI, retaining Downloads export.
ui=root/'smali_classes4/com/stepanic/mobilephoneproxy/ui'
for f in ui.rglob('*.smali'):
 s=f.read_text();s=s.replace('"Running"','"Listener aktiv"')
 s=s.replace('"Mobile Phone Proxy"','"Mobile Phone Proxy 1.3 · Nur Mobilfunk"')
 f.write_text(s)
assert 'using default route' not in (p/'HttpProxyHandler.smali').read_text()
print('Patched strict handler, requested-network lifecycle and UI title; no default route fallback.')
