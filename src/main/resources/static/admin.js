'use strict'
const $ = id => document.getElementById(id)
const esc = s => String(s ?? '').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('"','&quot;')
const time = (s,short=false) => s ? s.replace('T',' ').slice(short?5:0,short?16:19) : '—'
const names={reviews:'菜品评价',cards:'校园认证',halls:'食堂管理',windows:'窗口管理',facilities:'公共设施',dishes:'菜品管理'}
const states={pending:'待审核',approved:'已通过',rejected:'已驳回',hidden:'已隐藏',restored:'已恢复显示',all:'全部',on:'已启用',off:'已停用'}
const kinds={STUDENT_ID:'学生证',CAMPUS_CARD:'校园卡'}
const sections=Object.keys(names)
const reviewing=()=>section==='reviews'||section==='cards'
const pending=k=>data[k].filter(r=>r.state==='pending').length
const find=(k,id)=>data[k].find(r=>r.id===id)
let token='',data,section='reviews',filter='pending',page=1,size=10,query='',busy=false,serial=0
async function api(path,body) {
  const upload=body instanceof FormData
  const response=await fetch('/api/'+path,{
    method:body?'POST':'GET',cache:'no-store',
    headers:{Authorization:'Bearer '+token,...upload?{}:{'Content-Type':'application/json'}},
    body:upload?body:JSON.stringify(body)
  })
  const result=await response.json()
  if(response.status===401 && token) {location.reload();throw Error('登录已失效')}
  if(!response.ok||result.code!=='OK') throw Error(result.message||'请求失败，请重试')
  return result.data
}
$('login').onsubmit=async e=>{
  e.preventDefault()
  $('loginError').textContent=''
  try {
    token=(await api('food/admin/login',{username:$('username').value.trim(),password:$('password').value})).token
    $('password').value=''
    $('signin').hidden=true
    $('desk').hidden=false
    await load()
  } catch(err) { $('loginError').textContent=err.message }
}
$('logout').onclick=()=>{token='';location.reload()}
function empty(text,button,action) {
  $('list').innerHTML=`<div class="empty">${text}<button class="link">${button}</button></div>`
  $('list').querySelector('button').onclick=action
}
async function load(message='') {
  const key=++serial
  $('notice').textContent=''
  $('list').innerHTML='<div class="empty">加载中…</div>'
  $('pages').hidden=true
  $('reload').disabled=true
  try {
    const result=await api('food/admin')
    if(key!==serial)return
    data=result
    $('operator').textContent=data.operator
    render()
    $('notice').textContent=message
  }catch(err){
    if(key!==serial)return
    data=null
    $('count').textContent=''
    $('filters').innerHTML=''
    $('navigation').innerHTML=''
    $('add').hidden=true
    empty('加载失败，请重试','重试',()=>load())
  }finally{if(key===serial)$('reload').disabled=false}
}
$('reload').onclick=()=>load()
$('search').onsubmit=e=>{e.preventDefault();query=$('q').value.trim();page=1;render()}
$('search').onreset=()=>{query='';filter=reviewing()?'pending':'all';page=1;render()}
function navigate(k){
  section=k
  query=$('q').value=''
  filter=reviewing()?'pending':'all'
  page=1
  render()
}
function byFilter(f) {filter=f;page=1;render()}
function listState(r){return reviewing()?r.state:r.enabled?'on':'off'}
const button=(name,action)=>`<button class="link" data-act="${action}">${name}</button>`
function tools(r){
  if(!reviewing())return button('编辑','edit')+button(r.enabled?(section==='dishes'?'下架':'停用'):(section==='dishes'?'上架':'启用'),'toggle')
  return (r.state==='pending'?button('通过','approved')+button('驳回','rejected'):
    r.state==='approved'&&section==='reviews'?button('隐藏','hidden'):
    r.state==='hidden'?button('恢复显示','restored'):'')+button('详情','detail')
}
const thumb=keys=>keys?.length?`<button class="thumb" data-act="photo" aria-label="查看原图，共 ${keys.length} 张"><img alt="图片" data-key="${esc(keys[0])}">${keys.length} 张</button>`:''
function cells(r) {
  const hall=find('halls',r.canteen_id)
  const status=esc(states[listState(r)])
  switch(section){
    case 'reviews':return [esc(r.name),esc(r.nickname),r.stars+' 分',
      `<div class="excerpt"><div><div class="summary">${esc(r.content)}</div>${button('展开全文','expand')}</div>${thumb(r.photos)}</div>`,time(r.created_at,true),status]
    case 'cards':return [esc(r.nickname),esc(r.school_name),kinds[r.card_kind],thumb([r.card_photo]),time(r.created_at,true),status]
    case 'halls':return [esc(r.name),esc(r.location),thumb(r.cover?[r.cover]:[])||'未上传',status]
    case 'dishes':return [thumb(r.photo?[r.photo]:[])||'未上传',esc(r.name),esc(hall?.name),esc(find('windows',r.stall_id)?.name),r.enabled?'已上架':'已下架']
    default:return [esc(r.name),esc(hall?.name),esc(r.floor_label||'—'),status]
  }
}
const headings={
  reviews:['菜品','用户','评分','评价摘要','提交时间','状态'],
  cards:['用户','学校','证件类型','证件照片','提交时间','状态'],
  halls:['食堂名称','位置','封面','状态'],
  windows:['窗口名称','所属食堂','楼层','状态'],
  facilities:['设施名称','所属食堂','楼层','状态'],
  dishes:['图片','菜品名称','食堂','所属窗口','状态']
}
function clamp(){
  document.querySelectorAll('.summary:not(.open)').forEach(el=>{
    el.nextElementSibling.hidden=el.scrollHeight<=el.clientHeight+1
  })
}
window.addEventListener('resize',clamp)
function render(){
  if(!data)return
  const audit=reviewing(),n=audit?pending(section):0
  $('notice').textContent=''
  $('navigation').innerHTML=sections.map((k,i)=>
    (i===0?'<h3>审核</h3>':i===2?'<h3>食堂与菜品</h3>':'')+
    `<button data-section="${k}" class="${section===k?'active':''}">${names[k]}${i<2?'<span>'+pending(k)+'</span>':''}</button>`).join('')
  $('title').textContent=names[section]
  $('count').textContent=audit?'待审核 '+n+' 条':''
  $('add').hidden=audit
  $('q').placeholder=section==='reviews'?'搜索菜品名称或用户昵称':section==='cards'?'搜索用户昵称':'搜索名称'
  const filters=audit?['pending','all','approved','rejected',...(section==='reviews'?['hidden']:[])]:['all','on','off']
  const labels=section==='dishes'?{...states,on:'已上架',off:'已下架'}:states
  $('filters').innerHTML=filters.map(f=>`<button class="${filter===f?'active':''}" data-filter="${f}">${labels[f]}${f==='pending'?'（'+n+'）':''}</button>`).join('')
  const matches=data[section].filter(r=>(filter==='all'||filter===listState(r))&&
    [r.nickname,r.name].some(v=>v!=null&&v.toLowerCase().includes(query.toLowerCase())))
  const total=matches.length,last=Math.max(1,Math.ceil(total/size))
  page=Math.min(last,Math.max(1,page))
  $('pages').hidden=!total
  if(!total){
    const waiting=filter==='pending'&&!query
    empty(waiting?(section==='reviews'?'暂无待审核评价':'暂无待审核认证'):'没有符合条件的记录','查看全部',()=>{query=$('q').value='';byFilter('all')})
    return
  }
  const rows=matches.slice((page-1)*size,page*size)
  const widths=section==='reviews'?['13%','12%','56px','','112px','66px','142px']:[]
  $('list').innerHTML=`<table><thead><tr>${[...headings[section],'操作'].map((h,i)=>'<th style="width:'+(widths[i]||'auto')+'">'+h+'</th>').join('')}</tr></thead>
    <tbody>${rows.map(r=>`<tr data-id="${r.id}">${cells(r).map(c=>'<td>'+c+'</td>').join('')}<td><div class="actions">${tools(r)}</div></td></tr>`).join('')}</tbody></table>`
  clamp()
  pictures($('list'))
  $('pages').innerHTML=`<span>共 ${total} 条</span><select aria-label="每页条数"><option value="10">每页 10 条</option><option value="20">每页 20 条</option></select>
    <button ${page===1?'disabled':''}>上一页</button><span>${page} / ${last}</span><button ${page===last?'disabled':''}>下一页</button>`
  const selector=$('pages').querySelector('select')
  selector.value=size
  selector.onchange=()=>{size=Number(selector.value);page=1;render()}
  $('pages').querySelectorAll('button').forEach((b,i)=>b.onclick=()=>{page+=i?1:-1;render()})
}
$('filters').onclick=e=>{if(e.target.dataset.filter)byFilter(e.target.dataset.filter)}
$('navigation').onclick=e=>{const b=e.target.closest('button');if(b)navigate(b.dataset.section)}
const blobs=new Map()
function source(key){
  if(!blobs.has(key)) blobs.set(key,fetch('/api/food/images/'+encodeURIComponent(key),{headers:{Authorization:'Bearer '+token}})
    .then(r=>{if(!r.ok)throw Error('图片暂不可用');return r.blob()}).then(blob=>URL.createObjectURL(blob))
    .catch(e=>{blobs.delete(key);throw e}))
  return blobs.get(key)
}
function pictures(container){
  container.querySelectorAll('img[data-key]').forEach(async img=>{
    try{img.src=await source(img.dataset.key)}catch{img.alt='无图'}
  })
}
function gallery(keys){
  let index=0,sequence=0
  async function draw(){
    const seq=++sequence
    $('original').removeAttribute('src')
    $('index').textContent=(index+1)+' / '+keys.length
    $('prev').disabled=index===0
    $('next').disabled=index===keys.length-1
    try{const url=await source(keys[index]);if(seq===sequence)$('original').src=url}
    catch{$('original').alt='图片暂不可用'}
  }
  $('prev').onclick=()=>{index--;draw()}
  $('next').onclick=()=>{index++;draw()}
  $('close').onclick=()=>$('viewer').close()
  $('viewer').showModal()
  draw()
}
$('list').onclick=e=>{
  const b=e.target.closest('button[data-act]')
  if(!b)return
  const r=find(section,b.closest('tr').dataset.id)
  const act=b.dataset.act
  if(act==='expand'){
    b.textContent=b.previousElementSibling.classList.toggle('open')?'收起':'展开全文'
  }else if(act==='photo')gallery(r.photos||[r.card_photo||r.cover||r.photo])
  else if(act==='detail')details(r)
  else if(!reviewing())edit(r,act==='toggle')
  else decide(r,act)
}
function modal(title,html,confirm,submit,danger=false){
  $('heading').textContent=title
  $('content').innerHTML=html
  $('content').scrollTop=0
  $('feedback').textContent=''
  $('submit').hidden=!submit
  $('submit').disabled=false
  $('submit').textContent=confirm
  $('submit').className=danger?'danger':'primary'
  $('cancel').textContent=submit?'取消':'关闭'
  $('cancel').onclick=()=>$('modal').close()
  $('modal').oncancel=e=>{if(busy)e.preventDefault()}
  $('action').onsubmit=async e=>{
    e.preventDefault()
    if(!submit||busy||$('submit').disabled)return
    busy=true
    $('cancel').disabled=$('submit').disabled=true
    try{
      await submit()
      $('modal').close()
      await load('已处理')
    }catch(err){$('feedback').textContent=err.message}
    finally{busy=false;$('cancel').disabled=$('submit').disabled=false}
  }
  $('modal').showModal()
}
function subject(r){
  return esc([r.nickname,...(r.photos?[r.name,r.stars+' 分']:[r.school_name,kinds[r.card_kind]])].join(' · '))
}
function details(r){
  const history=r.history?.length?r.history:r.reviewed_at?[{operator:'管理员',actor_id:r.reviewed_by,created_at:r.reviewed_at,state:r.state}]:[]
  modal(names[section]+'详情',`<strong>${subject(r)}</strong><p class="muted">提交时间　${time(r.created_at)}</p>
    ${r.photos?'<p class="quote">'+esc(r.content)+'</p>':''}${thumb(r.photos||[r.card_photo])}
    <h3>审核记录</h3>${history.map(h=>`<div class="history"><strong>${states[h.state]}</strong>　${esc(h.operator)} #${h.actor_id}　${time(h.created_at)}
    ${h.reason?'<p>驳回理由　'+esc(h.reason)+'</p>':''}</div>`).join('')||'待审核'}`,'',null)
  pictures($('content'))
  $('content').onclick=e=>{if(e.target.closest('.thumb'))gallery(r.photos||[r.card_photo])}
  $('modal').onclose=()=>{$('content').onclick=null;$('modal').onclose=null}
}
const presets={
  reviews:['内容与菜品无关','广告或引流','图片与菜品不符','辱骂或人身攻击','包含个人隐私','重复提交','其他'],
  cards:['照片模糊','证件边缘被裁切','证件类型选错','学校信息不符','证件已过期','无法确认在校身份','其他']
}
function decide(r,act){
  const review=section==='reviews',reject=act==='rejected'
  const verb={approved:'通过',rejected:'驳回',hidden:'隐藏',restored:'恢复显示'}[act]
  const title=verb+(review?'评价':'校园认证')
  const options=presets[section]
  let reason=''
  const summary=`<strong>${subject(r)}</strong>${review?'<div class="quote">原评价　'+esc(r.content)+'</div>':''}`
  modal(title,summary+(reject?`
    <h3>驳回理由 <small>（可多选）</small></h3>
    <div class="options">${options.map((o,i)=>`<label><input type="checkbox" value="${i}">${o}</label>`).join('')}</div>
    <h3><label for="extra">补充说明 <small id="optional">（选填）</small></label></h3>
    <textarea id="extra" rows="2" placeholder="请说明如何修改，勿填写手机号、学号等个人信息"></textarea>
    <h3 class="line">用户将看到 <span id="counter"></span></h3>
    <div id="preview" class="preview" aria-live="polite"></div>`:''),
    '确认'+verb,async()=>{
      if(reject&&!validate())throw Error($('feedback').textContent)
      if(review)await api('food/admin/review/'+r.id,{state:act,reason,version:r.version})
      else await api('admin/campus-verifications/'+r.id+'/review',{decision:act.toUpperCase(),reason})
    },reject)
  function validate(){
    const chosen=[...$('content').querySelectorAll('input:checked')].map(el=>options[el.value])
    const extra=$('extra').value.trim(),other=chosen.includes('其他')
    $('optional').textContent=other?'（必填）':'（选填）'
    const parts=chosen.filter(o=>o!=='其他').map(o=>o==='内容与菜品无关'?'评价内容与'+r.name+'无关':o==='图片与菜品不符'?'配图与菜品不符':o)
    reason=(parts.length?parts.join('，')+'。':'')+extra
    if(!review&&!extra&&parts.length)reason+='请上传完整、清晰的证件照片。'
    const len=Array.from(reason).length
    $('preview').textContent=reason||'请选择理由或填写说明'
    $('counter').textContent=len+' / 200'
    const error=!reason&&$('extra').value?'请填写有效说明':len>200?'已超出 '+(len-200)+' 字，请缩短理由':other&&!extra?'选择「其他」时请填写补充说明':/\d{8,}/.test(reason)?'请勿重复手机号、学号等个人信息':''
    $('feedback').textContent=error
    $('submit').disabled=busy||!!error||!reason
    return !!reason&&!error
  }
  if(reject){$('content').oninput=validate;validate();$('modal').onclose=()=>{$('content').oninput=null;$('modal').onclose=null}}
}
$('add').onclick=()=>edit({})
function edit(r,toggle=false){
  const dish=section==='dishes',hall=section==='halls'
  const verb=dish?(r.enabled?'下架':'上架'):(r.enabled?'停用':'启用')
  const label=names[section].replace('管理','')
  const input=(name,id,value='')=>`<label class="field">${name}<input id="${id}" value="${esc(value)}" required></label>`
  const parents=dish?data.windows:data.halls
  const parentId=dish?r.stall_id:r.canteen_id
  const options=parents.map(p=>{
    const h=dish&&find('halls',p.canteen_id)
    const off=!p.enabled||(dish&&!h?.enabled)
    return `<option value="${p.id}" ${p.id===parentId?'selected':off?'disabled':''}>${esc((dish?h.name+' · '+p.floor_label+' · ':'')+p.name)}${off?'（已停用）':''}</option>`
  }).join('')
  const fields=input(label+'名称','itemName',r.name)+(hall?input('位置','locationField',r.location):
    `<label class="field">所属${dish?'窗口':'食堂'}<select id="parentId" required><option value="">请选择</option>${options}</select></label>`+
    (dish?'':input('楼层','floor',r.floor_label)))+
    (dish||hall?`<label class="field">${dish?'菜品图片':'食堂封面'}（可选）<input id="picture" type="file" accept="image/png,image/jpeg"></label>`:'')
  modal(toggle?verb+label:(r.id?'编辑':'新增')+label,toggle?'确认'+verb+'「'+esc(r.name)+'」？':fields,toggle?'确认'+verb:'保存',async()=>{
    const item={enabled:toggle?!r.enabled:r.id?!!r.enabled:true,name:toggle?r.name:$('itemName').value.trim()}
    if(hall)item.location=toggle?r.location:$('locationField').value.trim()
    else if(dish)item.stall=toggle?r.stall_id:$('parentId').value
    else {
      item.hall=toggle?r.canteen_id:$('parentId').value
      item.floor=toggle?r.floor_label:$('floor').value.trim()
    }
    const file=$('picture')?.files[0]
    if(file){
      const form=new FormData()
      form.append('file',file)
      item.photo=(await api('food/images?purpose=COVER',form)).objectKey
    }
    await api('admin/catalog/'+section+'/'+(r.id||'new'),item)
  },toggle&&r.enabled)
}
