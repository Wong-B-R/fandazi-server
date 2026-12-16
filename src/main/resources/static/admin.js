const $ = id => document.getElementById(id)
const names = ['校园认证','菜品评价','食堂封面','菜品管理']
const escapeText = s => String(s ?? '').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('"','&quot;')
let data, tab = 0, token = ''
async function api(path, body) {
  const response = await fetch('/api/'+path, {
    method:body?'POST':'GET',
    headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},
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
    token=(await api('food/admin/login',{username:$('username').value.trim(),password:$('password').value})).token
    $('password').value=''
    await load()
  } catch(e) { error(e) }
}
async function logout() {
  try {
    token=''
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
  if(src && !src.startsWith('data:image/')) return '<img data-key="'+escapeText(src)+'" alt="加载中" onclick="preview(this)">'

  return src ? '<img src="'+escapeText(src)+'" onclick="preview(this)">' : '<div class="blank">暂无图片</div>'
}
function preview(img) {
  $('zoom').firstElementChild.src=img.src
  $('zoom').showModal()
}
function decisions(type,id,state) {
  const choices=state==='approved'?[['hidden','隐藏']]:state==='pending'?[['approved','通过'],['rejected','驳回']]:[]
  return choices.map(([key,title])=>`<button class="${key==='approved'?'primary':''}" onclick="decide('${type}','${id}','${key}')">${title}</button>`).join('')
}
async function decide(type,id,state) {
  try {
    if(type==='campus') await api('admin/campus-verifications/'+id+'/review',{decision:state.toUpperCase()})
    else await api('food/admin/review/'+id,{state})
    await load('审核已更新')
  } catch(e) { error(e) }
}
function editor(item) {
  const dish=tab===3
  const options=data.windows.map(w=>`<option value="${w.id}" ${item.stall_id===w.id?'selected':''}>${escapeText(data.halls.find(h=>h.id===w.canteen_id).name)} · ${escapeText(w.name)}</option>`).join('')
  return picture(dish?item.photo:item.cover)+(dish?
    `<input maxlength="32" value="${escapeText(item.name)}"><select>${options}</select><label><input type="checkbox" style="width:auto" ${item.enabled?'checked':''}>上架</label>`:
    `<b class="grow">${escapeText(item.name)}</b>`)+
    `<label>选图<input hidden type="file" accept="image/jpeg,image/png" onchange="choose(this)"></label><button class="primary" onclick="save(this.parentNode,'${dish?'dish':'hall'}','${item.id}')">保存</button>`
}
async function choose(input) {
  const file=input.files[0]
  if (!file) return
  const row=input.closest('article')
  try {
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
    const body={}
    if(row.photo) {
      const form=new FormData()
      form.append('purpose','COVER')
      form.append('file',await (await fetch(row.photo)).blob(),'cover.jpg')
      const response=await fetch('/api/food/images',{method:'POST',headers:{Authorization:'Bearer '+token},body:form})
      const result=await response.json()
      if(!response.ok || result.code!=='OK') throw Error(result.message || '上传失败')
      body.photo=result.data.objectKey
    }
    if (type==='dish') Object.assign(body,{name:row.querySelector('input').value,stall:row.querySelector('select').value,enabled:row.querySelector('[type=checkbox]').checked})
    else if (!body.photo) throw Error('请先选择封面')
    await api('food/edit/'+type+'/'+id,body)
    row.photo=null
    await load('已保存')
  } catch(e) { error(e) }
}
const urls=[]
function render(index) {
  urls.splice(0).forEach(url=>URL.revokeObjectURL(url))

  tab=index
  $('note').textContent=''
  $('tabs').innerHTML=names.map((name,i)=>`<button class="${i===tab?'active':''}" onclick="render(${i})">${name}</button>`).join('')
  const status={pending:'待审核',approved:'已通过',rejected:'已驳回',hidden:'已隐藏'}
  const items=[data.cards,data.reviews,data.halls,data.dishes][tab]
  $('rows').innerHTML=items.map(r=>{
    let html
    if(tab===0) html=picture(r.card_photo)+`<div class="grow"><b>${escapeText(r.nickname)}</b><br>${escapeText(r.school_name)+' · '+(r.card_kind==='STUDENT_ID'?'学生证':'校园卡')}</div>`+decisions('campus',r.id,'pending')
    else if(tab===1) html=`<div class="grow"><b>${escapeText(r.name)} · ${r.stars} 星</b>　${escapeText(r.nickname)}　<small>${status[r.state]}</small><p>${escapeText(r.content)}</p>${r.photos.map(picture).join(' ')}</div>`+decisions('review',r.id,r.state)
    else html=editor(r)
    return '<article>'+html+'</article>'
  }).join('') || '<article>暂无记录</article>'

  for(const img of document.querySelectorAll('img[data-key]')) {
    fetch('/api/food/images/'+encodeURIComponent(img.dataset.key),{headers:{Authorization:'Bearer '+token}})
      .then(res=>{if(!res.ok)throw Error(); return res.blob()})
      .then(blob=>{if(img.isConnected){img.src=URL.createObjectURL(blob);urls.push(img.src)}})
      .catch(()=>{img.alt='图片不可用'})
  }
}
