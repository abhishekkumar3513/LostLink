import { expect, test, type APIRequestContext } from '@playwright/test'
import { randomUUID } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { backpack, capture } from './portfolio'

const origin = process.env.WEB_ORIGIN || 'http://localhost:3000'
const api = origin + '/api/v1'
const inbox = process.env.MAIL_ORIGIN || 'http://127.0.0.1:8025'

async function member(request: APIRequestContext, email='phase3-' + randomUUID() + '@example.test') {
  const password = randomUUID()
  const call = async (path: string, data: object) => {
    const csrf = await (await request.get(api + '/auth/csrf')).json()
    return request.post(api + '/auth/' + path, { data, headers: { 'X-XSRF-TOKEN': csrf.token } })
  }
  expect((await call('register', {email, password, displayName: 'Report Tester'})).status()).toBe(202)
  const list = await (await request.get(inbox + '/api/v1/search?query=to:' + encodeURIComponent(email))).json()
  const body = await (await request.get(inbox + '/api/v1/message/' + list.messages[0].ID)).json()
  const token = body.Text.match(/verify#([\w-]+)/)[1]
  expect((await call('verify', {token})).status()).toBe(204)
  const login = await call('login', {email,password})
  expect(login.status()).toBe(200)
  return { Authorization: 'Bearer ' + (await login.json()).accessToken }
}

test('report lifecycle, photos, spatial search and member isolation', async ({ page, request }) => {
  test.setTimeout(150000)
  page.setDefaultTimeout(12000)
  const owner = await member(page.request)
  const other = await member(request)
  const name = 'Test backpack ' + randomUUID().slice(0,8)
  const secret = randomUUID()
  await page.setViewportSize({width:390,height:844})
  await page.goto(origin + '/dashboard')
  await expect(page.getByText('Your first report will appear here')).toBeVisible()
  await page.getByText('Report lost').click()
  await page.getByLabel('Item title').fill(name)
  await page.getByRole('combobox', {name:'Category',exact:true}).selectOption('Bags')
  await page.getByLabel('Public description').fill('Fictional item for the local integration suite')
  await page.getByLabel('Brand').fill('Example')
  await page.getByLabel('Colour').fill('Navy')
  await page.getByLabel('Area or landmark').fill('Central library')
  await page.getByLabel('Latitude').fill('12.97162')
  await page.getByLabel('Longitude').fill('77.59461')
  await page.getByLabel('Private identifying details').fill(secret)
  const bytes = Buffer.from(await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = 320
    canvas.height = 240
    const ctx = canvas.getContext('2d')!
    ctx.fillStyle = '#3449ba'
    ctx.fillRect(0,0,320,240)
    ctx.fillStyle = 'white'
    ctx.font = 'bold 23px sans-serif'
    ctx.fillText('Test photo', 90, 130)
    return canvas.toDataURL().split(',')[1]
  }), 'base64')
  const file = { name:'test.png', mimeType:'image/png', buffer:bytes }
  await page.getByLabel('Add photos').setInputFiles([file, {...file,name:'second.png'}])
  expect(await page.locator('form :invalid').evaluateAll(els => els.map(el => el.getAttribute('name')))).toEqual([])
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
  const submitted = page.waitForResponse(r => r.url() === api + '/items' && r.request().method() === 'POST')
  await page.getByText('Publish report').click()
  const response = await submitted
  expect(response.status()).toBe(201)
  const detail = await response.json()
  expect(detail.privateDetails).toBe(secret)
  const {id,photos} = detail.item
  expect(photos.length).toBe(2)
  expect(detail.item.lat).toBe(12.97)
  expect(detail.item.lng).toBe(77.59)
  await expect(page.getByRole('heading',{name:name})).toBeVisible()
  if (process.env.REPORT_CAPTURE) await page.screenshot({path:'../.local/detail-mobile.png',fullPage:true})
  await expect.poll(() => page.locator('.gallery img').evaluateAll(imgs => (imgs[0] as HTMLImageElement)?.naturalWidth)).toBe(320)
  const url = api + '/items/' + id
  const media = api + '/media/' + photos[0]
  const read = async (url: string) => request.get(url,{ headers: other })
  const visible = await (await read(url)).json()
  expect(visible.privateDetails).toBeNull()
  expect(visible.item.mine).toBe(false)
  expect(JSON.stringify(visible)).not.toContain(secret)
  expect((await read(media)).headers()['content-type']).toContain('image/jpeg')
  expect((await request.get(media)).status()).toBe(401)
  const storage = process.env.MINIO_ORIGIN || 'http://127.0.0.1:9000'
  expect((await request.get(storage + '/lostlink-private/' + photos[0])).status()).toBe(403)
  expect((await request.post(url + '/status', { headers:other, data:{status:'CLOSED',version:0} })).status()).toBe(403)
  const nearby = api + '/search?q=' + encodeURIComponent(name) + '&lat=12.97&lng=77.59&radiusKm=1&sort=NEAREST&kind=LOST&category=Bags&brand=example&colour=navy'
  const hits = await (await read(nearby)).json()
  expect(hits.items.map((r: {id:string}) => r.id)).toEqual([id])
  expect(hits.items[0].distanceKm).toBeLessThan(0.01)
  expect((await (await read(nearby.replace('12.97','13.50'))).json()).items).toHaveLength(0)
  expect((await read(api + '/search?radiusKm=8')).status()).toBe(400)
  expect((await (await read(api + '/search?q=' + secret)).json()).items).toHaveLength(0)
  expect((await read(url + '/matches')).status()).toBe(403)
  expect((await request.post(url + '/matches/refresh',{headers:other})).status()).toBe(403)
  const counterpart = {kind:'FOUND', title:'Navy backpack', category:'Bags', brand:'Example', colour:'Navy',
    description:'Fictional item for the local integration suite', area:'Central library', lat:12.97, lng:77.59,
    occurredAt:new Date(Date.now()-60000).toISOString(), retain:[], version:0 }
  const paired = await request.post(api+'/items',{headers:other,multipart:{images:file,
    report:{name:'report.json', mimeType:'application/json', buffer:Buffer.from(JSON.stringify(counterpart))}}})
  expect(paired.status()).toBe(201)
  const partner = (await paired.json()).item.id
  const partnerUrl = api+'/items/'+partner
  try {
    const results = async () => (await (await request.get(url+'/matches',{headers:owner})).json())
    await expect.poll(async () => (await results()).matches[0]?.item.id,{timeout:45000}).toBe(partner)
    const ranked = await results()
    expect(JSON.stringify(ranked)).not.toContain(secret)
    expect(ranked.matches[0].rank).toBe(1)
    expect(ranked.matches[0].evidence.components.image).toBeGreaterThan(.99)
    expect(ranked.matches[0].evidence.score).toBeGreaterThan(.8)
    expect((await (await read(partnerUrl+'/matches')).json()).matches[0].item.id).toBe(id)
    await page.getByText('View potential matches').click()
    await expect(page.getByText('Why this report?')).toBeVisible()
    await page.getByRole('button',{name:'Same item',exact:true}).click()
    await expect(page.getByText('Saved · Same item')).toBeVisible()
    await expect(page.locator('.comparisons .gallery img')).toHaveCount(2)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
    const refreshed = page.waitForResponse(r => r.url() === url+'/matches/refresh')
    await page.getByText('Refresh matches').click()
    expect((await refreshed).status()).toBe(202)
    await expect.poll(async () => (await results()).job.state,{timeout:45000}).toBe('DONE')
    if (process.env.REPORT_CAPTURE) {
      await page.setViewportSize({width:1366,height:900})
      await page.screenshot({path:'../.local/matches.png',fullPage:true})
      await page.setViewportSize({width:390,height:844})
    }
    await page.getByText('Back to report').click()
    await page.goto(origin+'/explore')
    await page.getByRole('button',{name:'Search along a route'}).click()
    for (const [stop,lng] of [[1,77.49],[2,77.69]]) {
      await page.getByLabel('Stop '+stop+' latitude').fill('12.97')
      await page.getByLabel('Stop '+stop+' longitude').fill(String(lng))
    }
    const corridor=page.waitForResponse(r=>r.url()===api+'/search/route')
    await page.getByRole('button',{name:'Find along route'}).click()
    const response=await corridor
    expect(response.status()).toBe(200)
    expect(response.headers()['cache-control']).toContain('no-store')
    await expect(page.getByText('Navy backpack',{exact:true})).toBeVisible()
    expect(page.url()).toBe(origin+'/explore')
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
    await page.getByRole('button',{name:'Clear route and return to Explore'}).click()
    await expect(page.getByLabel('Stop 1 latitude')).toHaveCount(0)
    await page.goto(origin+'/reports/'+id)
  } finally {
    expect((await request.post(partnerUrl+'/status',{headers:other,data:{status:'CLOSED',version:0}})).status()).toBe(200)
  }
  expect((await (await request.get(url+'/matches',{headers:owner})).json()).matches
    .some((pair:{item:{id:string}}) => pair.item.id===partner)).toBe(false)
  await page.getByText('Edit report').click()
  await page.getByLabel('Item title').fill(name + ' updated')
  await page.getByLabel('Remove saved photo').last().click()
  await page.getByText('Save report').click()
  await expect(page.getByRole('heading',{name:name + ' updated'})).toBeVisible()
  expect((await read(api + '/media/' + photos[1])).status()).toBe(404)
  expect((await request.post(url + '/status', { headers:owner, data:{status:'CLOSED',version:0} })).status()).toBe(412)
  await page.getByRole('link',{name:'Explore', exact:true}).click()
  await page.getByLabel('Search reports').fill(name)
  await page.getByRole('button',{name:'Search',exact:true}).click()
  await page.getByRole('button',{name:'Map',exact:true}).click()
  await expect(page.locator('.map-dot')).toHaveCount(1)
  if (process.env.REPORT_CAPTURE) {
    await page.setViewportSize({width:1366,height:900})
    await page.waitForFunction(() => {
      const tiles = document.querySelectorAll<HTMLImageElement>('.map-results .leaflet-tile')
      return tiles.length >= 10 && [...tiles].every(t => t.complete)
    })
    await page.locator('.map-results .area-map').scrollIntoViewIfNeeded()
    await page.screenshot({path:'../.local/explore.png',fullPage:true})
    await page.setViewportSize({width:390,height:844})
  }
  await page.locator('.map-dot').click()
  await expect(page.locator('.leaflet-popup-content')).toContainText(name)
  await page.locator('.report-card').first().click()
  await page.getByText('Withdraw',{exact:true}).click()
  await page.getByText('Confirm withdrawal').click()
  await expect(page.getByText('WITHDRAWN',{exact:true})).toBeVisible()
  expect((await read(url)).status()).toBe(404)
  expect((await read(media)).status()).toBe(404)
  expect((await (await read(nearby)).json()).items).toHaveLength(0)
  expect((await request.get(media,{headers:owner})).status()).toBe(200)
  const report = { kind:'FOUND', title:name, category:'Bags', description:'Integration fixture',
    area:'Central library', lat:12.97, lng:77.59, occurredAt:new Date(Date.now()-60000).toISOString(),
    retain:[], version:0 }
  const json = { name:'report.json', mimeType:'application/json', buffer:Buffer.from(JSON.stringify(report)) }
  const invalid = await request.post(api+'/items',{headers:other,multipart:{report:json,images:{...file,buffer:Buffer.from('invalid')}}})
  expect(invalid.status()).toBe(415)
  const created = await request.post(api+'/items',{headers:other,multipart:{report:json}})
  expect(created.status()).toBe(201)
  const found = (await created.json()).item
  expect(found.kind).toBe('FOUND')
  expect((await request.post(api+'/items/'+found.id+'/status',{headers:other,data:{status:'CLOSED',version:0}})).status()).toBe(200)
  expect((await request.post(api+'/users/me/photo',{headers:other,multipart:{image:file}})).status()).toBe(204)
  const [avatar] = await (await read(api+'/users/me/photo')).json()
  expect((await read(api+'/media/'+avatar)).status()).toBe(200)
  expect((await request.get(api+'/media/'+avatar,{headers:owner})).status()).toBe(404)
})

test('private claim, proof, approval, one-time return and recovery history',async ({browser,page,request})=>{
  test.setTimeout(200000)
  const email='recovery-'+randomUUID()+'@example.test'
  const claimant=await member(page.request,email)
  const other=await member(request)
  const finderPage=await browser.newPage()
  const finder=await member(finderPage.request)
  const portfolio=process.env.PORTFOLIO_CAPTURE==='1'
  const title=portfolio?'Navy canvas backpack':'Canvas bag '+randomUUID().slice(0,8)
  if (portfolio) {
    await page.setViewportSize({width:1440,height:960})
    await page.goto(origin)
    await expect(page.getByText('Online',{exact:true})).toHaveCount(3)
    await capture(page,'home')
  }
  const photo=Buffer.from(await page.evaluate(()=>{
    const c=document.createElement('canvas')
    c.width=c.height=200
    c.getContext('2d')!.fillText('Fictional receipt',20,90)
    return c.toDataURL().split(',')[1]
  }),'base64')
  async function publish(kind:string,headers:typeof finder) {
    const report={kind,title,category:'Bags',description:'Blue canvas laptop bag',area:'Library',
      lat:12.97,lng:77.59,occurredAt:new Date(Date.now()-60000).toISOString(),retain:[],version:0}
    if (portfolio) Object.assign(report,kind==='FOUND' ? {
      area:'Central Library',colour:'Navy',title,description:'Blue backpack with a mountain patch. Found near the reading room.'
    } : {
      area:'Library entrance',colour:'Navy',title:'Blue campus backpack',description:'Navy canvas backpack with a tan base and a front zip pocket.',
      occurredAt:new Date(Date.now()-3600000).toISOString(),lng:77.58
    })
    const result=await request.post(api+'/items',{headers,multipart:{
      report:{name:'report.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(report))},
      images:{name:'bag.png',mimeType:'image/png',buffer:portfolio?await backpack(page,kind==='FOUND'):photo}}})
    expect(result.status()).toBe(201)
    return (await result.json()).item.id as string
  }
  const lost=await publish('LOST',claimant)
  const found=await publish('FOUND',finder)
  const url=api+'/items/'+found
  const privateAnswer='Hidden initials '+randomUUID()
  const action=(id:string,headers:typeof finder,data:object)=>request.post(api+'/claims/'+id+'/actions',
    {headers:{...headers,'Idempotency-Key':randomUUID()},data})
  try {
    await page.setViewportSize({width:390,height:844})
    await page.goto(origin+'/reports/'+lost+'/matches')
    await expect(page.getByText('Why this report?')).toBeVisible({timeout:50000})
    const notices=await request.get(api+'/notifications',{headers:claimant})
    expect((await notices.json()).some((n:{kind:string;target:string})=>n.kind==='MATCH' && n.target===lost)).toBe(true)
    if (portfolio) {
      await page.setViewportSize({width:1340,height:980})
      await expect(page.locator('.comparisons .gallery img')).toHaveCount(2)
      await page.locator('.comparisons .gallery img').evaluateAll(images=>Promise.all(images.map(img=>(img as HTMLImageElement).decode())))
      await expect(page.locator('.notice-toast')).toHaveCount(0,{timeout:12000})
      const height=await page.locator('.comparisons').evaluate(el=>Math.ceil(el.getBoundingClientRect().bottom)+12)
      await page.setViewportSize({width:1340,height})
      await capture(page,'comparison')
      await page.setViewportSize({width:390,height:844})
      await page.goto(origin+'/notifications')
      await expect(page.getByText('Potential match detected',{exact:true})).toBeVisible()
      await capture(page,'notification')
      await page.goto(origin+'/reports/'+lost+'/matches')
    }
    await page.getByText('Claim this item').click({timeout:50000})
    await page.getByLabel('How can you identify').fill('The handle has a blue repair stitch')
    await page.getByLabel('What hidden').fill(privateAnswer)
    await page.getByLabel('Receipt or proof').setInputFiles({name:'proof.png',mimeType:'image/png',buffer:photo})
    await expect(page.locator('select[name=lost]')).toHaveValue(lost)
    const saving=page.waitForResponse(r=>r.url()===url+'/claims')
    await page.getByText('Submit claim').click()
    const saved=await saving
    expect(saved.status()).toBe(201)
    const id=(await saved.json()).claimId
    const path=api+'/claims/'+id
    await expect(page.getByText('Private verification')).toBeVisible()
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
    expect((await request.get(path,{headers:other})).status()).toBe(404)
    expect((await request.get(path+'/proof',{headers:other})).status()).toBe(404)
    expect((await request.get(path+'/proof')).status()).toBe(401)
    expect((await request.get(path+'/proof',{headers:claimant})).headers()['cache-control']).toContain('no-store')
    expect(await (await request.get(api+'/claims',{headers:finder})).text()).not.toContain(privateAnswer)
    expect((await action(id,claimant,{action:'APPROVE',version:0})).status()).toBe(403)
    const second=await request.post(url+'/claims',{headers:{...other,'Idempotency-Key':randomUUID()},multipart:{
      claim:{name:'claim.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify({details:'Another bag',answer:'Another answer'}))}}})
    expect(second.status()).toBe(201)
    const rival=(await second.json()).claimId
    await finderPage.goto(origin+'/claims/'+id)
    await expect(finderPage.getByText(privateAnswer)).toBeVisible()
    await finderPage.getByText('View private proof').click()
    await expect(finderPage.getByAltText('Private ownership proof')).toBeVisible()
    await finderPage.getByText('Start review').click()
    await finderPage.getByText('Approve claim').click()
    await finderPage.getByRole('button',{name:'Confirm approve'}).click()
    await expect(finderPage.getByLabel('Handover code')).toBeVisible({timeout:15000})
    expect((await request.get(url,{headers:other})).status()).toBe(404)
    expect((await action(id,claimant,{action:'RESEND',version:2})).status()).toBe(429)
    const messages=await (await request.get(inbox+'/api/v1/search?query=to:'+encodeURIComponent(email))).json()
    const mail=messages.messages.find((m:{Subject:string})=>m.Subject==='LostLink handover code')
    const body=await (await request.get(inbox+'/api/v1/message/'+mail.ID)).json()
    const code=body.Text.match(/Handover code: (\d{8})/)[1]
    await finderPage.getByLabel('Handover code').fill(code==='00000000'?'11111111':'00000000')
    await finderPage.getByText('Confirm return').click()
    await expect(finderPage.getByRole('alert')).toContainText('Incorrect code')
    await finderPage.getByLabel('Handover code').fill(code)
    await finderPage.getByText('Confirm return').click()
    await expect(finderPage.getByText('Item returned')).toBeVisible()
    expect((await action(id,finder,{action:'HANDOVER',version:2,code})).status()).toBe(409)
    expect((await (await request.get(url,{headers:finder})).json()).item.status).toBe('RECOVERED')
    expect((await (await request.get(api+'/items/'+lost,{headers:claimant})).json()).item.status).toBe('RECOVERED')
    expect((await (await request.get(api+'/claims/'+rival,{headers:other})).json()).claim.status).toBe('REJECTED')
    await page.goto(origin+'/claims?recovered=true')
    await page.getByText(title).click()
    await expect(page.getByText('Chain of custody')).toBeVisible()
    await expect(page.getByText('Returned',{exact:true})).toHaveCount(1)
    if (portfolio) await capture(page,'custody','.claim-grid aside')
    if (process.env.CLAIM_CAPTURE) await page.screenshot({path:'../.local/claim6.png',fullPage:true})
  } finally {
    for (const [id,headers] of [[found,finder],[lost,claimant]] as const) {
      const itemUrl=api+'/items/'+id
      const item=(await (await request.get(itemUrl,{headers})).json()).item
      if (item?.status==='ACTIVE') await request.post(itemUrl+'/status',{headers,data:{status:'WITHDRAWN',version:item.version}})
    }
    await finderPage.close()
  }
})

test('private conversation, live notifications, moderation and preferences',async ({browser,page,request})=>{
  test.setTimeout(200000)
  await page.setViewportSize({width:390,height:844})
  const sender=await member(page.request)
  const outside=await member(request)
  const receiverPage=await browser.newPage()
  const email='messages-'+randomUUID()+'@example.test'
  const receiver=await member(receiverPage.request,email)
  const report={kind:'FOUND',title:'Blue notebook',category:'Books',description:'Pocket size notebook',
    area:'Library',lat:12.97,lng:77.59,occurredAt:new Date(Date.now()-60000).toISOString(),retain:[],version:0}
  const part=(data:object)=>({name:'part.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(data))})
  const created=await request.post(api+'/items',{headers:receiver,multipart:{report:part(report)}})
  expect(created.status()).toBe(201)
  const found=(await created.json()).item.id
  const item=api+'/items/'+found
  const get=async (path:string,headers=receiver)=>(await request.get(api+path,{headers})).json()
  try {
    await receiverPage.goto(origin+'/notifications')
    await receiverPage.getByLabel('New messages',{exact:true}).click()
    await expect(receiverPage.getByText('Preferences saved')).toBeVisible()
    await expect(receiverPage.getByLabel('New messages',{exact:true})).toBeChecked()
    expect((await get('/notifications/preferences')).messages).toBe(true)
    expect((await request.post(item+'/expiry',{headers:outside,data:{days:1}})).status()).toBe(404)
    expect((await request.post(item+'/expiry',{headers:receiver,data:{days:1}})).status()).toBe(200)
    const claim=await request.post(item+'/claims',{headers:{...sender,'Idempotency-Key':randomUUID()},
      multipart:{claim:part({details:'Printed endpapers',answer:'Gold ribbon'})}})
    expect(claim.status()).toBe(201)
    const id=(await claim.json()).claimId
    const path='/conversations/'+id
    await expect(receiverPage.getByText('New ownership claim')).toBeVisible({timeout:14000})
    const alert=(await get('/notifications')).find((a:{kind:string})=>a.kind==='SUBMITTED')
    expect((await request.post(api+'/notifications/'+alert.id+'/read',{headers:outside})).status()).toBe(404)
    expect((await request.get(api+path+'/messages',{headers:outside})).status()).toBe(404)
    const forbidden=await receiverPage.evaluate(({id,auth})=>new Promise<string>(resolve=>{
      const ws=new WebSocket(location.origin.replace(/^http/,'ws')+'/ws',['v12.stomp'])
      let authenticated=false
      ws.onopen=()=>ws.send('CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:'+auth+'\n\n\0')
      ws.onmessage=e=>{
        if (String(e.data).startsWith('CONNECTED')) {
          authenticated=true
          ws.send('SUBSCRIBE\nid:illegal\ndestination:/user/queue/chat/'+id+'\n\n\0')
        } else if (String(e.data).startsWith('ERROR')) resolve(authenticated?'denied':'unauthenticated')
      }
      ws.onclose=()=>resolve(authenticated?'denied':'unauthenticated')
      setTimeout(()=>{resolve('timeout');ws.close()},6000)
    }),{id,auth:outside.Authorization})
    expect(forbidden).toBe('denied')
    await page.goto(origin+'/messages/'+id)
    await expect(page.getByText('Live',{exact:true})).toBeVisible({timeout:12000})
    const text='Can we meet by the library desk?'
    await page.getByLabel('Message',{exact:true}).fill(text)
    await page.getByRole('button',{name:'Send message'}).click()
    await expect(page.getByText(text)).toBeVisible()
    await expect(receiverPage.getByText('New private message',{exact:true})).toBeVisible({timeout:12000})
    expect((await get('/notifications/counts')).messages).toBe(1)
    const mails=async()=> (await (await request.get(inbox+'/api/v1/search?query=to:'+encodeURIComponent(email))).json()).messages
    await expect.poll(async()=> (await mails()).some((m:{Subject:string})=>m.Subject.includes('New private message')),{timeout:15000}).toBe(true)
    await receiverPage.getByText('New private message',{exact:true}).click()
    await expect(receiverPage.getByText(text)).toBeVisible()
    await expect(page.locator('.own small')).toContainText('Read',{timeout:12000})
    await receiverPage.getByLabel('Message',{exact:true}).fill('Yes, at the main entrance.')
    await receiverPage.getByRole('button',{name:'Send message'}).click()
    await expect(page.getByText('Yes, at the main entrance.')).toBeVisible({timeout:8000})
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
    if (process.env.CHAT_CAPTURE) await page.screenshot({path:'../.local/chat7.png',fullPage:true})
    await page.getByText('Report conversation').click()
    await page.getByLabel('Reason for reporting').fill('Fictional moderation fixture')
    await page.getByText('Submit report').click()
    await expect(page.getByText('Report recorded')).toBeVisible()
    await page.getByText('Block user',{exact:true}).click()
    await expect(page.getByText('Unblock user')).toBeVisible()
    expect((await request.post(api+path+'/messages',{headers:receiver,data:{clientId:randomUUID(),body:'Blocked'}})).status()).toBe(403)
    await page.getByText('Unblock user').click()
    await expect(page.getByText('Block user',{exact:true})).toBeVisible()
    await expect.poll(async()=> (await get('/notifications')).some((a:{kind:string})=>a.kind==='EXPIRING'),{timeout:40000}).toBe(true)
    await receiverPage.goto(origin+'/notifications')
    await receiverPage.getByLabel('New messages',{exact:true}).click()
    await expect(receiverPage.getByText('Preferences saved')).toBeVisible()
    await expect(receiverPage.getByLabel('New messages',{exact:true})).not.toBeChecked()
    const msg={clientId:randomUUID(),body:'After preferences changed'}
    for (let i=0;i<2;i++) expect((await request.post(api+path+'/messages',{headers:sender,data:msg})).status()).toBe(200)
    expect((await get(path+'/messages')).filter((m:{body:string})=>m.body===msg.body)).toHaveLength(1)
    expect((await request.post(api+path+'/messages',{headers:sender,data:{...msg,body:'Changed'}})).status()).toBe(409)
    await expect(receiverPage.getByText('New private message',{exact:true})).toHaveCount(2,{timeout:12000})
    await receiverPage.getByText('Mark all read').click()
    await expect.poll(async()=> (await get('/notifications/counts')).alerts).toBe(0)
    expect((await mails()).filter((m:{Subject:string})=>m.Subject.includes('New private message'))).toHaveLength(1)
    const clientId=randomUUID()
    const result=await page.evaluate(({id,auth,clientId})=>new Promise<string>(resolve=>{
      const ws=new WebSocket(location.origin.replace(/^http/,'ws')+'/ws',['v12.stomp'])
      const timer=setTimeout(()=>{resolve('timeout');ws.close()},10000)
      ws.onopen=()=>ws.send('CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:'+auth+'\n\n\0')
      ws.onmessage=e=>{
        const frame=String(e.data)
        if (frame.startsWith('CONNECTED')) {
          ws.send('SUBSCRIBE\nid:room\ndestination:/user/queue/chat/'+id+'\n\n\0')
          ws.send('SEND\ndestination:/app/chat/'+id+'\ncontent-type:application/json\n\n'+
            JSON.stringify({clientId,body:'Sent via STOMP'})+'\0')
        } else if (frame.startsWith('MESSAGE') || frame.startsWith('ERROR')) {
          clearTimeout(timer)
          resolve(frame.startsWith('MESSAGE')?'received':'denied')
          ws.close()
        }
      }
    }),{id,auth:sender.Authorization,clientId})
    expect(result).toBe('received')
    expect((await get(path+'/messages')).filter((m:{body:string})=>m.body==='Sent via STOMP')).toHaveLength(1)
  } finally {
    await request.post(item+'/status',{headers:receiver,data:{status:'WITHDRAWN',version:0}})
    await receiverPage.close()
  }
})

// Opt in only on the local development stack. Never run against a shared deployment.
test('organization application and collection desk on mobile', async ({page})=>{
  test.setTimeout(90000)
  const headers=await member(page.request)
  await page.setViewportSize({width:390,height:844})
  await page.goto(origin+'/dashboard')
  await page.getByRole('link',{name:'Organizations & desks'}).click()
  const name='Campus '+randomUUID()
  await page.getByLabel('Organization name').fill(name)
  await page.getByRole('button',{name:'Request approval'}).click()
  await expect(page.getByText(name)).toBeVisible()
  await expect(page.getByText('PENDING · ADMIN')).toBeVisible()
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true)
  const mine=(await (await page.request.get(api+'/organizations',{headers})).json()).mine[0]
  expect((await page.request.get(api+'/organizations/'+mine.id,{headers})).status()).toBe(404)
  expect((await page.request.get(api+'/admin/overview',{headers})).status()).toBe(403)
  if (process.env.DESK_FIXTURE!=='1') return
  expect(new URL(origin).hostname).toMatch(/^(localhost|127\.0\.0\.1)$/)
  expect(mine.id).toMatch(/^[0-9a-f-]{36}$/)
  // Only this new, random local test organization. No changes to user roles.
  const state=(next:string)=>execFileSync('docker',['compose','exec','-T','postgres','psql','-U','postgres','-d','lostlink',
    '-v','ON_ERROR_STOP=1','-c',"update organizations set state='"+next+"' where id='"+mine.id+"' and name='"+name+"'"],
    {cwd:'..',stdio:'pipe'})
  state('APPROVED')
  try {
    await page.reload()
    await page.getByRole('link',{name:'Open inventory'}).click()
    await page.getByLabel('Public desk name and location').fill('East entrance')
    await page.getByRole('button',{name:'Add desk'}).click()
    await expect(page.getByText('East entrance')).toBeVisible()
    await page.getByRole('button',{name:'Enable sharing'}).click()
    await expect(page.getByRole('button',{name:'Disable sharing'})).toBeVisible()
    expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true)
    const report={kind:'FOUND',title:'Campus bag',category:'Bags',description:'Blue canvas bag',area:'Library',
      lat:12.97,lng:77.59,occurredAt:new Date(Date.now()-60000).toISOString(),retain:[],version:0}
    const created=await page.request.post(api+'/items',{headers,multipart:{
      report:{name:'report.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(report))}}})
    expect(created.status()).toBe(201)
    const id=(await created.json()).item.id
    await page.goto(origin+'/reports/'+id)
    await page.getByLabel('Collection desk').selectOption({label:name+' · East entrance'})
    await page.getByRole('button',{name:'Request desk transfer'}).click()
    await expect(page.getByText('REQUESTED',{exact:true})).toBeVisible()
    await page.goto(origin+'/organizations/'+mine.id)
    await page.getByRole('button',{name:'RECEIVE',exact:true}).click()
    await page.getByRole('button',{name:'RELEASE',exact:true}).click()
    await expect(page.getByText(/East entrance · FOUND · RELEASED/)).toBeVisible()
    const list=await page.request.get(api+'/search?organization='+mine.id,{headers})
    expect((await list.json()).items.map((r:{id:string})=>r.id)).toEqual([id])
    expect((await page.request.post(api+'/items/'+id+'/status',{headers,data:{status:'CLOSED',version:3}})).status()).toBe(200)
  } finally {
    state('SUSPENDED')
  }
})

if (process.env.LOSTLINK_RECOVERY === '1') test('broker and worker failure recovery', async ({page,request}) => {
  test.setTimeout(540000)
  expect(new URL(origin).hostname).toMatch(/^(localhost|127\.0\.0\.1)$/)
  const docker = (...args:string[]) => execFileSync('docker',['compose',...args],{
    cwd:'..',encoding:'utf8',timeout:100000,stdio:['ignore','pipe','pipe']
  }).trim()
  const probe = (send=false) => Number(docker('exec','-T','worker','python','-c',[
    'import pika,os',
    'c=pika.BlockingConnection(pika.ConnectionParameters("rabbit",credentials=pika.PlainCredentials("lostlink",os.environ["RABBIT_PASSWORD"])))',
    'ch=c.channel()', 'ch.confirm_delivery()',
    ...(send ? ['props=pika.BasicProperties(delivery_mode=2)',
      'ch.basic_publish("lostlink.jobs","request",b"{}",props,mandatory=True)',
      'ch.basic_publish("lostlink.jobs","result",b"{}",props,mandatory=True)'] : []),
    'print(ch.queue_declare("processing.dead.queue",passive=True).method.message_count)', 'c.close()'
  ].join('\n')))
  const before = probe()
  probe(true)
  await expect.poll(() => probe(),{timeout:30000}).toBeGreaterThanOrEqual(before+2)
  console.log('Malformed work and result reached the dead-letter queue')
  const headers = await member(request)
  const input = {kind:'LOST', title:'Recovery test '+randomUUID().slice(0,8), category:'Bags',
    description:'Fictional blue hiking bag', area:'Library', lat:12.97, lng:77.59,
    occurredAt:new Date(Date.now()-60000).toISOString(), retain:[], version:0}
  const file = await page.evaluate(() => {
    const c=document.createElement('canvas')
    c.width=c.height=240
    c.getContext('2d')!.fillRect(0,0,240,240)
    return c.toDataURL().split(',')[1]
  })
  let url=''
  const read = async () => (await (await request.get(url+'/matches',{headers})).json()).job
  const wait = async (state:string) => expect.poll(async () => (await read()).state,
    {timeout:110000,intervals:[500,1000,2000]}).toBe(state)
  const refresh = async () => expect((await request.post(url+'/matches/refresh',{headers})).status()).toBe(202)
  const stopped = new Set<string>()
  function stop(name:string) {
    stopped.add(name)
    docker('stop','-t','3',name)
  }
  function start(name:string) {
    docker('start',name)
    stopped.delete(name)
  }
  try {
    stop('worker')
    const created=await request.post(api+'/items',{headers,multipart:{
      report:{name:'report.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(input))},
      images:{name:'fixture.png',mimeType:'image/png',buffer:Buffer.from(file,'base64')}
    }})
    expect(created.status()).toBe(201)
    url=api+'/items/'+(await created.json()).item.id
    await wait('SENT')
    const pending=await read()
    await expect.poll(() => docker('exec','-T','rabbit','rabbitmqctl','list_queues','name','messages_ready'),
      {timeout:35000}).toMatch(/item\.processing\.queue\s+[1-9]/)
    stop('rabbit')
    start('rabbit')
    start('worker')
    await wait('DONE')
    expect((await read()).eventId).toBe(pending.eventId)
    console.log('Durable request survived worker and broker restart')
    stop('minio')
    await refresh()
    await expect.poll(async () => (await read()).failure,{timeout:45000}).toBe('STORAGE')
    start('minio')
    await wait('DONE')
    console.log('Storage failure recovered on retry')
    stop('ml')
    await refresh()
    await wait('FAILED')
    expect(await read()).toMatchObject({attempt:4,failure:'INFERENCE'})
    await expect.poll(() => probe(),{timeout:30000}).toBeGreaterThanOrEqual(before+3)
    start('ml')
    await expect.poll(async () => (await (await request.get(api+'/status')).json()).inference,
      {timeout:100000,intervals:[2000]}).toBe('ready')
    await refresh()
    await wait('DONE')
    console.log('Inference retries exhausted, dead-lettered and recovered on manual refresh')
  } finally {
    if (stopped.size) docker('start',...stopped)
    if (url) expect((await request.post(url+'/status',{headers,data:{status:'WITHDRAWN',version:0}})).status()).toBe(200)
  }
})
