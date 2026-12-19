const $ = id => document.getElementById(id)
const names = ['校园认证','菜品评价','食堂封面','菜品管理']
const escapeText = s => String(s ?? '').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('"','&quot;')
let data, tab = 0
async function api(path, body) {
  const response = await fetch('/api/'+path, {
    method:body?'POST':'GET',
    headers:{'Content-Type':'application/json'},
    body:JSON.stringify(body)
  })
  const result = await response.json()
  if (response.status === 403 && data) location.reload()
  if (!response.ok || result.code !== 'OK') throw Error(result.message || '请求失败')
  return result.data
}
function error(e) { $('note').textContent=e.message }
$('login').onsubmit = async event => {
  event.preventDefault()
  try {
    await api('food/admin/login',{username:$('username').value.trim(),password:$('password').value})
    $('password').value=''
    await load()
  } catch(e) { error(e) }
}
async function logout() {
  try {
    await api('food/admin/logout',{})
    location.reload()
  } catch(e) { error(e) }
}
async function load(message='') {
  try {
    data=await api('food/admin')
    $('login').style.display='none'
    $('actions').hidden=false
    render(tab)
    $('note').textContent=message
  } catch(e) { error(e) }
}
function picture(src) {
  return src ? '<img src="'+escapeText(src)+'" onclick="preview(this)">' : '<div class="blank">暂无图片</div>'
}
function preview(img) {
  $('zoom').firstElementChild.src=img.src
  $('zoom').showModal()
}
function decisions(type,id,state) {
  const choices=state==='approved'?[['hidden','隐藏']]:state==='pending'?[['approved','通过'],['rejected','驳回']]:[]
  return choices.map(([key,title])=>`<button class="${key==='approved'?'primary':''}" onclick="decide('${type}',${id},'${key}')">${title}</button>`).join('')
}
function confirmAction(title,subject,needsReason,submit) {
  const box=$('confirmBox')
  $('question').textContent=title
  $('subject').textContent=subject
  $('reasonField').hidden=!needsReason
  $('reason').value=''
  $('warning').textContent=''
  $('accept').onclick=async () => {
    const reason=$('reason').value.trim()
    if (needsReason && !reason) {
      $('warning').textContent='请填写驳回理由，不能只输入空格'
      $('reason').focus()
      return
    }
    $('accept').disabled=true
    try {
      await submit(reason)
      box.close()
    } catch(e) { $('warning').textContent=e.message }
    finally { $('accept').disabled=false }
  }
  box.showModal()
}
function decide(type,id,state) {
  const campus=type==='campus'
  const item=(campus?data.cards:data.reviews).find(x=>x.id===id)
  const action={approved:'通过',rejected:'驳回',hidden:'隐藏'}[state]
  const subject=campus ? item.nickname+' · '+item.card_kind : item.nickname+' · '+item.name+' · '+item.stars+' 星'
  confirmAction('确认'+action+(campus?'校园认证':'评价')+'？',subject,state==='rejected',async reason=>{
    await api('food/admin/'+type+'/'+id,{state,reason})
    await load('已'+action+' · '+subject)
  })
}
function editor(item) {
  const dish=tab===3
  const options=data.windows.map(w=>`<option value="${w.id}" ${item.stall_id===w.id?'selected':''}>${escapeText(data.halls.find(h=>h.id===w.canteen_id).name)} · ${escapeText(w.name)}</option>`).join('')
  return picture(dish?item.photo:item.cover)+(dish?
    `<input aria-label="菜品名称" maxlength="32" value="${escapeText(item.name)}"><select aria-label="所属食堂和窗口">${options}</select><label><input type="checkbox" style="width:auto" ${item.enabled?'checked':''}>上架</label>`:
    `<b class="grow">${escapeText(item.name)}</b>`)+
    `<label>选图<input hidden type="file" accept="image/jpeg,image/png" onchange="choose(this)"></label><button class="primary" onclick="save(this.parentNode,'${dish?'dish':'hall'}',${item.id})">保存</button>`
}
async function choose(input) {
  const file=input.files[0]
  if (!file) return
  const row=input.closest('article')
  try {
    if (!['image/jpeg','image/png'].includes(file.type)) throw Error("请选择 JPG 或 PNG 图片")
    const img=await createImageBitmap(file)
    const canvas=document.createElement('canvas')
    const scale=Math.min(1,1200/Math.max(img.width,img.height))
    canvas.width=img.width*scale
    canvas.height=img.height*scale
    canvas.getContext('2d').drawImage(img,0,0,canvas.width,canvas.height)
    row.photo=canvas.toDataURL('image/jpeg',0.85)
    row.firstElementChild.outerHTML=picture(row.photo)
  } catch(e) { error(e) }
}
async function save(row,type,id) {
  try {
    const body={photo:row.photo}
    if (type==='dish') Object.assign(body,{name:row.querySelector('input').value,stall:Number(row.querySelector('select').value),enabled:row.querySelector('[type=checkbox]').checked})
    else if (!body.photo) throw Error('请先选择封面')
    const item=(type==='dish'?data.dishes:data.halls).find(x=>x.id===id)
    if (type==='dish') {
      body.name=body.name.trim()
      if (!body.name) throw Error('请填写菜品名称')
      if (!data.windows.some(w=>w.id===body.stall)) throw Error('请选择有效窗口')
    }
    const summary=type==='hall'?item.name+' · 更换封面':body.name+' · '+row.querySelector('select').selectedOptions[0].text+' · '+(body.enabled?'上架':'下架')
    confirmAction('确认保存修改？',summary,false,async()=>{
      await api('food/edit/'+type+'/'+id,body)
      Object.assign(item,body.photo?{[type==='hall'?'cover':'photo']:body.photo}:{})
      if(type==='dish') {
        Object.assign(item,{name:body.name,stall_id:body.stall,enabled:body.enabled})
        row.querySelector('input').value=body.name
        data.reviews.filter(r=>r.dish_id===id).forEach(r=>r.name=body.name)
      }
      row.photo=null
      $('note').textContent='已保存 · '+summary
    })
  } catch(e) { error(e) }
}
function render(index) {
  tab=index
  $('note').textContent=''
  $('tabs').innerHTML=names.map((name,i)=>`<button class="${i===tab?'active':''}" onclick="render(${i})">${name}</button>`).join('')
  const status={pending:'待审核',approved:'已通过',rejected:'已驳回',hidden:'已隐藏'}
  const items=[data.cards,data.reviews,data.halls,data.dishes][tab]
  $('summary').textContent=['待审核 '+items.length+' 条 · 点击证件可放大','待审核 '+items.filter(r=>r.state==='pending').length+' 条 · 共 '+items.length+' 条','共 '+items.length+' 个食堂 · 选图后请保存','共 '+items.length+' 道菜 · 修改名称、窗口或上架状态后请保存'][tab]
  $('rows').innerHTML=items.map(r=>{
    let html
    if(tab===0) html=picture(r.card_photo)+`<div class="grow"><b>${escapeText(r.nickname)}</b>　<span class="badge pending">待审核</span><br>${escapeText(r.card_kind)} · 用户 #${r.id}</div>`+decisions('campus',r.id,'pending')
    else if(tab===1) html=`<div class="grow"><b>${escapeText(r.name)} · ${r.stars} 星</b>　${escapeText(r.nickname)}　<span class="badge ${escapeText(r.state)}">${status[r.state]}</span><p>${escapeText(r.content)}</p>${r.reason?'<p class="reason">驳回理由：'+escapeText(r.reason)+'</p>':''}${JSON.parse(r.photos).map(picture).join(' ')}</div>`+decisions('review',r.id,r.state)
    else html=editor(r)
    return '<article>'+html+'</article>'
  }).join('') || '<article>暂无记录</article>'
}
