"""在本机联调库生成或重置五条虚构的校园认证申请。"""
import base64
import json
from urllib.request import Request, urlopen

from local import ENV, ROOT, sql

PEOPLE = [
    ('林小满', '计算机与软件学院', '2025'),
    ('陈子涵', '经济学院', '2024'),
    ('周一帆', '人文学院', '2023'),
    ('许安然', '建筑与城市规划学院', '2025'),
    ('江可欣', '传播学院', '2024'),
]


def main():
    base = 'http://127.0.0.1:' + ENV['APP_PORT'] + '/api/'
    with urlopen(base + 'hello', timeout=5) as response:
        assert json.load(response)['code'] == 'OK'
    for index, (name, college, grade) in enumerate(PEOPLE):
        # 仅操作本脚本预留的演示 openid，不依赖用户编号或昵称。
        openid = f'fdz_demo_card_{index + 1}'
        uid = int(sql(f"""
            INSERT INTO user(openid,nickname,college,grade)
            VALUES ('{openid}','{name}','{college}','{grade}')
            ON DUPLICATE KEY UPDATE openid=openid;
            INSERT INTO user_profile(user_id)
            SELECT id FROM user WHERE openid='{openid}'
            ON DUPLICATE KEY UPDATE credit_score=credit_score;
            SELECT id FROM user WHERE openid='{openid}';
        """, 'fandazi_integration').strip())
        with urlopen(base + f'dev/token?userId={uid}', timeout=5) as response:
            token = json.load(response)['data']['token']
        image = (ROOT / 'scripts' / 'demo' / f'demo{index}.png').read_bytes()
        payload = {'kind': '校园卡' if index % 2 else '学生证',
                   'photo': 'data:image/png;base64,' + base64.b64encode(image).decode()}
        request = Request(base + 'food/campus', data=json.dumps(payload).encode(),
                          headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
        with urlopen(request, timeout=10) as response:
            if json.load(response)['code'] != 'OK':
                raise RuntimeError(f'{name} 提交失败')
        print(name, payload['kind'], '已提交')


if __name__ == '__main__':
    main()
