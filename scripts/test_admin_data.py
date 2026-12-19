"""只用于独立的本地 18081 测试实例，需原始联调种子、独立 FOOD_FILE 和停用食堂下的窗口 991。"""
import base64
import http.cookiejar
import json
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import build_opener, HTTPCookieProcessor, Request

root = Path(__file__).resolve().parents[1]
base = 'http://127.0.0.1:18081/api/'
admin = build_opener(HTTPCookieProcessor(http.cookiejar.CookieJar()))
guest = build_opener()
tokens = {}
rows = []


def call(path, body=None, who='admin', expected=200):
    client = admin if who == 'admin' else guest
    headers = {'Content-Type': 'application/json'}
    if who in tokens:
        headers['Authorization'] = 'Bearer ' + tokens[who]
    req = Request(base + path, headers=headers, data=None if body is None else json.dumps(body).encode())
    try:
        response = client.open(req, timeout=8)
    except HTTPError as e:
        response = e
    result = json.load(response)
    assert response.code == expected, (path, expected, response.code, result.get('message'))
    assert (result['code'] == 'OK') == (expected == 200)
    return result.get('data')


def snapshot():
    return call('food/admin'), call('food/campus/result', who=4), call('food/menu', who=2)


def invalid(label, path, body, expected=400, who='admin'):
    before = snapshot()
    call('food/' + path, body, who, expected)
    assert before == snapshot(), label
    rows.append((label, expected, '拒绝，回读未变'))


def valid(label, check):
    assert check, label
    rows.append((label, 200, '回读符合预期'))


for uid in (2, 3, 4):
    tokens[uid] = call('dev/token?userId=' + str(uid), who='guest')['token']
props = dict(line.split('=', 1) for line in (root / '.local/admin.properties').read_text().splitlines()
             if line.startswith('food.admin.'))
login = dict(username=props['food.admin.username'], password=props['food.admin.password'])
call('food/admin/login', login)
assert not call('food/admin')['reviews'] and call('food/campus', who=4) == 0, '仅允许使用全新测试实例'
invalid('错误密码', 'admin/login', dict(login, password='wrong-'+login['password']), 401, 'guest')
dish = dict(name='白切鸡', stall=11, enabled=True)
edit = 'edit/dish/111'
invalid('普通用户修改菜品', edit, dish, 403, 2)
for label, changes in [('空名',dict(name='')),('全角空格',dict(name='　 ')),('不换行空格',dict(name=chr(160))),('33 字菜名',dict(name='菜'*33)),
                       ('窗口写三楼',dict(stall='三楼')),('不存在的窗口 210',dict(stall=210)),
                       ('停用食堂的窗口',dict(stall=991)),('小数窗口',dict(stall=11.9)),
                       ('负数窗口',dict(stall=-1)),('数字代替布尔值',dict(enabled=1)),
                       ('空上架状态',dict(enabled=None)),('伪造图片',dict(photo='data:image/png;base64,YQ=='))]:
    invalid(label, edit, dict(dish, **changes))
invalid('不存在的菜品', 'edit/dish/9999', dish)
photo = 'data:image/png;base64,' + base64.b64encode((root/'scripts/demo/demo1.png').read_bytes()).decode()
for hall in (4, 999):
    invalid('停用或不存在的食堂 '+str(hall), 'edit/hall/'+str(hall), dict(photo=photo), 404)
invalid('空封面', 'edit/hall/1', {})
for length in [1,32]:
    call('food/'+edit, dict(dish, name='菜'*length,stall=12))
    valid(str(length)+' 字菜名与有效窗口',any(d['id']==111 and d['name']=='菜'*length and d['stall_id']==12 for d in call('food/admin')['dishes']))
review = dict(stars=5, text='很好吃', photos=[], dishId=111)
call('food/'+edit, dict(dish,enabled=False))
invalid('评价下架菜品','review',review,400,2)
call('food/'+edit,dish)
invalid('未认证用户写评价','review',review,403,4)
for label, changes in [('零分',dict(stars=0)),('六分',dict(stars=6)),('小数评分',dict(stars=3.5)),
                       ('字符串评分',dict(stars='4')),('空白评价',dict(text='  ')),('201 字评价',dict(text='字'*201)),
                       ('不存在的菜品 ID',dict(dishId=210)),('空图片列表类型',dict(photos=None)),
                       ('附图混入对象',dict(photos=[photo,{}])),('四张图片',dict(photos=[photo]*4)),('损坏附图',dict(photos=['data:image/png;base64,?']))]:
    invalid(label,'review',dict(review,**changes),404 if 'dishId' in changes else 400,2)
card = dict(kind='校园卡',photo=photo)
invalid('无效证件类型','campus',dict(card,kind='其他'),400,4)
invalid('证件缺图','campus',dict(card,photo=''),400,4)
call('food/campus',card,4)
call('food/review',dict(review,stars=1,text='字'*200,photos=[photo]*3),2)
first = call('food/admin')['reviews'][0]
valid('1 分、200 字、3 张附图',first['stars']==1 and first['state']=='pending' and len(json.loads(first['photos']))==3)
assert not call('food/menu',who=2)['reviews']
rid = 'admin/review/'+str(first['id'])
invalid('待审评价直接隐藏',rid,dict(state='hidden'))
invalid('不存在的评价','admin/review/888',dict(state='approved'),404)
for kind,path in [('认证','admin/campus/4'),('评价',rid)]:
    for label,reason in [('缺失',None),('空白','　 '),('201 字','字'*201)]:
        invalid(kind+'驳回理由'+label,path,dict(state='rejected',reason=reason))
    reason = '证件照片不清晰' if kind=='认证' else '字'*200
    call('food/'+path,dict(state='rejected',reason=reason))
    own = 'food/campus/result' if kind=='认证' else 'food/my-reviews'
    result = call(own,who=4 if kind=='认证' else 2)
    valid(kind+'驳回理由本人可见', (result if kind=='认证' else result['reviews'][0])['reason']==reason)
    valid(kind+'理由对其他账号及公开菜单不可见',reason not in str(call(own,who=3))+str(call('food/menu',who=2)))
    invalid(kind+'重复审核',path,dict(state='approved'))
call('food/campus',card,4)
valid('重提清空旧理由',call('food/campus/result',who=4)==dict(status=1,reason=''))
call('food/admin/campus/4',dict(state='approved'))
call('food/review',review,4)
last = call('food/admin')['reviews'][0]
call('food/admin/review/'+str(last['id']),dict(state='approved'))
public = call('food/menu',who=2)['reviews']
valid('认证通过后提交 5 分并审核，公开菜单只显示通过项',len(public)==1 and public[0]['stars']==5)
print('# 管理员端数据合法性黑盒测试\n')
print('目的为验证绕过前端限制直接提交非法数据时，后端能拒绝且不改变业务状态，并验证合法边界和理由可见范围。')
print('使用独立 MySQL 联调库及本地文件，仅经 HTTP 提交与回读。失败请求前后比对管理列表、用户 4 的认证结果和用户 2 的菜单。')
print(f'\n共 {len(rows)} 项通过，其中 {sum(code!=200 for _,code,_ in rows)} 项为拒绝测试。\n')
print('| 输入或检查项 | HTTP | 实际结果 |\n|---|---|---|')
for label, code, outcome in rows:
    print(f'| {label} | {code} | {outcome} |')
