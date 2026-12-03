"""Start the isolated integration backend. Python 3.9+, JDK17+, Docker required."""
import argparse, json, os, pathlib, secrets, shutil, subprocess, sys, time, urllib.request, urllib.error
ROOT = pathlib.Path(__file__).resolve().parents[1]
STATE = ROOT / '.local'
STATE.mkdir(exist_ok=True)
ENV = os.environ.copy()
ENV['JAVA_TOOL_OPTIONS'] = (ENV.get('JAVA_TOOL_OPTIONS','') + ' -Dfile.encoding=UTF-8').strip()
ENV.setdefault('MYSQL_ROOT_PASSWORD', 'integration-local-only')
ENV.setdefault('MYSQL_PORT','13416')
ENV.setdefault('REDIS_PORT','17389')
ENV.setdefault('APP_PORT','18080')
ENV.setdefault('SPRING_PROFILES_ACTIVE','local,integration')
keyfile = STATE / 'jwt.secret'
if not keyfile.exists(): keyfile.write_text(secrets.token_urlsafe(48),encoding='utf8')
ENV.setdefault('JWT_SECRET',keyfile.read_text('utf8').strip())
COMPOSE = ['docker','compose','-f',str(ROOT/'compose.yaml')]

def run(args, **kw):
    return subprocess.run(args,cwd=ROOT,env=ENV,check=True,**kw)

def sql(text, database=None):
    args=COMPOSE+['exec','-T','-e','MYSQL_PWD='+ENV['MYSQL_ROOT_PASSWORD'],'mysql','mysql','-uroot','--default-character-set=utf8mb4','-N','-B']
    if database: args.append(database)
    return run(args,input=text.encode('utf8'),stdout=subprocess.PIPE,stderr=subprocess.PIPE).stdout.decode('utf8')

def services():
    run(COMPOSE+['up','-d'])
    for _ in range(90):
        try:
            sql('SELECT 1;')
            return
        except subprocess.CalledProcessError: time.sleep(1)
    raise RuntimeError('MySQL did not become ready; run docker compose logs mysql')

def initialize(database):
    if database not in ('fandazi_integration','fandazi_integration_test'): raise ValueError('Unexpected database name')
    sql('CREATE DATABASE IF NOT EXISTS '+database+' CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;')
    count=int(sql("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='"+database+"';").strip())
    if count==0:
        for f in ['v2.1.1-fixed.sql','v2.1.2-patch.sql','local-seed.sql']:
            sql((ROOT/'sql'/f).read_text('utf-8-sig'),database)
        print('Initialized isolated database:',database,flush=True)
    else: print('Reusing existing isolated database:',database,flush=True)

def build():
    wrapper=ROOT/('mvnw.cmd' if os.name=='nt' else 'mvnw')
    run([str(wrapper),'-B','package'])

def launch(database='fandazi_integration',port=None):
    port=str(port or ENV['APP_PORT'])
    try:
        with urllib.request.urlopen('http://127.0.0.1:'+port+'/api/hello',timeout=1):
            raise RuntimeError('Port '+port+' already has a backend; stop it before replacing the build.')
    except (urllib.error.URLError, ConnectionError, TimeoutError): pass
    env=ENV.copy()
    env['APP_PORT']=port
    env['SPRING_DATASOURCE_URL']='jdbc:mysql://127.0.0.1:'+ENV['MYSQL_PORT']+'/'+database+'?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai'
    log=STATE/('server-'+port+'.log')
    source_jar=ROOT/'target/fandazi-server-0.0.1-SNAPSHOT.jar'
    jar=STATE/('runtime-'+port+'-'+secrets.token_hex(4)+'.jar')
    shutil.copyfile(source_jar,jar)
    with log.open('w',encoding='utf8') as stream:
        process=subprocess.Popen(['java','-jar',str(jar)],cwd=ROOT,env=env,stdout=stream,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW if os.name=='nt' else 0)
    for _ in range(60):
        if process.poll() is not None: raise RuntimeError('Backend stopped during startup; inspect '+str(log))
        try:
            with urllib.request.urlopen('http://127.0.0.1:'+port+'/api/hello',timeout=1) as response:
                if response.status==200:
                    info={'pid':process.pid,'port':port,'database':database,'log':str(log)}
                    (STATE/('server-'+port+'.json')).write_text(json.dumps(info,indent=2),encoding='utf8')
                    print('Backend ready: http://127.0.0.1:'+port,flush=True)
                    return process
        except Exception: time.sleep(1)
    process.terminate()
    raise RuntimeError('Backend readiness timed out; inspect '+str(log))

def stop(port=None):
    port=str(port or ENV['APP_PORT'])
    state=STATE/('server-'+port+'.json')
    if not state.exists():
        print('No launch record in this checkout for port '+port)
        return
    info=json.loads(state.read_text('utf8'))
    if os.name=='nt':
        env=ENV.copy();env['FDZ_STOP_PID']=str(info['pid']);env['FDZ_STOP_ROOT']=str(ROOT)
        command = '$p=Get-CimInstance Win32_Process -Filter ("ProcessId = " + $env:FDZ_STOP_PID) -ErrorAction SilentlyContinue; if ($p) { if ($p.Name -ne "java.exe" -or -not $p.CommandLine.Contains($env:FDZ_STOP_ROOT) -or -not $p.CommandLine.Contains("runtime-")) { throw "Refusing to stop an unrelated process" }; Stop-Process -Id $p.ProcessId }'
        subprocess.run(['powershell.exe','-NoProfile','-NonInteractive','-Command',command],env=env,check=True)
    else:
        import signal
        cmd=pathlib.Path('/proc')/str(info['pid'])/'cmdline'
        if cmd.exists():
            text=cmd.read_bytes().decode(errors='replace')
            if str(ROOT) not in text or 'runtime-' not in text: raise RuntimeError('Refusing to stop an unrelated process')
            os.kill(info['pid'],signal.SIGTERM)
    print('Stopped local backend on port '+port)

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('action',choices=['start','stop','test','services','status'])
    parser.add_argument('--skip-build',action='store_true')
    args=parser.parse_args()
    if args.action=='stop':
        stop()
    elif args.action=='status':
        print(sql('SELECT VERSION();'))
    else:
        services()
        if args.action!='services':
            jar=ROOT/'target/fandazi-server-0.0.1-SNAPSHOT.jar'
            if not args.skip_build or not jar.exists():
                if args.skip_build: print('No prebuilt JAR found; building from source first.',flush=True)
                build()
            database='fandazi_integration_test' if args.action=='test' else 'fandazi_integration'
            if args.action=='test':
                # This command explicitly resets its own disposable test database only.
                sql('DROP DATABASE IF EXISTS fandazi_integration_test;')
            initialize(database)
            if args.action=='test':
                child=launch(database,18081)
                try: run([sys.executable,str(ROOT/'scripts/verify_http.py'),'--base-url','http://127.0.0.1:18081','--database',database])
                finally: child.terminate();child.wait(timeout=20)
            else: launch(database)
