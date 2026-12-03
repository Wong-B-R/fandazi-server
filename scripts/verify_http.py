"""Real HTTP + MySQL/Redis integration checks. Writes only the disposable test DB."""
import argparse, concurrent.futures, datetime as dt, json, pathlib, re, subprocess, time, urllib.request, urllib.error
import local

args=argparse.ArgumentParser()
args.add_argument('--base-url',default='http://127.0.0.1:18081')
args.add_argument('--database',default='fandazi_integration_test')
opt=args.parse_args()
if opt.database!='fandazi_integration_test': raise SystemExit('Only the disposable integration test database is allowed.')
ROOT=local.ROOT
contract=json.loads((ROOT/'contracts/apifox-9067214.openapi.json').read_text('utf-8-sig'))
results=[]; exchanges=[]; tokens={}; scheduler_evidence={}
ZONE=dt.timezone(dt.timedelta(hours=8))

def sql(text): return local.sql(text,opt.database)
def redis(*parts):
    return local.run(local.COMPOSE+['exec','-T','redis','redis-cli']+list(parts),stdout=subprocess.PIPE).stdout.decode().strip()
def resolve(schema):
    while '$ref' in schema:
        value=contract
        for part in schema['$ref'][2:].split('/'): value=value[part]
        schema=value
    return schema

def validate(value,schema,path='$'):
    schema=resolve(schema)
    if value is None and schema.get('nullable'): return
    for member in schema.get('allOf',[]): validate(value,member,path)
    alternatives=schema.get('oneOf',schema.get('anyOf',[]))
    if alternatives:
        valid=False
        for alternative in alternatives:
            try: validate(value,alternative,path);valid=True;break
            except AssertionError: pass
        assert valid, path+' does not match any documented response alternative'
    kind=schema.get('type')
    if kind=='object':
        assert isinstance(value,dict),path+' must be an object'
        for field in schema.get('required',[]): assert field in value,path+'.'+field+' is required'
        for field,entry in schema.get('properties',{}).items():
            if field in value:validate(value[field],entry,path+'.'+field)
    elif kind=='array':
        assert isinstance(value,list),path+' must be an array'
        assert len(value)>=schema.get('minItems',0)
        assert len(value)<=schema.get('maxItems',len(value))
        if schema.get('uniqueItems'): assert len({json.dumps(x,sort_keys=True) for x in value})==len(value)
        for i,entry in enumerate(value):validate(entry,schema.get('items',{}),path+'['+str(i)+']')
    elif kind=='string':
        assert isinstance(value,str),path+' must be a string'
        assert len(value)>=schema.get('minLength',0)
        assert len(value)<=schema.get('maxLength',len(value))
        if schema.get('pattern'): assert re.search(schema['pattern'],value),path+' pattern mismatch'
        if schema.get('format')=='date-time':
            # Python 3.9 accepts only 3/6 fraction digits; Java may emit any valid precision.
            timestamp=re.sub(r'\.(\d+)(?=[+-]\d{2}:\d{2}$)',lambda m:'.'+(m[1]+'000000')[:6],value.replace('Z','+00:00'))
            dt.datetime.fromisoformat(timestamp)
    elif kind=='integer':assert isinstance(value,int) and not isinstance(value,bool),path+' must be an integer'
    elif kind=='boolean':assert isinstance(value,bool),path+' must be boolean'
    if 'enum' in schema:assert value in schema['enum'],path+' invalid enum: '+str(value)
    if isinstance(value,(int,float)) and not isinstance(value,bool):
        assert value>=schema.get('minimum',value) and value<=schema.get('maximum',value),path+' range mismatch'

def schema_for(method,path,status):
    clean=path.split('?')[0]
    for template,operations in contract['paths'].items():
        pattern=re.sub(r'\{[^}]+\}',r'[^/]+',template)
        if re.fullmatch(pattern,clean) and method.lower() in operations:
            response=operations[method.lower()]['responses'].get(str(status))
            if response:return resolve(response).get('content',{}).get('application/json',{}).get('schema')
    return None

def http(method,path,uid=1,data=None,expect=None,code=None,token=None):
    headers={'Content-Type':'application/json'}
    if uid is not None:
        if uid not in tokens:tokens[uid]=http('GET','/api/dev/token?userId='+str(uid),None)['data']['token']
        headers['Authorization']='Bearer '+tokens[uid]
    if token:headers['Authorization']='Bearer '+token
    body=None if data is None else json.dumps(data,ensure_ascii=False).encode()
    req=urllib.request.Request(opt.base_url+path,data=body,headers=headers,method=method)
    started=time.perf_counter()
    try:
        response=urllib.request.urlopen(req,timeout=20); status=response.status; raw=response.read();response_headers=response.headers
    except urllib.error.HTTPError as e:status=e.code;raw=e.read();response_headers=e.headers
    payload=json.loads(raw);elapsed=time.perf_counter()-started
    exchanges.append({'method':method,'path':path,'userId':uid,'request':data,'status':status,'response':payload,'seconds':round(elapsed,4)})
    assert isinstance(payload.get('code'),str) and payload.get('traceId'),payload
    assert response_headers.get('X-Trace-Id')==payload['traceId'],payload
    if expect is not None:assert status==expect,exchanges[-1]
    if code is not None:assert payload['code']==code,exchanges[-1]
    schema=schema_for(method,path,status)
    if schema:validate(payload,schema)
    return payload

def check(name,fn):
    fn();results.append({'name':name,'passed':True});print('PASS',name,flush=True)

def create(uid=1,minutes=2880,capacity=4,**more):
    body={'mealTime':(dt.datetime.now(ZONE)+dt.timedelta(minutes=minutes)).isoformat(),'canteenId':'1','capacity':capacity,'paymentMethod':'AA'}
    body.update(more)
    return http('POST','/api/parties',uid,body,201,'OK')['data']['partyId']
def state(pid):return sql('SELECT status,current_count,member_ids,cancelled_at FROM party WHERE id='+pid+';')
def join(pid,uid=2,expect=201,code='OK'):return http('POST','/api/parties/'+pid+'/members',uid,{},expect,code)
def leave(pid,uid=2,expect=200,code='OK'):return http('DELETE','/api/parties/'+pid+'/members/me',uid,None,expect,code)
def cancel(pid,uid=1,expect=200,code='OK'):return http('POST','/api/parties/'+pid+'/cancel',uid,{},expect,code)

def unauthenticated():
    http('GET','/api/parties',None,None,401,'UNAUTHORIZED')
    http('POST','/api/spin',None,{},401,'UNAUTHORIZED')
check('Authentication and trace envelope',unauthenticated)

def queries():
    for path,uid in [('/api/me/parties/created',4),('/api/me/parties/created?page=99',1),('/api/me/parties/joined',1),('/api/me/parties/joined?page=99',2)]:
        assert http('GET',path,uid,None,200,'OK')['data']['list']==[]
    for page in ['0','-1','abc']:
        response=http('GET','/api/parties?page='+page,1,None,400,'VALIDATION_FAILED');assert response['data']['errors'][0]['field']=='page'
    assert http('GET','/api/parties?pageSize=51',1,None,200)['data']['pageSize']==50
    assert http('GET','/api/parties?canteenId=99999',1,None,200)['data']['list']==[]
    for method,path in [('GET','/api/parties/abc'),('POST','/api/parties/abc/cancel'),('POST','/api/parties/abc/members'),('DELETE','/api/parties/abc/members/me')]:
        http(method,path,1,{} if method=='POST' else None,404,'PARTY_NOT_FOUND')
check('Empty pages, invalid pagination and IDs on MySQL',queries)

def creation():
    response=http('POST','/api/parties',1,{'mealTime':1,'canteenId':1,'capacity':'4','paymentMethod':'HOST_PAY'},400,'VALIDATION_FAILED')
    assert len(response['data']['errors'])==4
    http('POST','/api/parties',4,{},403,'PERMISSION_DENIED')
    sql("INSERT INTO user (id,openid,nickname,college,grade,status,verify_status,verified) VALUES (5,'test_incomplete','Incomplete','','',1,2,1);INSERT INTO user_profile(user_id) VALUES (5);")
    pid=create(stallName='   ',remark=None)
    detail=http('GET','/api/parties/'+pid,2,None,200)['data']
    assert detail['stallName'] is None and detail['remark']=='' and detail['memberCount']==1
    assert json.loads(sql('SELECT member_ids FROM party WHERE id='+pid))==[1]
    assert sql('SELECT COUNT(*) FROM user_party_record WHERE party_id='+pid+' AND user_id=1;').strip()=='1'
    join(pid,5,403,'PROFILE_INCOMPLETE')
    before=state(pid);http('POST','/api/parties',5,{},403,'PROFILE_INCOMPLETE');assert state(pid)==before
    # Unicode code-point limits and whitespace normalization.
    create(stallName='  '+'🍚'*32+'  ')
    http('POST','/api/parties',1,{'mealTime':(dt.datetime.now(ZONE)+dt.timedelta(days=1)).isoformat(),'canteenId':'1','capacity':4,'paymentMethod':'AA','stallName':'🍚'*33},400,'VALIDATION_FAILED')
check('Creation transaction, strict types, optional fields and profile gate',creation)

def profile():
    http('PATCH','/api/me/profile',4,{'nickname':123},400,'VALIDATION_FAILED')
    bad=http('PATCH','/api/me/profile',4,{'nickname':' ','college':' ','grade':'bad'},400,'VALIDATION_FAILED')
    assert {'nickname','college','grade'}<={x['field'] for x in bad['data']['errors']}
    data=http('PATCH','/api/me/profile',4,{'nickname':'  新同学  ','college':'  计算机学院  ','grade':'2026'},200)['data']
    assert data['nickname']=='新同学' and data['college']=='计算机学院' and data['profileCompleted']
    http('PUT','/api/me/taste-tags',4,{'tasteTags':['SPICY','LIGHT']},200)
    assert http('GET','/api/me/profile',4,None,200)['data']['tasteTags']==['SPICY','LIGHT']
    canteens=http('GET','/api/canteens',4,None,200)['data']
    assert [x['canteenId'] for x in canteens['list']]==['1','2','3']
    assert http('GET','/api/me/identity',4,None,200)['data']['verifyStatus']=='UNVERIFIED'
check('Profile, identity, taste tags and enabled canteens',profile)

def cancellation():
    pid=create();join(pid)
    before=json.loads(sql('SELECT JSON_OBJECT(\'members\',member_ids,\'count\',current_count) FROM party WHERE id='+pid))
    cancel(pid);stamp=state(pid)
    cancel(pid,expect=409,code='PARTY_CANCELLED');assert state(pid)==stamp
    detail=http('GET','/api/parties/'+pid,2,None,200)['data']
    assert detail['status']=='CANCELLED' and detail['memberCount']==before['count'] and len(detail['members'])==2
    assert sql('SELECT COUNT(*) FROM user_party_record WHERE party_id='+pid+' AND left_at IS NULL;').strip()=='2'
    join(pid,3,409,'PARTY_CANCELLED')
    # An existing owner with incomplete profile may still cancel.
    other=create()
    sql('UPDATE party SET owner_id=5,current_count=1,member_ids=JSON_ARRAY(5) WHERE id='+other+';')
    cancel(other,5)
check('Cancellation preserves participants/history and does not impose profile gate',cancellation)

def membership():
    pid=create(capacity=2)
    for uid in [2,3]:http('GET','/api/me/identity',uid,None,200)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        responses=list(pool.map(lambda uid:join(pid,uid,None,None),[2,3]))
    assert sorted(x['code'] for x in responses)==['OK','PARTY_FULL']
    winner=2 if responses[0]['code']=='OK' else 3
    assert sql('SELECT current_count FROM party WHERE id='+pid).strip()=='2'
    join(pid,winner,409,'ALREADY_JOINED')
    leave(pid,1,403,'OWNER_CANNOT_QUIT')
    leave(pid,winner)
    rows=http('GET','/api/me/parties/joined',winner,None,200)['data']['list']
    assert next(x for x in rows if x['partyId']==pid)['leftAt'] is not None
    rows=http('GET','/api/me/parties/joined?includeHistory=false',winner,None,200)['data']['list']
    assert not any(x['partyId']==pid for x in rows)
    leave(pid,winner,403,'NOT_PARTY_MEMBER');join(pid,winner)
    assert sql('SELECT COUNT(*) FROM user_party_record WHERE user_id='+str(winner)+' AND party_id='+pid).strip()=='1'
    assert sql('SELECT left_at IS NULL FROM user_party_record WHERE user_id='+str(winner)+' AND party_id='+pid).strip()=='1'
check('Last-seat concurrency, duplicate join, exit history and rejoin',membership)

def rollbacks():
    pid=create();join(pid)
    sql('DELETE FROM user_party_record WHERE user_id=2 AND party_id='+pid)
    before=state(pid);leave(pid,2,500,'INTERNAL_ERROR');assert state(pid)==before
    pid=create(minutes=30);join(pid,3)
    sql('DELETE FROM user_profile WHERE user_id=3;')
    before=state(pid);leave(pid,3,500,'INTERNAL_ERROR');assert state(pid)==before
    assert sql('SELECT left_at IS NULL FROM user_party_record WHERE user_id=3 AND party_id='+pid).strip()=='1'
    sql('INSERT INTO user_profile(user_id) VALUES(3);')
check('History/profile failures roll back all exit changes',rollbacks)

def late_exit():
    pid=create(minutes=30);join(pid);leave(pid);join(pid);leave(pid)
    records=json.loads(sql('SELECT violation_records FROM user_profile WHERE user_id=2'))
    found=[x for x in records if x['event_key']=='LATE_EXIT:'+pid]
    assert len(found)==1 and len(found[0])==6 and found[0]['credit_change']==0 and found[0]['credit_applied_at'] is None
    assert sql('SELECT credit_score FROM user_profile WHERE user_id=2').strip()=='100'
check('Late-exit ledger schema, deduplication and unchanged credit',late_exit)

def sorting():
    early=create(minutes=600,capacity=2);join(early)
    late=create(minutes=900)
    rows=http('GET','/api/me/parties/created?pageSize=50',1,None,200)['data']['list']
    ids=[x['partyId'] for x in rows];assert ids.index(early)<ids.index(late)
    public=http('GET','/api/parties?pageSize=50',2,None,200)['data']['list'];ids=[x['partyId'] for x in public];assert ids.index(late)<ids.index(early)
    filtered=http('GET','/api/parties?onlyRecruiting=true&tasteTags=LIGHT&tasteTags=HALAL',2,None,200)['data']['list']
    assert all(x['status']=='RECRUITING' and set(x['owner']['tasteTags'])&{'LIGHT','HALAL'} for x in filtered)
    sql("INSERT INTO party (id,owner_id,meal_time,canteen_id,max_count,current_count,member_ids,pay_type,status) VALUES (9001,1,CONCAT(CURDATE(),' 11:00:00'),1,4,1,'[1]',1,1),(9002,1,CONCAT(CURDATE(),' 14:00:00'),1,4,1,'[1]',1,1);")
    ids=[x['partyId'] for x in http('GET','/api/parties?timeFilter=TODAY_LUNCH&pageSize=50',2,None,200)['data']['list']]
    assert '9001' in ids and '9002' not in ids
check('Distinct public/personal sorting, OR tags and half-open lunch window',sorting)

def email_codes():
    data=http('POST','/api/me/campus-email/code',4,{'email':'verify4@email.szu.edu.cn'},200)['data']
    assert data['expiresIn']==300 and data['cooldownSeconds']==60
    assert 0<int(redis('TTL','campus:code:4:verify4@email.szu.edu.cn'))<=300
    http('POST','/api/me/campus-email/code',4,{'email':'verify4@email.szu.edu.cn'},429,'EMAIL_CODE_RATE_LIMITED')
    stored=redis('GET','campus:code:4:verify4@email.szu.edu.cn');wrong='000000' if stored!='000000' else '999999'
    for i in range(5):http('POST','/api/me/campus-email/verify',4,{'email':'verify4@email.szu.edu.cn','code':wrong},429 if i==4 else 400,'VERIFY_ATTEMPTS_EXCEEDED' if i==4 else 'VERIFY_CODE_INVALID')
    http('POST','/api/me/campus-email/verify',4,{'email':'verify4@email.szu.edu.cn','code':stored},400,'VERIFY_CODE_EXPIRED')
check('Email-code binding, 300-second expiry, cooldown and attempt limit',email_codes)

def certification():
    for email,code in [('racea@email.szu.edu.cn','111111'),('raceb@email.szu.edu.cn','222222')]:redis('SET','campus:code:4:'+email,code,'EX','300')
    lock_args=local.COMPOSE+['exec','-T','-e','MYSQL_PWD='+local.ENV['MYSQL_ROOT_PASSWORD'],'mysql','mysql','-uroot','-N','-B','--unbuffered',opt.database,'-e','BEGIN;SELECT id FROM user WHERE id=4 FOR UPDATE;SELECT SLEEP(2);COMMIT;']
    lock=subprocess.Popen(lock_args,cwd=ROOT,env=local.ENV,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
    assert lock.stdout.readline().strip()==b'4'
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        responses=list(pool.map(lambda pair:http('POST','/api/me/campus-email/verify',4,{'email':pair[0],'code':pair[1]}),[('racea@email.szu.edu.cn','111111'),('raceb@email.szu.edu.cn','222222')]))
    lock.communicate(timeout=10)
    assert sorted(x['code'] for x in responses)==['ALREADY_VERIFIED','OK']
    winner=next(x['data']['campusEmail'] for x in responses if x['code']=='OK')
    assert sql('SELECT campus_email FROM user WHERE id=4').strip()==winner
    http('POST','/api/me/campus-email/verify',4,{'email':winner,'code':'000000'},200,'OK')
    assert not redis('GET','campus:code:4:'+winner)
    sql("INSERT INTO user(id,openid,nickname,status,verify_status) VALUES (6,'race6','Six',1,0),(7,'race7','Seven',1,0);")
    for uid in [6,7]:redis('SET','campus:code:'+str(uid)+':shared@email.szu.edu.cn','333333','EX','300')
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        responses=list(pool.map(lambda uid:http('POST','/api/me/campus-email/verify',uid,{'email':'shared@email.szu.edu.cn','code':'333333'}),[6,7]))
    assert sorted(x['code'] for x in responses)==['CAMPUS_EMAIL_IN_USE','OK']
    assert sql("SELECT COUNT(*) FROM user WHERE campus_email='shared@email.szu.edu.cn'").strip()=='1'
check('Same-user certification cannot overwrite; cross-user email uniqueness',certification)

def login():
    body={'code':'concurrent-integration-login','nickname':' First ','college':' College ','grade':'2026'}
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:responses=list(pool.map(lambda _:http('POST','/api/auth/wechat/login',None,body,200,'OK'),range(8)))
    ids={x['data']['userId'] for x in responses};assert len(ids)==1
    uid=ids.pop();assert sql('SELECT COUNT(*) FROM user_profile WHERE user_id='+uid).strip()=='1'
    changed=http('POST','/api/auth/wechat/login',None,dict(body,nickname='Other'),200)['data']
    assert changed['identity']['nickname']=='First'
check('Concurrent first login creates one account/profile and preserves existing fields',login)

def spin():
    sql("INSERT INTO user(id,openid,nickname,status,verify_status) VALUES (1001,'spin_unverified','Spin',1,0);")
    http('POST','/api/spin',1001,{'excludeCanteenIds':[1]},400,'VALIDATION_FAILED')
    http('POST','/api/spin',1001,{'excludeCanteenIds':['1','1']},400,'VALIDATION_FAILED')
    http('POST','/api/spin',1001,{'excludeCanteenIds':['1','2','3']},409,'SPIN_NO_CANDIDATE')
    assert sql('SELECT COUNT(*) FROM spin_log WHERE user_id=1001').strip()=='0'
    result=http('POST','/api/spin',1001,{'excludeCanteenIds':['2','3']},201,'OK')['data']
    assert result['canteenId']=='1' and result['dishId']!='112'
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:responses=list(pool.map(lambda _:http('POST','/api/spin',1001,{}),range(18)))
    assert sum(x['code']=='OK' for x in responses)==14 and sum(x['code']=='SPIN_LIMIT_REACHED' for x in responses)==4
    assert sql('SELECT COUNT(*) FROM spin_log WHERE user_id=1001').strip()=='15'
    http('POST','/api/spin',1001,{},429,'SPIN_LIMIT_REACHED')
check('Unverified spin, signature/exclusion rules and concurrent daily limit',spin)

def finish_scheduling():
    recruiting=create();full=create(capacity=2);join(full)
    cancelled=create();cancel(cancelled)
    future=create();finished=create()
    ids=','.join([recruiting,full,cancelled,future,finished])
    due=','.join([recruiting,full,cancelled,finished])
    sql('UPDATE party SET meal_time=DATE_SUB(NOW(),INTERVAL 1 MINUTE) WHERE id IN ('+due+');'
        +'UPDATE party SET status=4 WHERE id='+finished+';')
    fields='id,owner_id,meal_time,canteen_id,window_name,max_count,current_count,member_ids,pay_type,remark,cancelled_at,created_at'
    snapshot=sql('SELECT '+fields+' FROM party WHERE id IN ('+ids+') ORDER BY id;')
    history=sql('SELECT * FROM user_party_record WHERE party_id IN ('+ids+') ORDER BY party_id,user_id;')
    print('Waiting for the actual per-minute scheduler on MySQL...',flush=True)
    started=time.monotonic();deadline=started+75
    while sql('SELECT COUNT(*) FROM party WHERE id IN ('+recruiting+','+full+') AND status=4;').strip()!='2':
        assert time.monotonic()<deadline,'Scheduled status compensation did not run within 75 seconds'
        time.sleep(1)
    expected={recruiting:'4',full:'4',cancelled:'3',future:'1',finished:'4'}
    actual=dict(line.split('\t') for line in sql('SELECT id,status FROM party WHERE id IN ('+ids+');').strip().splitlines())
    assert actual==expected,actual
    assert sql('SELECT '+fields+' FROM party WHERE id IN ('+ids+') ORDER BY id;')==snapshot
    assert sql('SELECT * FROM user_party_record WHERE party_id IN ('+ids+') ORDER BY party_id,user_id;')==history
    for pid,status in [(recruiting,'FINISHED'),(full,'FINISHED'),(cancelled,'CANCELLED')]:
        assert http('GET','/api/parties/'+pid,2,None,200)['data']['status']==status
    scheduler_evidence.update({
        'observedSeconds':round(time.monotonic()-started,2),'partyStatuses':actual,
        'membershipAndHistoryUnchanged':True})
check('Per-minute status persistence preserves cancelled/future parties and member history',finish_scheduling)

def sanitize(value):
    if isinstance(value,dict):return {k:('[test token/code hidden]' if k in ('token','code') and k=='token' else sanitize(v)) for k,v in value.items()}
    if isinstance(value,list):return [sanitize(v) for v in value]
    return value
out=ROOT/'.test-output';out.mkdir(exist_ok=True)
covered=sorted({e['method']+' '+path for e in exchanges for path in contract['paths'] if re.fullmatch(re.sub(r'\{[^}]+\}',r'[^/]+',path),e['path'].split('?')[0]) and e['method'].lower() in contract['paths'][path]})
report={'passed':len(results),'requestCount':len(exchanges),'coveredOperations':covered,'schemaValidation':'Required fields, JSON types, enums, patterns, bounds, allOf and response alternatives; not a complete OpenAPI validator. Known OpenAPI nullable semantics supported.','database':opt.database,'schedulerEvidence':scheduler_evidence,'results':results,'requests':sanitize(exchanges)}
(out/'http-results.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps({'passed':len(results),'requests':len(exchanges),'coveredOperations':len(covered)},ensure_ascii=False))
