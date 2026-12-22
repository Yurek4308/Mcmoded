"""Birch sap, mushrooms and berries, morning mist and honey."""
import json,random
from PIL import Image

def build(k):
    sap(k)
    mushrooms(k)
    berries(k)
    forest_food(k)
    mist(k)
    breath(k)
    honey(k)

def more(k,path,values):
    """Adds to a tag that another part of the tools has written."""
    made=json.load(open(k.R+path,encoding='utf-8')); made["values"]+=[v for v in values if v not in made["values"]]; k.w(path,made)

def setting(k,name,en,uk,about_en,about_uk):
    k.both('livingseasons.setting.'+name,en,uk); k.both(f'livingseasons.setting.{name}.about',about_en,about_uk)

def box(a,b,tex,uv,skip=(),**more):
    """A box with a picture area for each face: uv is one area, or a dict with an area for side, up, down and so on."""
    faces={}
    for side in("north","south","west","east","up","down"):
        if side in skip: continue
        area=uv if isinstance(uv,(list,tuple)) else uv.get(side,uv.get("side"))
        if area is None: continue
        faces[side]={"uv":list(area),"texture":tex}
    return dict({"from":list(a),"to":list(b),"faces":faces},**more)

def recipe_any(k,name,body,hint):
    k.w(k.D+f'recipe/{name}.json',body); k.unlock(name,hint)

# ---------------------------------------------------------------- birch sap
def sap(k):
    T="#all"
    side,dark,rim,iron=(0,0,7,7),(8,0,13,6),(0,7,7,8),(0,12,7,12.5)
    def bucket(level):
        inner={"side":(8,0,13,6)}
        e=[box((4.5,1,7.5),(11.5,8,8.5),T,{"side":side,"up":rim,"down":(8,0,15,1)}),
           box((4.5,1,13.5),(11.5,8,14.5),T,{"side":side,"up":rim,"down":(8,0,15,1)}),
           box((4.5,1,8.5),(5.5,8,13.5),T,{"side":(1,0,6,7),"up":(1,7,2,8),"down":(8,0,9,5)},("north","south")),
           box((10.5,1,8.5),(11.5,8,13.5),T,{"side":(1,0,6,7),"up":(1,7,2,8),"down":(8,0,9,5)},("north","south")),
           box((5.5,1,8.5),(10.5,2,13.5),T,{"up":(8,0,13,5),"down":(8,0,13,5)},("north","south","west","east"))]
        # the inside is darker than the outside
        e[0]["faces"]["south"]["uv"]=[8,0,15,7]; e[1]["faces"]["north"]["uv"]=[8,0,15,7]; e[2]["faces"]["east"]["uv"]=[8,0,13,7]; e[3]["faces"]["west"]["uv"]=[8,0,13,7]
        # handle and spout
        e+=[box((4.6,8,10.75),(5.1,12.5,11.25),T,(0,12,.5,16)),box((10.9,8,10.75),(11.4,12.5,11.25),T,(0,12,.5,16)),box((5.1,12,10.75),(10.9,12.5,11.25),T,iron),
            box((7,10,9.5),(9,12,16),T,{"west":(0,8,6.5,10),"east":(0,8,6.5,10),"up":(0,10,6.5,12),"down":(0,8,6.5,10),"north":(6,8,8,10)},("south",)),
            box((6.5,9.5,15),(9.5,12.5,16),T,(0,8,3,11),("south",))]
        e[-2]["faces"]["up"]["rotation"]=90; e[-2]["faces"]["down"]["rotation"]=90
        if level: e.append({"from":[5.5,2,8.5],"to":[10.5,[0,3.4,4.8,6.1,7.3][level],13.5],"faces":{"up":{"uv":[8,8,13,13],"texture":T}}})
        return {"parent":"minecraft:block/block","ambientocclusion":False,"textures":{"all":k.B+"sap_tap","particle":k.B+"sap_tap"},"elements":e}
    for level in range(5): k.w(k.M+f'block/sap_tap_{level}.json',bucket(level))
    k.w(k.A+'blockstates/sap_tap.json',{"variants":{f"facing={f},level={level}":dict({"model":k.B+f"sap_tap_{level}"},**({"y":y} if y else {})) for f,y in(("north",0),("east",90),("south",180),("west",270)) for level in range(5)}})
    wood=dict(a=0xD6AC70,b=0xBE9054,c=0x9C7240,d=0x7A5630,D=0x5E4022,h=0x8E949A,H=0x5C6268,l=0xE8C890,w=0xD2E8E6,W=0xF6FCF8,v=0xB4D2D2,k=0x2E2014)
    k.pixels(["abacbabDdDdDdDDd","hhhhhhHDdDdDdDDd","abacbabDdDdDdDDd","abacbabDdDdDdDDd","abacbabDdDdDdDDd","hhhhhhHDdDdDdDDd","cbdcbcdDdDdDdDDd","lalblal.........",
              "lalalbkkwwvww...","bcbcbckkwWwwv...","cdcdcd..wwwwW...","bcbcbc..vwWww...","hHhHhHhHwwwvw...","h...............","H...............","h..............."],wood).save(k.TX+'block/sap_tap.png')
    k.pixels(["................","..........eeee..",".......eeeabbe..","......eabbbbce..","......ecccceee..","....i..ew.i.....","...i....W..i....","...eeeeeeeee....","..eadDdDdDdae...","..ehhhhhhhhHe...",
              "..eabacabacbe...","..eabacabacbe...","..ehhhhhhhhHe...","...eabacabce....","...eeeeeeeee....","................"],dict(wood,e=0x4A321C,i=0x7C8288,w=0xBFE0EE)).save(k.TX+'item/sap_tap.png')
    k.bottle("birch_sap",(0xF4F8EC,0xDDEADF,0xB6CEC6),False); k.bottle("birch_kvass",(0xF0D090,0xCE8E3E,0x965A24),False)
    for name in("sap_tap","birch_sap","birch_kvass"): k.item(name)
    k.w(k.A+'particles/sap_drop.json',{"textures":["minecraft:drip_hang","minecraft:drip_fall"]})
    k.recipe("sap_tap",[" S ","P P"," P "],{"S":"minecraft:stick","P":"#minecraft:planks"},"#minecraft:birch_logs")
    one={"item":"livingseasons:birch_sap"}
    recipe_any(k,"birch_kvass",{"type":"minecraft:crafting_shapeless","category":"misc","ingredients":[one,one,one,{"item":"minecraft:bread"},{"item":"minecraft:sugar"}],"result":{"id":"livingseasons:birch_kvass","count":3}},"livingseasons:birch_sap")
    k.w(k.D+'loot_table/blocks/sap_tap.json',k.one("livingseasons:sap_tap"))
    k.w(k.TB+'sap_logs.json',k.loose(["minecraft:birch_log","minecraft:birch_wood"],[]))
    k.w(k.T+'mineable/axe.json',k.tag(["livingseasons:sap_tap"]))
    more(k,k.D+'tags/item/drinks.json',["livingseasons:birch_sap","livingseasons:birch_kvass"])
    k.both("block.livingseasons.sap_tap","Sap Tap","Жолобок для соку"); k.both("item.livingseasons.birch_sap","Birch Sap","Березовий сік"); k.both("item.livingseasons.birch_kvass","Birch Kvass","Березовий квас")
    k.both("livingseasons.tea.sap","Can be made into kvass, which helps longer","З нього виходить квас, який помагає довше")
    k.both("livingseasons.sap.runs","The sap is running, drop by drop","Сік капає, крапля за краплею")
    k.both("livingseasons.sap.full","The bucket is full. Bring a glass bottle","Відерце повне. Набери сік у пляшку")
    k.both("livingseasons.sap.crowded","Too many taps on this birch, the sap hardly drips","На цій березі забагато жолобків, сік ледь капає")
    k.both("livingseasons.sap.frozen","The birch is still frozen. The sap will run once it thaws","Береза ще замерзла. Сік піде, щойно потеплішає")
    k.both("livingseasons.sap.resting","The birch is resting. Its sap runs from the first thaw until the blossom","Береза відпочиває. Сік тече від провесни до цвітіння")
    k.both("livingseasons.sap.dry","This birch has given all it had. Let it rest until next spring","Ця береза віддала весь сік. Дай їй відпочити до наступної весни")
    k.both("livingseasons.sap.no_tree","Only a living birch with a crown gives sap","Сік дає лише жива береза з кроною")
    setting(k,"birchSap","Birch Sap","Березовий сік","In spring birches give sap. Hang a tap on the trunk and bring a bottle.","Навесні берези дають сік. Почепи на стовбур жолобок і неси пляшку.")

# ---------------------------------------------------------------- mushrooms
# One picture for each kind: the cap from above (0,0 8x8), its rim (0,8 8x3), the underside (8,0 8x8), the stem (8,8 4x8),
# and what some have besides: a skirt and a cup (12,8 4x8).
SHADES={
 "porcini":     dict(cap=(0xA5682E,0x8A5222,0xC48A48,0x6E3E1A),under=(0xE6D8A4,0xCDBB80),stem=(0xEADFC4,0xD2C09C,0xB9A27C)),
 "chanterelle": dict(cap=(0xF2B02C,0xDD9218,0xFFCB58,0xC07A10),under=(0xF0B640,0xD8951E),stem=(0xF4C050,0xE0A02C,0xC88418)),
 "birch_bolete":dict(cap=(0x8E7A66,0x766452,0xAC9680,0x5E4E40),under=(0xE4DCC8,0xC8BEA6),stem=(0xEAE6DC,0xCFC9BC,0x58504A)),
 "russula":     dict(cap=(0x8FB060,0x769848,0xB2CC86,0x648238),under=(0xFBF8EC,0xE2DCC8),stem=(0xFCFAF2,0xE8E4D6,0xD4CEBC)),
 "death_cap":   dict(cap=(0xB2BC78,0x98A45E,0xD2D8A2,0x7E8A48),under=(0xF6F6EA,0xDCDCCA),stem=(0xF4F4E4,0xDEE0C6,0xC4C8A4)),
}

def mushroom_picture(k,name):
    c=SHADES[name]; r=random.Random(name); im=Image.new('RGBA',(16,16),(0,0,0,0)); put=lambda x,y,v: im.putpixel((x,y),k.hx(v))
    a,b,l,d=c["cap"]
    for y in range(8):
        for x in range(8):
            far=((x-3.5)**2+(y-3.5)**2)**.5
            v=a if far<3.3 else b
            if name=="chanterelle": v=d if far<1.2 else b if far<2.3 else a if far<3.6 else l      # a funnel: dark in the middle
            elif name=="russula": v=d if far<1 else b if far<2 else a if far<3.8 else l
            elif name=="death_cap": v=b if far<1.6 else a if far<3.6 else l
            elif r.random()<.2: v=b if v==a else a
            if name!="chanterelle" and (x,y) in((2,1),(1,2),(2,2)): v=l
            put(x,y,v)
    for x in range(8):
        for y in range(3): put(x,8+y,(l if r.random()<.3 else a) if y==0 else (a if r.random()<.6 else b) if y==1 else d if name in("porcini","birch_bolete") else b)
    u,v=c["under"]
    for y in range(8):
        for x in range(8):
            if name in("porcini","birch_bolete"): w=v if (x*3+y*5)%4==0 else u                      # pores
            else:                                                                                    # gills
                dx,dy=x-3.5,y-3.5; w=u if (int(abs(dx)+.5) if abs(dy)>abs(dx) else int(abs(dy)+.5))%2==0 else v
            put(8+x,y,w)
    s0,s1,s2=c["stem"]
    for y in range(8):
        for x in range(4):
            w=s0 if x<2 else s1 if x<3 else s1
            if name=="birch_bolete" and (x*2+y*3)%5 in(0,3) and y>0: w=s2                              # dark scales
            elif name=="porcini" and (x+y)%2 and y<5: w=s1                                            # a fine net
            elif x==3 and r.random()<.5: w=s2
            put(8+x,8+y,w)
            put(12+x,8+y,(0xFAFAEE if x%2==0 else 0xE0E2CC) if y<4 else (0xF2F2E6 if (x+y)%3 else 0xCED0BA))
    im.save(k.TX+f'block/{name}.png')

def cap_box(cx,cz,y0,y1,wide,part="rim",deep=None):
    """Keeps one dot of the picture as large as one dot of the world."""
    h=wide/2; lo,hi=4-h,4+h; t=y1-y0; deep=deep or h
    side=(max(0,lo),8,min(8,hi),8+min(3,t)) if part=="rim" else (max(0,lo),8,min(8,hi),8+min(1.5,t))
    return box((cx-h,y0,cz-h),(cx+h,y1,cz+h),"#all",{"side":side,"up":(max(0,lo),max(0,lo),min(8,hi),min(8,hi)),"down":(8+max(0,lo),max(0,lo),8+min(8,hi),min(8,hi))})

def stem_box(cx,cz,y0,y1,wide,extra=0):
    h=wide/2; u=8+extra
    return box((cx-h,y0,cz-h),(cx+h,y1,cz+h),"#all",{"side":(u+2-min(2,h),16-min(8,y1),u+2+min(2,h),16-min(8,y1)+min(8,y1-y0)),"up":(u+1,9,u+3,11),"down":(u+1,13,u+3,15)})

def mushroom(name,cx,cz,size):
    """One mushroom, size 1 for a grown one."""
    z=lambda v: round(v*size,2); out=[]
    stem=lambda a,b,w,e=0: out.append(stem_box(cx,cz,z(a),z(b),z(w),e)); cap=lambda a,b,w,p="rim": out.append(cap_box(cx,cz,z(a),z(b),z(w),p))
    if name=="porcini": stem(0,2.2,3.8); stem(2.2,4.4,3); cap(4,4.7,5.6); cap(4.7,7.2,6.8); cap(7.2,8.5,5.2); cap(8.5,9.1,3,"top")
    elif name=="birch_bolete": stem(0,6,2); cap(5.4,7.7,5.4); cap(7.7,8.9,4); cap(8.9,9.4,2.2,"top")
    elif name=="russula": stem(0,3.6,2.2); cap(3.2,3.8,4.6); cap(3.8,5.2,5.8); cap(5.2,5.8,4.2,"top")
    elif name=="death_cap":
        stem(0,1.3,2.8,4); stem(1.3,5.6,1.5); cap(5.1,6.9,5); cap(6.9,8,3.8); cap(8,8.5,2.2,"top")
        h=z(1.35); out.append(box((cx-h,z(3.7),cz-h),(cx+h,z(4.2),cz+h),"#all",{"side":(12,8,16,9),"up":(12,8,16,12),"down":(12,8,16,12)}))
    else:   # the chanterelle widens upwards like a funnel and has a wavy rim
        stem(0,1.6,1.6); stem(1.6,2.6,2.4); cap(2.6,3.5,3.8,"top"); cap(3.5,4.2,5.4,"top")
        for dx,dz,a,b in((-2,-1.8,1.6,1.2),(1.9,-.5,1.2,2.6),(-.5,2,2.6,1)):
            out.append(box((cx+z(dx-a/2),z(4.2),cz+z(dz-b/2)),(cx+z(dx+a/2),z(4.8),cz+z(dz+b/2)),"#all",{"side":(1,8,1+a,8.6),"up":(0,0,a,b),"down":(9,1,11,3)}))
    return out

GROUPS=([(8,8,1)],[(5.6,6.4,.95),(11.6,11.2,.6)],[(4.8,10.6,.7),(10.6,5.2,.9),(11.8,12,.5)])
def around(models,**when):
    """All of these models, turned every way, by chance."""
    return [dict({"model":m},**({"y":y} if y else {})) for m in models for y in(0,90,180,270)]

def mushrooms(k):
    for name in SHADES:
        mushroom_picture(k,name); tex={"all":k.B+name,"particle":k.B+name}
        for i,group in enumerate(GROUPS):
            k.w(k.M+f'block/{name}_{i}.json',{"parent":"minecraft:block/block","textures":tex,"elements":[e for g in group for e in mushroom(name,*g)]})
        young=[e for g in((7.4,8.4,.5),) for e in mushroom(name,*g)]
        k.w(k.M+f'block/{name}_young.json',{"parent":"minecraft:block/block","textures":tex,"elements":young})
        grown=around([k.B+f"{name}_{i}" for i in range(3)])
        k.w(k.A+f'blockstates/{name}.json',{"variants":{"age=0":around([k.B+name+"_young"]),"age=1":grown,"age=2":grown}})
        k.w(k.D+f'loot_table/blocks/{name}.json',k.one("livingseasons:"+name))

# ---------------------------------------------------------------- berries
# The plants are drawn on crossed planes; flowers and berries are little blocks on them, painted from one shared picture.
BUSHES={"wild_strawberry":dict(high=7,leaf=(0x5E9A3E,0x4A8030,0x7CB854),twig=0x7A9A4A),"blueberry":dict(high=11,leaf=(0x4C8A4A,0x396E3A,0x6CA860),twig=0x6A7A3A),
        "raspberry":dict(high=16,leaf=(0x5C9440,0x457830,0x80B45C),twig=0x9A7048),"blackberry":dict(high=16,leaf=(0x3E7438,0x2E5A2C,0x5A9050),twig=0x7A4448)}
def bush_picture(k,name,turn):
    c=BUSHES[name]; r=random.Random(name+str(turn)); im=Image.new('RGBA',(16,16),(0,0,0,0)); a,b,l=c["leaf"]
    def put(x,y,v):
        x,y=int(x),int(y)
        if 0<=x<16 and 0<=y<16: im.putpixel((x,y),k.hx(v))
    def leaf(x,y,w,flip):
        # three leaflets
        for dx,dy,v in((0,-1,l),(0,0,a),(-1,0,a if flip else b),(1,0,b if flip else a),(0,1,b)): put(x+dx,y+dy,v)
        if w>1:
            for dx,dy,v in((-1,-1,l if flip else a),(1,-1,a if flip else l),(2 if flip else -2,0,b)): put(x+dx,y+dy,v)
    top=16-c["high"]
    if name=="wild_strawberry":
        for i,x in enumerate((2,5,8,11,14)):
            y=top+1+(i*2+turn)%3
            for t in range(y,16): put(x+(8-x)*(t-y)/max(1,16-y)*.7,t,c["twig"])
            leaf(x,y+1,2,i%2)
        for x in(4,8,12): leaf(x,13,2,x%8==0)
    else:
        stems=5
        for i in range(stems):
            foot=3.5+i*9/(stems-1); tip=1.2+i*13.2/(stems-1)+r.random()-.5; y0=top+2+r.random()*3+(0 if 0<i<stems-1 else 3+2*r.random()); points=[]
            for t in range(40):
                f=t/39; arch=f**1.6 if name!="blueberry" else f
                x=foot+(tip-foot)*arch; y=15.9-(15.9-y0)*(1-(1-f)**1.7); put(x,y,c["twig"]); points.append((x,y))
            for n,f in enumerate((5,12,20,28,39) if name=="blueberry" else (4,11,19,29,39)):
                x,y=points[f]; leaf(x+(1 if n%2 else -1),y,1 if name=="blueberry" or n in(1,4) else 2,(n+i)%2)
    im.save(k.TX+f'block/{name}_bush_{turn}.png')

def berry_dots(k):
    im=Image.new('RGBA',(16,16),(0,0,0,0)); P=lambda x,y,rows,pal: [im.putpixel((x+i,y+j),k.hx(pal[c])) for j,row in enumerate(rows) for i,c in enumerate(row)]
    P(0,0,["abab","bcba","abcb","bacb"],dict(a=0xE83A34,b=0xC8242A,c=0xF6C860)); P(4,0,["aabb","abbc","bbcc","bccc"],dict(a=0x7C92D8,b=0x4C5CAE,c=0x343E84))
    P(8,0,["abab","baca","acab","baba"],dict(a=0xE84C6C,b=0xC42C50,c=0xF68CA0)); P(12,0,["abab","baca","abab","baba"],dict(a=0x3A2C4A,b=0x261C34,c=0x6C5A88))
    for x in(0,4,8,12): P(x,4,["aa","aa"],dict(a=0x5E9A3E))                                            # the little leaf on top
    P(0,8,["waw","aya","waw"],dict(w=0xFFFFFF,a=0xF2F2F2,y=0xF2C838)); P(4,8,["ppp","pqp","qqq"],dict(p=0xF6D4DC,q=0xE8A8B8)); P(8,8,["www","wgw","www"],dict(w=0xF6F2F0,g=0xD8D8A0)); P(12,8,["ppp","pgp","ppp"],dict(p=0xF6DCE6,g=0xC8B88A))
    im.save(k.TX+'block/wild_berries.png')

SPOTS={"wild_strawberry":[[(3.4,2.2,5),(12.2,1.6,6.4),(6,1.4,12.4),(10.6,2.6,11.6)],[(5,1.8,3.6),(11.8,2.4,4.4),(3.6,1.6,10.2)],[(8.6,2.4,3.2),(12.8,1.5,9.6),(4.8,2.3,11.8),(3,1.6,6.6)]],
 "blueberry":[[(4.6,5.2,5.4),(10.8,6.6,5),(6.8,7.2,10.8),(11.6,4.4,10.6),(3.4,6.8,9),(8.4,8.4,6.8)],[(5.6,6.8,4.2),(12.2,5.4,7.4),(4,4.6,10.8),(9.4,7.6,10.8),(8,5.8,3.4)],[(3.8,5.6,6.8),(9.8,7,3.8),(11.8,6.2,11),(6.4,4.4,12),(7.4,8.2,8.6),(12.4,4.2,5)]],
 "raspberry":[[(3.2,9,5.6),(11.8,10.4,4.4),(6.4,11.6,11.8),(12.4,7,10.4),(8.2,6,3.2)],[(4.8,10.8,4),(12.6,8.8,7.2),(3.8,7,11.2),(9.2,11.8,11.2)],[(3,8.4,8),(9.4,11.2,4),(12,9.2,11.8),(6.2,6.4,12.6),(5.4,12,6.4)]]}
SPOTS["blackberry"]=[[(x,y-1,16-z) for x,y,z in spots] for spots in SPOTS["raspberry"]]
def berries(k):
    berry_dots(k)
    swatch={"wild_strawberry":0,"blueberry":4,"raspberry":8,"blackberry":12}; big={"wild_strawberry":1.6,"blueberry":1.4,"raspberry":1.5,"blackberry":1.5}
    for name,c in BUSHES.items():
        for turn in range(2): bush_picture(k,name,turn)
        u=swatch[name]
        def plane(a,b,angle,tex): return {"from":a,"to":b,"shade":False,"rotation":{"origin":[8,8,8],"axis":"y","angle":angle,"rescale":False},"faces":{f:{"uv":[0,0,16,16],"texture":tex} for f in(("north","south") if a[2]==b[2] else ("west","east"))}}
        for i in range(3):
            turn=i%2; t,o="#plant","#other"
            planes=[plane([.8,0,8],[15.2,16,8],45,t),plane([8,0,.8],[8,16,15.2],45,t),plane([1.4,0,6.5 if i else 9],[14.6,16,6.5 if i else 9],0,o),plane([9 if i else 6.5,0,1.4],[9 if i else 6.5,16,14.6],0,o)]
            for age,kind in enumerate(("","_flowers","_ripe")):
                e=list(planes)
                for x,y,z in SPOTS[name][i]:
                    if age==1: e.append({"from":[x-.9,y+.4,z-.9],"to":[x+.9,y+1.8,z+.9],"shade":False,"faces":{f:{"uv":[u,8,u+3,11] if f in("up","down") else [u,8,u+3,10.4],"texture":"#dots"} for f in("up","down","north","south","west","east")}})
                    if age==2:
                        h=big[name]/2
                        e.append({"from":[x-h,y,z-h],"to":[x+h,y+h*2.1,z+h],"faces":{f:{"uv":[u,0,u+h*2,h*2] if f!="south" else [u+1,1,u+1+h*2,1+h*2],"texture":"#dots"} for f in("up","down","north","south","west","east")}})
                        if name!="blueberry": e.append({"from":[x-h*.6,y+h*2.1,z-h*.6],"to":[x+h*.6,y+h*2.1+.4,z+h*.6],"faces":{f:{"uv":[u,4,u+1,5],"texture":"#dots"} for f in("up","north","south","west","east")}})
                k.w(k.M+f'block/{name}_bush{kind}_{i}.json',{"parent":"minecraft:block/block","ambientocclusion":False,"textures":{"plant":k.B+f"{name}_bush_{turn}","other":k.B+f"{name}_bush_{1-turn}","dots":k.B+"wild_berries","particle":k.B+f"{name}_bush_0"},"elements":e})
        k.w(k.A+f'blockstates/{name}_bush.json',{"variants":{f"age={age}":around([k.B+f"{name}_bush{kind}_{i}" for i in range(3)]) for age,kind in enumerate(("","_flowers","_ripe"))}})
        k.w(k.M+f'item/{name}_bush.json',{"parent":"minecraft:item/generated","textures":{"layer0":k.B+f"{name}_bush_0"}})
        fruit="livingseasons:"+name.replace("berry","berries"); cut=lambda p: {"condition":"minecraft:match_tool","predicate":p}
        k.w(k.D+f'loot_table/blocks/{name}_bush.json',{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:alternatives","children":[
            {"type":"minecraft:item","name":f"livingseasons:{name}_bush","conditions":[{"condition":"minecraft:any_of","terms":[cut({"items":"#c:tools/shear"}),cut({"items":"minecraft:shears"}),cut({"predicates":{"minecraft:enchantments":[{"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}})]}]},
            {"type":"minecraft:item","name":fruit,"conditions":[{"condition":"minecraft:block_state_property","block":f"livingseasons:{name}_bush","properties":{"age":"2"}}],"functions":[{"function":"minecraft:set_count","count":{"type":"minecraft:uniform","min":2,"max":3}}]}]}]}]})

# ---------------------------------------------------------------- what the basket holds, and what is cooked of it
def forest_food(k):
    E=0x3A2A1E; save=lambda name,rows,pal: (k.pixels(rows,pal).save(k.TX+f'item/{name}.png'),k.item(name))
    def pal(name): a,b,l,d=SHADES[name]["cap"]; s=SHADES[name]["stem"]; u=SHADES[name]["under"]; return dict(a=a,b=b,l=l,d=d,s=s[0],t=s[1],r=s[2],u=u[0],v=u[1],e=E,g=0x5E9A3E,G=0x4A8030,w=0xFFFFFF)
    save("porcini",["................","....eeeeeee.....","..eelllaaaaee...",".ellaaaaaaaabe..",".elaaaaaaaabbe..","elaaaaaaaaabbde.","eaaaaaaaaabbbde.","edbbbbbbbbbddde.",".eevuvuvuveeee..","...eessstee.....","...essssstte....","..esssssstte....","..essssssttre...","..esssssttrre...","...esssstrre....","....eeeeeee....."],pal("porcini"))
    save("birch_bolete",["................",".....eeeeee.....","...eellaaabee...","..ellaaaaaabbe..","..elaaaaaaabbe..",".elaaaaaaabbbde.",".edbbbbbbbbddde.","..eevuvuvuveee..","....eesstee.....",".....estre......",".....erste......",".....esrte......","....erstte......","....esrstre.....","....esstrte.....",".....eeeee......"],pal("birch_bolete"))
    save("russula",["................","................","...eeeeeeeee....","..elaaabbaaalee.",".elaabddddbaaale",".eaabbbbbbbbaabe","..evuvuvuvuvuve.","...eeuvuvuveee..",".....essste.....",".....essste.....",".....essste.....",".....essste.....",".....esstte.....",".....esstre.....","......eeee......","................"],pal("russula"))
    save("death_cap",["................","....eeeeeee.....","..eelaaabaaee...",".elaabbbbbaabe..",".elaaabbbaabbe..",".eauvuvuvuvube..","..eeeuvuveeee...","....eessse......","...ewwwwwwe.....","...eewwwwee.....",".....esste......",".....esste......","....wessttw.....","...ewwsstwwe....","...ewwwwwwre....","....eeeeeee....."],dict(pal("death_cap"),r=0xCED0BA))
    save("chanterelle",["................","..ee......eee...",".ellaeeeeellae..","elaabeaaalaabbe.","eabddddddddbabe.",".eabbddddbbaae..","..eavavavavae...","...eavavavae....","....eavavae.....","....eavavae.....",".....estte......",".....estte......",".....estre......","......ste.......","......ee........","................"],pal("chanterelle"))
    bp=dict(e=0x5A1418,a=0xE83A34,b=0xC8242A,c=0xF6D070,l=0xFF7A68,g=0x5E9A3E,G=0x3E6E2A,s=0x8AB458)
    save("wild_strawberries",["......G.........",".....Gs.GG......","....gg.gsg......","..GgggGg.Gg.....","...elae...s.....","..elacae.GgG....","..eacabe.ggggG..","..eabacbeelae...","...eacbeelacae..","....ebe.eacaabe.",".....e.eeabacbe.","....elaeeacabbe.","...eacabeeabce..","...eabcbe.ebe...","....eabe...e....",".....ee........."],bp)
    blue=dict(e=0x1E2450,a=0x7C92D8,b=0x4C5CAE,c=0x343E84,l=0xB4C2F0,g=0x6CA860,G=0x396E3A,k=0x262C5E)
    save("blueberries",["................","........GG......",".....eeeGgG.....","....eaaleggG....","...ealkabegG....","...eakkkbe.eee..","...eabkbceeaale.","....ebbceealkabe",".eeeeeeeeeakkkbe","eaaleeaaleeabkbe","ealkabealkaebbce","eakkkbeakkkbeee.","eabkbceabkbce...",".ebbce.ebbce....","..eee...eee.....","................"],blue)
    rasp=dict(e=0x6A1430,a=0xE84C6C,b=0xC42C50,c=0xF68CA0,d=0x9A1E40,g=0x80B45C,G=0x457830)
    def rasp_rows(): return ["................","...G.g..........","..GgGg..........","...ggg..........","..eacae..G.gG...",".eabacbe.gGgg...",".ecabade..ggG...",".eabcabe.eacae..",".ebadbde.abacbe.","..ebabe.ecabade.","...ebe..eabcabe.","....e...ebadbde.",".........ebabe..","..........ebe...","...........e....","................"]
    save("raspberries",rasp_rows(),rasp)
    save("blackberries",["................",".........G.g....","........GgGg....","..G.gG...ggg....","..gGgg..eacae...","...ggG.eabacbe..","..eacaeecabade..",".eabacbeabcabe..",".ecabadeebadbde.",".eabcabe.ebabe..",".ebadbde..ebe...","..ebabe....e....","...ebe..........","....e...........","................","................"],dict(e=0x140E1C,a=0x4A3A5E,b=0x2E2240,c=0x8A78A8,d=0x201830,g=0x5A9050,G=0x2E5A2C))
    sk=dict(e=E,k=0x8A6240,K=0x6A4A2E,a=0xE8D8B4,b=0xC8B088,c=0xA5682E,d=0x8A5222,l=0xC48A48,y=0xF2B02C,Y=0xDD9218)
    skewer=["..............k.",".............kK.","..........eekK..",".........elce...","........elccde..","......eeeccdae..",".....eyyeedabe..","....eyYYYeebe...","....eYYYbeee....","..eeeYbabe......",".elceebabe......","elccdeebe.......","eccdae.e........",".edabe..........",".kebe...........","kK.............."]
    save("mushroom_skewer",skewer,sk)
    save("fried_mushroom_skewer",skewer,dict(sk,a=0xD8A860,b=0xA87838,c=0x7E4418,d=0x5E2E10,l=0xB87434,y=0xD88820,Y=0xB06A14,e=0x2E1A10))
    save("forest_soup",["................","................","................","....eeeeeeee....","..eebcbbobcbee..",".ebllcbbbooabbe.",".ebbddbgbbblcbe.",".eebbcbbbacdbee.",".ekeeeeeeeeeeKe.",".ekkkkkkkkkkKKe.","..ekkkkkkkkKKe..","..ekkkkkkkKKKe..","...ekkkkkKKKe...","....eeKKKKee....","......eeee......","................"],dict(e=0x3A2818,b=0xC89048,c=0xE0B070,o=0xE88828,l=0xB07038,d=0x7E4A22,a=0xF0DCB0,g=0x5E9A3E,k=0x9C7244,K=0x7A5630))
    # recipes
    edible=["livingseasons:"+n for n in SHADES if n!="death_cap"]; TI=k.D+'tags/item/'
    k.w(TI+'forest_mushrooms.json',k.tag(edible)); fresh=[{"item":"livingseasons:"+b.replace("berry","berries")} for b in BUSHES]
    k.w(TI+'berries.json',k.tag(["minecraft:sweet_berries"]+[b["item"] for b in fresh]))
    m={"tag":"livingseasons:forest_mushrooms"}; hint="#livingseasons:forest_mushrooms"
    k.shapeless("mushroom_skewer",[m,m,m,{"item":"minecraft:stick"}],hint)
    for kind,ticks in(("smelting",200),("smoking",100),("campfire_cooking",400)):
        name="fried_mushroom_skewer"+("" if kind=="smelting" else "_from_"+kind)
        k.w(k.D+f'recipe/{name}.json',{"type":"minecraft:"+kind,"category":"food","ingredient":{"item":"livingseasons:mushroom_skewer"},"result":{"id":"livingseasons:fried_mushroom_skewer"},"experience":0.35,"cookingtime":ticks}); k.unlock(name,"livingseasons:mushroom_skewer")
    k.shapeless("forest_soup",[m,m,m,{"item":"minecraft:potato"},{"item":"minecraft:carrot"},{"item":"minecraft:bowl"}],hint)
    # tea of any berries
    tea=json.load(open(k.R+k.D+'recipe/cold_berry_tea.json')); tea["ingredients"]=[{"tag":"livingseasons:berries"} if i.get("item")=="minecraft:sweet_berries" else i for i in tea["ingredients"]]; k.w(k.D+'recipe/cold_berry_tea.json',tea); k.unlock("cold_berry_tea","#livingseasons:berries")
    # tags
    more(k,TI+'fruits.json',[b["item"] for b in fresh]); more(k,TI+'juicy.json',["livingseasons:forest_soup"])
    k.w('data/minecraft/tags/item/fox_food.json',k.tag([b["item"] for b in fresh])); k.w('data/c/tags/item/foods/berry.json',k.tag([b["item"] for b in fresh])); k.w('data/c/tags/item/mushrooms.json',k.tag(edible))
    k.w(k.TB+'forage_ground.json',k.tag(["minecraft:grass_block","minecraft:podzol","minecraft:moss_block","minecraft:rooted_dirt"]))
    k.w(k.TB+'settled.json',k.loose(["#minecraft:"+t for t in("planks","wooden_stairs","wooden_slabs","fences","fence_gates","doors","trapdoors","beds","wool","campfires","crops","beehives","stone_bricks")]
        +["minecraft:"+b for b in("farmland","dirt_path","torch","wall_torch","lantern","soul_lantern","chest","barrel","crafting_table","furnace","composter","cobblestone","cobblestone_stairs","cobblestone_slab","cobblestone_wall","bricks","glass","glass_pane","hay_block","bookshelf","ladder","rail","redstone_wire")],["#c:chests","#c:glass_blocks","#c:glass_panes"]))
    BIO=k.D+'tags/worldgen/biome/grows_wild/'; mc=lambda *n: ["minecraft:"+b for b in n]
    leafy=mc("forest","flower_forest","birch_forest","old_growth_birch_forest","dark_forest","windswept_forest"); taiga=mc("taiga","old_growth_pine_taiga","old_growth_spruce_taiga")
    for name,places in {"porcini":mc("forest","flower_forest","birch_forest","old_growth_birch_forest","windswept_forest"),"chanterelle":taiga,"birch_bolete":mc("birch_forest","old_growth_birch_forest","forest","flower_forest"),
            "russula":leafy,"death_cap":mc("forest","birch_forest","old_growth_birch_forest","dark_forest"),"wild_strawberry":mc("plains","meadow","sunflower_plains","forest","flower_forest","birch_forest"),"blueberry":taiga,
            "raspberry":mc("forest","flower_forest","birch_forest","old_growth_birch_forest","windswept_forest"),"blackberry":mc("dark_forest","swamp")}.items(): k.w(BIO+name+'.json',k.tag(places))
    # words
    for name,en,uk in(("porcini","Porcini","Білий гриб"),("chanterelle","Chanterelle","Лисичка"),("birch_bolete","Birch Bolete","Підберезник"),("russula","Green Russula","Сироїжка"),("death_cap","Pale Mushroom","Блідий гриб"),
            ("wild_strawberry_bush","Wild Strawberry Plant","Кущик суниць"),("blueberry_bush","Blueberry Bush","Кущ чорниці"),("raspberry_bush","Raspberry Bush","Кущ малини"),("blackberry_bush","Blackberry Bush","Кущ ожини")): k.both("block.livingseasons."+name,en,uk)
    for name,en,uk in(("wild_strawberries","Wild Strawberries","Суниці"),("blueberries","Blueberries","Чорниці"),("raspberries","Raspberries","Малина"),("blackberries","Blackberries","Ожина"),("mushroom_skewer","Mushrooms on a Stick","Гриби на паличці"),
            ("fried_mushroom_skewer","Fried Mushrooms on a Stick","Смажені гриби на паличці"),("forest_soup","Forest Mushroom Soup","Грибна юшка")): k.both("item.livingseasons."+name,en,uk)
    k.both("livingseasons.death_cap.hint","A skirt on the stem, a cup at its foot. Are you sure?","Спідничка на ніжці, унизу мішечок. Точно їстівний?")
    k.both("livingseasons.death_cap.eaten","That was a death cap! Milk helps. Next time look at the stem","Це була бліда поганка! Допоможе молоко. Наступного разу глянь на ніжку")
    k.both("tag.item.livingseasons.forest_mushrooms","Forest Mushrooms","Лісові гриби"); k.both("tag.item.livingseasons.berries","Berries","Ягоди")
    setting(k,"forage","Mushrooms and Berries","Гриби та ягоди","After rain they come up in the woods, each kind in places of its own.","Після дощу з'являються в лісі, кожні у своєму місці.")

# ---------------------------------------------------------------- breath
BREATHS=6

def breath_alpha(size,i):
    """A puff of breath, from a dense little cloud just out of the mouth to thin wisps that are nearly gone. Drawn the same at any size."""
    import numpy as np
    t=i/(BREATHS-1); r=np.random.default_rng(70+i)
    y,x=(np.mgrid[0:size,0:size]+.5)/size*2-1
    def field(cells,seed):
        grid=np.random.default_rng(seed).random((cells+2,cells+2)); fx=(x+1)/2*cells; fy=(y+1)/2*cells
        a,b=fx.astype(int),fy.astype(int); u,v=fx-a,fy-b; u=u*u*(3-2*u); v=v*v*(3-2*v)
        return (grid[b,a]*(1-u)+grid[b,a+1]*u)*(1-v)+(grid[b+1,a]*(1-u)+grid[b+1,a+1]*u)*v
    # Bent by the air it meets, more as it spreads.
    wx=x+(field(3,170+i)-.5)*(.25+.5*t); wy=y+(field(3,270+i)-.5)*(.25+.5*t)
    lumps=field(4,370+i)*.55+field(7,470+i)*.3+field(13,570+i)*.15
    reach=.62+.3*t
    shape=np.clip(1-(wx**2+(wy*1.15)**2)/reach**2,0,1)
    # Dense in the middle at first; later only wisps, with holes between them.
    body=shape**(1.1+.6*t)*(1.15-.55*t)*(.45+.9*lumps)-.42*t*(1-lumps)
    return np.clip(body,0,1)*(1-.35*t)

def breath(k):
    import numpy as np
    for i in range(BREATHS):
        out=np.zeros((32,32,4),np.uint8); out[...,:3]=255; out[...,3]=np.clip(breath_alpha(32,i)*255,0,255)
        Image.fromarray(out,'RGBA').save(k.TX+f'particle/breath_{i}.png')
    k.w(k.A+'particles/breath.json',{"textures":[f"livingseasons:breath_{i}" for i in range(BREATHS)]})

# ---------------------------------------------------------------- morning mist
def mist(k):
    import numpy as np
    for i in range(3):
        r=np.random.default_rng(40+i); size=32; y,x=np.mgrid[0:size,0:size]/(size-1)*2-1
        noise=np.zeros((size,size))
        for cells,share in((4,.6),(8,.4)):
            grid=r.random((cells+1,cells+1)); at=np.linspace(0,cells-1e-6,size); a=at.astype(int); f=at-a; f=f*f*(3-2*f)
            rows=grid[a]*(1-f[:,None])+grid[a+1]*f[:,None]; noise+=share*(rows[:,a]*(1-f)+rows[:,a+1]*f)
        soft=np.clip(1-(x**2*.95+(y*1.7)**2),0,1)**1.4*(.35+.9*noise)
        out=np.zeros((size,size,4),np.uint8); out[...,:3]=255; out[...,3]=np.clip(soft*255,0,255)
        Image.fromarray(out,'RGBA').save(k.TX+f'particle/mist_{i}.png')
    k.w(k.A+'particles/mist.json',{"textures":[f"livingseasons:mist_{i}" for i in range(3)]})
    k.both("livingseasons.mist.tomorrow","Mist in the morning","Уранці ляже туман")
    k.both("livingseasons.command.mist","Mist is rising","Здіймається туман"); k.both("livingseasons.command.mist_off","The mist is gone","Туман розвіявся")
    setting(k,"morningMist","Morning Mist","Ранковий туман","Some mornings are misty, more often after rain and near water.","Деякі ранки туманні, частіше після дощу й біля води.")
    setting(k,"lightsInMist","Lights in the Mist","Вогні в тумані","Lamps, fires and windows glow through mist and fog.","Ліхтарі, вогнища й вікна світяться крізь туман.")

# ---------------------------------------------------------------- honey
def honey(k):
    jar=["................","......kKKk......","......ekke......","......egge......",".....eghgge.....","....eghgggge....","...eaaaaaaaae...","...eabbbbbbde...","...ehbwpwbbde...","...ehbpypbbde...",
         "...eabwpwbbde...","...eabbbbbbde...","...eabbabbbde...","...eabbbbbdde...","....eeeeeeee....","................"]
    glass=dict(g=0xE4F0F0,h=0xFFFFFF,k=0x8A6240,K=0xB88A5C)
    KINDS=(("may",(0xFFF4BC,0xF4DE92,0xD6B868),0x8A7440,(0xFFD4E4,0xF08CB4,0xFFF0A0),"May Honey","Травневий мед","From cherry and azalea blossom","Із цвіту вишень та азалій","Heals a little","Трохи лікує"),
     ("linden",(0xFBE486,0xEAC850,0xC09A30),0x7A5C1C,(0xFFFAD0,0xFFF29A,0x7CA83E),"Linden Honey","Липовий мед","From leafy woods in early summer","Із листяних лісів на початку літа","Warms from the inside","Зігріває зсередини"),
     ("meadow",(0xFFCC58,0xF2A82C,0xC47C18),0x6E4410,(0xA8C0FF,0x5C7CE8,0xFFF0A0),"Meadow Honey","Лучний мед","From a meadow of many flowers","Із лугу, де багато різних квітів","Puts a spring in your step","Додає жвавості ногам"),
     ("sunflower",(0xFFE040,0xFFC014,0xDC9208),0x7E5204,(0xFFF678,0xFFFFB0,0x5E3818),"Sunflower Honey","Соняшниковий мед","From sunflowers","Із соняшників","Makes hands quicker","Руки працюють швидше"),
     ("heather",(0xCC7836,0xA04E1E,0x703214),0x3E1A0A,(0xE4B4F0,0xB46CD0,0xFFE4A0),"Heather Honey","Вересовий мед","From heath and dark woods in late summer","Із вересу й темних лісів наприкінці літа","Refreshes on hot days","Освіжає в спеку"))
    for id,(a,b,d),e,(w,p,y),en,uk,from_en,from_uk,help_en,help_uk in KINDS:
        k.pixels(jar,dict(glass,a=a,b=b,d=d,e=e,w=w,p=p,y=y)).save(k.TX+f'item/{id}_honey.png'); k.item(id+"_honey")
        k.both("livingseasons.honey."+id,en,uk); k.both(f"livingseasons.honey.{id}.about",from_en,from_uk); k.both(f"livingseasons.honey.{id}.help",help_en,help_uk)
    k.w(k.TB+'honey/blossoms.json',k.tag(["minecraft:"+n for n in("cherry_leaves","flowering_azalea","flowering_azalea_leaves","pink_petals","peony","lilac")]))
    k.w(k.TB+'honey/heath.json',k.tag(["minecraft:"+n for n in("spruce_leaves","dark_oak_leaves","fern","large_fern")]+["livingseasons:blueberry_bush","livingseasons:blackberry_bush"]))
    setting(k,"kindsOfHoney","Kinds of Honey","Сорти меду","What blooms around a hive decides which honey it gives.","Який буде мед, залежить від того, що цвіте біля вулика.")
