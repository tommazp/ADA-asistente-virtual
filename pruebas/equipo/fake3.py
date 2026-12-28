# Todos los servicios de mentira para el emulador. El archivo "modo" dice qué falla: por ejemplo "gemini=429 groq=500"
import http.server,json,time,math,struct,re,uuid,urllib.parse,os,sys
D=os.environ.get('DIR_B',os.path.dirname(os.path.abspath(__file__))+'/'); rows={'mensajes':{},'resumenes':{},'memoria':{},'vinculo':{},'dispositivos':{},'ordenes':{},'avisos_duet':{},'para_duet':{},'ada_dueno':{}}; U='00000000-0000-0000-0000-00000000000a'
def modo():
    try: return dict(x.split('=') for x in open(D+'modo').read().split())
    except Exception: return {}
class H(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def out(s,code,o,h={}):
        b=o if isinstance(o,bytes) else (json.dumps(o).encode() if o is not None else b''); s.send_response(code)
        for k,v in h.items(): s.send_header(k,v)
        s.send_header('content-length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_GET(s): s.go('GET')
    def do_POST(s): s.go('POST')
    def do_DELETE(s): s.go('DELETE')
    def go(s,m):
        raw=s.rfile.read(int(s.headers.get('content-length') or 0))
        if not raw and 'chunked' in (s.headers.get('transfer-encoding') or ''):
            while (n:=int(s.rfile.readline(),16)): raw+=s.rfile.read(n); s.rfile.readline()
        p=s.path
        if '/clima/' in p: return s.out(200,{'results':[{'name':'Rosario','admin1':'Santa Fe','latitude':-32.9,'longitude':-60.6}],'current':{'temperature_2m':21.6,'weather_code':2},'daily':{'temperature_2m_max':[27.2,19.0],'temperature_2m_min':[14.1,11.0],'precipitation_probability_max':[10,80],'weather_code':[2,61],'sunrise':['2026-01-01T05:40'],'sunset':['2026-01-01T20:10']},'hourly':{'temperature_2m':[round(20+6*math.sin((i-9)*math.pi/12),1) for i in range(48)],'weather_code':[(0,2,3,61)[i//6%4] for i in range(48)]}})
        if 'text-to-speech' in p: t=json.loads(raw); print('VOZ',t['text'],flush=True); n=int(24000*max(.8,len(t['text'])*.06)); return s.out(200,b''.join(struct.pack('<h',int(9000*math.sin(i*.05))) for i in range(n)))
        if p.startswith('/supabase'): return s.supa(m,p[9:],raw)
        if p.startswith('/tavily'): print('TAVILY',raw.decode(),flush=True); return s.out(200,{'images':[{'url':'http://127.0.0.1:%s/foto/%d.png'%(os.environ.get('PUERTO',8099),i),'description':d} for i,d in enumerate(('Glaciar de frente','Pasarelas del glaciar','Lago con témpanos'))],'results':[{'title':'Nota de prueba','url':'https://example.com/n','content':'Boca ganó 2 a 1.'}]})
        if p.startswith('/audd'): print('AUDD',len(raw),flush=True); return s.out(200,{'status':'error','error':{'error_code':901}} if modo().get('audd') else {'status':'success','result':{'artist':'Soda Stereo','title':'De Musica Ligera (Remasterizado)'}})
        if p.startswith('/deezer'):
            import urllib.parse as U,unicodedata as N
            f=lambda x:''.join(c for c in N.normalize('NFD',x.lower()) if not N.combining(c)); q=f(U.unquote_plus(p)).split('q=')[1].replace('artist:','').replace('track:','').replace('"','').split()
            o=[('De Música Ligera','Soda Stereo',640),('De Música Ligera','Coldplay',340),('De Música Ligera','Andrés Calamaro',210),('Persiana Americana','Soda Stereo',600),('Trátame Suavemente','Soda Stereo',500),('Nada Personal','Soda Stereo',400)]
            return s.out(200,{'data':[{'title':a,'title_short':a,'rank':r*1000,'artist':{'name':b},'album':{'title':'Canción Animal','cover_medium':'http://127.0.0.1:%s/foto/%d.png'%(os.environ.get('PUERTO',8099),i%3)}} for i,(a,b,r) in enumerate(o) if all(w in f(a+' '+b) for w in q)]})
        if p.startswith('/letras'):
            import urllib.parse as U
            q=dict(U.parse_qsl(p.split('?')[1])); return s.out(200,[{'artistName':q['artist_name'],'plainLyrics':'ella durmio al calor de las masas y yo desperte queriendo sonarla'}] if 'igera' in q['track_name'] else [])
        if p.startswith('/foto/'): return s.out(200,open(D+'foto%s'%p[6:],'rb').read(),{'content-type':'image/png'})
        if p.startswith('/v1/voices') or p.startswith('/eleven'): return s.out(200,{'voices':[]})
        if p.endswith('/models'): return s.out(200,{'data':[]})
        who=p.split('/')[1]; b=json.loads(raw); ms=b['messages']; f=modo().get(who)
        print(who.upper(),b['model'],f or 'ok','IMAGENES=%d'%json.dumps(ms).count('data:image'),[x['role'] for x in ms][-8:],json.dumps(ms[-1].get('content'),ensure_ascii=False)[-220:],flush=True)
        if f=='corta': s.connection.close(); return
        if f: return s.out(int(f),{'error':{'message':'x'}},{'retry-after':'30'} if f=='429' else {})
        s.send_response(200); s.end_headers()
        def ev(d,fin=None): s.wfile.write(('data: '+json.dumps({'choices':[{'index':0,'delta':d,'finish_reason':fin}]})+'\n\n').encode()); s.wfile.flush()
        last=ms[-1]; txt=str(last.get('content'))
        if last['role']=='user' and 'volumen' in txt and 'ya ejecutada' not in txt.lower():
            ev({'tool_calls':[{'index':0,'id':'c'+str(len(ms)),'type':'function','function':{'name':'volumen','arguments':'{"porcentaje":30}'},'extra_content':{'google':{'thought_signature':'F'}}}]}); ev({},'tool_calls')
        elif last['role']=='user' and 'glaciar' in txt:
            ev({'tool_calls':[{'index':0,'id':'g'+str(len(ms)),'type':'function','function':{'name':'mostrar_imagenes','arguments':'{"que":"glaciar Perito Moreno","cantidad":3}'}}]}); ev({},'tool_calls')
        elif 'input_audio' in txt: ev({'content':json.dumps({'tipo':'tarareo','letra':'','canciones':[{'titulo':'Persiana Americana','artista':'Soda Stereo'},{'titulo':'Tratame Suavemente','artista':'Soda Stereo'},{'titulo':'No existe','artista':'Nadie'}]})}); ev({},'stop')
        elif last['role']=='user' and 'calor de las masas' in txt:
            ev({'tool_calls':[{'index':0,'id':'m'+str(len(ms)),'type':'function','function':{'name':'mostrar_canciones','arguments':json.dumps({'canciones':'De Musica Ligera - Soda Stereo; Persiana Americana - Soda Stereo','letra':'ella durmió al calor de las masas'})}}]}); ev({},'tool_calls')
        elif 'fotos de ejemplo al lado' in str(ms[0].get('content')): ev({'content':'NADA' if 'historia' in txt else 'estadio de Boca'}); ev({},'stop')
        elif 'Reescribís un mensaje' in str(ms[0].get('content')): ev({'content':'Reservá el hotel para el martes.'}); ev({},'stop')
        elif 'le pase algo a otro asistente' in str(ms[0].get('content')): ev({'content':'Reservá el hotel, por favor.'}); ev({},'stop')
        elif 'diario íntimo' in str(ms[0].get('content')): ev({'content':json.dumps({'vinculo':'Sos irónica pero cariñosa con esta persona. Le gusta que vayas al grano y que te rías de su café frío.','recuerdos':['Toma el café frío.']},ensure_ascii=False)}); ev({},'stop')
        elif last['role']=='user' and 'Boca' in txt and any(t['function']['name']=='buscar_en_internet' for t in b.get('tools',[])):
            ev({'tool_calls':[{'index':0,'id':'b'+str(len(ms)),'type':'function','function':{'name':'buscar_en_internet','arguments':'{"consulta":"Boca"}'}}]}); ev({},'tool_calls')
        else:
            for w in ('Te contesta %s. Tengo %d mensajes de esta charla.'%(who,len(ms))).split(' '): ev({'content':w+' '}); time.sleep(.03)
            ev({},'stop')
        s.wfile.write(b'data: [DONE]\n\n')
    def do_PATCH(s): s.go('PATCH')
    def supa(s,m,p,raw):
        m=s.headers.get('x-http-method-override') or m
        if 'ordenes' not in p or m!='GET': print('SUPABASE',m,p[:120],raw.decode()[:100] if 'auth' not in p else '',flush=True)
        if '/auth/' in p:
            if raw and json.loads(raw).get('password')=='mala': return s.out(400,{'error_code':'invalid_credentials'})
            return s.out(200,{'access_token':'A','refresh_token':'R','expires_in':3600,'user':{'id':U}})
        u=urllib.parse.urlparse(p); t=u.path.split('/')[3]; q=dict(urllib.parse.parse_qsl(u.query)); T=rows[t]
        if t in ('avisos_duet','para_duet','ada_dueno') and modo().get('duet'): return s.out(404,{'code':'PGRST205','message':'Could not find the table'}) if modo()['duet']=='404' else s.out(int(modo()['duet']),{'message':'JWT expired'})
        def ok(x):
            for k,v in q.items():
                if k in ('select','order','limit','on_conflict','or'): continue
                y=x.get(k)
                if v=='is.null': r=y is None
                elif v=='not.is.null': r=y is not None
                elif v.startswith('eq.'): r=str(y)==v[3:] or k=='user_id'
                elif v.startswith('in.('): r=str(y) in v[4:-1].split(',')
                elif v.startswith('lt.'): r=str(y)<v[3:]
                else: raise Exception(v)
                if not r: return False
            return True
        hit=[k for k,x in list(T.items()) if ok(x)]; now=time.strftime('%Y-%m-%dT%H:%M:%S+00:00',time.gmtime())
        if m=='GET':
            r=[T[k] for k in hit]; o=q.get('order','').split('.'); 
            if o[0]: r.sort(key=lambda x:str(x.get(o[0],'')),reverse=o[-1]=='desc')
            return s.out(200,r[:int(q.get('limit',9999))])
        if m=='DELETE': [T.pop(k,None) for k in hit]; return s.out(200,b'')
        b=json.loads(raw)
        if m=='PATCH':
            if b.get('visto')=='now': b['visto']=now
            [T[k].update(b) for k in hit]; return s.out(200,[T[k] for k in hit])
        for x in (b if isinstance(b,list) else [b]):
            if x.get('visto')=='now': x['visto']=now
            k=x.get('id') or x.get('charla_id') or x.get('user_id') or str(uuid.uuid4()); x.setdefault('id',k); x.setdefault('creado',now); x.setdefault('actualizado',now); x.setdefault('created_at',now if t in ('dispositivos','ordenes') else str(time.time()))
            T[k]={**T.get(k,{}),**x} if 'merge' in s.headers.get('prefer','') else x
        s.out(201,b'')
http.server.ThreadingHTTPServer(('127.0.0.1',int(os.environ.get('PUERTO',8099))),H).serve_forever()
