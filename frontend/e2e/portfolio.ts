import type { Page } from '@playwright/test'

// Original fictional report inputs. The server processes these PNGs like member uploads.
export async function backpack(page:Page,found:boolean) {
  const png=await page.evaluate(second=>{
    const c=document.createElement('canvas')
    c.width=840
    c.height=700
    const g=c.getContext('2d')!
    const bg=g.createLinearGradient(0,0,700,700)
    bg.addColorStop(0,second?'#fff3da':'#e6fbfa')
    bg.addColorStop(1,second?'#f0cba7':'#a5d9d9')
    g.fillStyle=bg
    g.fillRect(0,0,840,700)
    g.translate(420,355)
    g.rotate(second ? .13 : -.11)
    const box=(x:number,y:number,w:number,h:number,r:number,fill:string|CanvasGradient)=>{
      g.fillStyle=fill
      g.beginPath()
      g.roundRect(x,y,w,h,r)
      g.fill()
    }
    g.shadowColor='#132a5066'
    g.shadowOffsetY=25
    g.shadowBlur=36
    box(-173,-235,346,500,117,'#142d4c')
    g.shadowColor='transparent'
    g.lineCap='round'
    g.lineWidth=24
    g.strokeStyle='#162942'
    g.beginPath()
    g.moveTo(-63,-199)
    g.bezierCurveTo(-70,-335,70,-335,63,-199)
    g.stroke()
    for (const x of [-1,1]) {
      g.save()
      g.scale(x,1)
      box(122,-137,81,365,38,'#132941')
      box(145,-110,52,300,23,'#244976')
      box(168,77,48,119,21,'#254a79')
      box(169,73,48,15,6,'#142c4a')
      g.restore()
    }
    const fabric=g.createLinearGradient(-150,-120,150,160)
    fabric.addColorStop(0,'#386694')
    fabric.addColorStop(.55,'#234572')
    fabric.addColorStop(1,'#152c54')
    box(-180,-244,360,508,107,'#142e52')
    box(-172,-234,344,486,101,fabric)
    box(-176,145,352,119,58,'#b96b3c')
    box(-176,139,352,71,21,'#d08b52')
    box(-169,-210,338,400,90,fabric)
    box(-144,14,288,185,37,'#102749')
    box(-140,11,280,175,35,'#326193')
    box(-140,49,280,137,30,'#2c5484')
    box(-133,44,266,10,4,'#142c4e')
    box(82,40,18,22,4,'#e4c089')
    box(85,58,12,37,4,'#e7914b')
    g.save()
    g.rotate(Math.PI/4)
    g.translate(-72,-72)
    box(-35,-35,70,70,11,'#dc995e')
    g.rotate(-Math.PI/4)
    for(const x of [-12,6]) box(x,-18,6,36,3,'#7d492b')
    g.restore()
    g.strokeStyle='#94b1cc'
    g.lineWidth=2
    g.setLineDash([5,7])
    g.beginPath()
    g.roundRect(-131,19,262,159,29)
    g.stroke()
    g.setLineDash([])
    box(-47,92,94,43,5,'#f4e8cc')
    g.fillStyle='#17304d'
    g.beginPath()
    g.moveTo(-32,124)
    g.lineTo(-10,99)
    g.lineTo(2,113)
    g.lineTo(15,102)
    g.lineTo(32,124)
    g.fill()
    return c.toDataURL().split(',')[1]
  },found)
  return Buffer.from(png,'base64')
}

export async function capture(page:Page,name:string,selector?:string) {
  await page.evaluate(()=>document.fonts.ready.then(()=>true))
  const target=selector?page.locator(selector):page
  await target.screenshot({path:'../docs/screenshots/'+name+'.png',animations:'disabled'})
}
