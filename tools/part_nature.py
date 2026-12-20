"""Birch sap, mushrooms and berries, morning mist and honey."""
import json,random
from PIL import Image

def build(k):
    sap(k)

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
