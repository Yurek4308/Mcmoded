"""Makes every texture, model, recipe and translation of the mod. Run it from the root of the project: python3 tools/resources.py"""
import json,os,random
R='src/main/resources/'
def w(p,o):
    p=R+p; os.makedirs(os.path.dirname(p),exist_ok=True)
    open(p,'w',encoding='utf-8').write(json.dumps(o,indent=2,ensure_ascii=False)+'\n')
plants="""short_grass fern dead_bush dandelion torchflower poppy blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip
pink_tulip oxeye_daisy cornflower wither_rose lily_of_the_valley brown_mushroom red_mushroom oak_sapling spruce_sapling birch_sapling
jungle_sapling acacia_sapling cherry_sapling dark_oak_sapling wheat carrots potatoes beetroots torchflower_crop melon_stem pumpkin_stem
attached_melon_stem attached_pumpkin_stem sweet_berry_bush sunflower lilac rose_bush peony tall_grass large_fern pitcher_plant
pink_petals""".split()
A='assets/livingseasons/'; D='data/livingseasons/'
# Not required, because the blocks are made while the game starts.
snowy=[{"id":"livingseasons:"+p,"required":False} for p in ["snowy_"+p for p in plants]+["low_snow"]]
tag=lambda v:{"replace":False,"values":v}
T='data/minecraft/tags/block/'
w(T+'snow.json',tag(snowy)); w(T+'mineable/shovel.json',tag(snowy+['livingseasons:roof_snow','livingseasons:scorched_earth']))
w(T+'ice.json',tag(["livingseasons:river_ice"])); w(T+'mineable/pickaxe.json',tag(["livingseasons:river_ice","livingseasons:icicle"]+["livingseasons:"+n+"_jar" for n in("firefly","amber_firefly","blue_firefly","glowworm")]))
w(T+'snow_layer_cannot_survive_on.json',tag(["livingseasons:river_ice"]))
en={"spring":"Spring","summer":"Summer","autumn":"Autumn","winter":"Winter"}
uk={"spring":"Весна","summer":"Літо","autumn":"Осінь","winter":"Зима"}
def lang(s,ice,fmt,cmd,beg):
    d={"livingseasons.season."+k:v for k,v in s.items()}
    d["livingseasons.command.season"]=cmd
    d.update({"livingseasons.message.begins."+k:v for k,v in beg.items()})
    d["block.livingseasons.river_ice"]=ice
    d["block.livingseasons.snowy_plant"]=fmt
    return d
EN=(lang(en,"River Ice","%s in Snow","Season: %s (%s%%)",{"spring":"Spring has come. The snow begins to melt.","summer":"Summer has come.","autumn":"Autumn has come. The mountain tops turn first.","winter":"Winter has come. Nothing grows under the open sky."}))
UK=(lang(uk,"Річковий лід","%s у снігу","Пора року: %s (%s%%)",{"spring":"Настала весна. Сніг починає танути.","summer":"Настало літо.","autumn":"Настала осінь. Першими жовтіють вершини гір.","winter":"Настала зима. Просто неба нічого не росте."}))

from PIL import Image
import random
M=A+'models/'; B='livingseasons:block/'
face=lambda t,**k:dict(texture=t,**k)
# river ice with cracks
w(A+'blockstates/river_ice.json',{"variants":{"cracks=%d"%i:{"model":"minecraft:block/ice" if i==0 else B+"river_ice_cracks_%d"%i} for i in range(4)}})
sides=["down","up","north","south","west","east"]
for i in(1,2,3):
    w(M+f'block/river_ice_cracks_{i}.json',{"parent":"minecraft:block/block","textures":{"ice":"minecraft:block/ice","particle":"minecraft:block/ice","cracks":B+f"cracks_{i}"},"elements":[
     {"from":[0,0,0],"to":[16,16,16],"faces":{f:face("#ice",cullface=f) for f in sides}},
     {"from":[0,16.01,0],"to":[16,16.01,16],"faces":{"up":face("#cracks",uv=[0,0,16,16])}}]})
# snow on stairs and slabs
rot={"east":0,"south":90,"west":180,"north":270}
# boxes as x0, z0, x1, z1 and whether they lie on the high half of the block below; for stairs that climb to the east
SHAPES={"straight":[(8,0,16,16,1),(0,0,8,16,0)],"outer":[(8,8,16,16,1),(0,0,16,8,0),(0,8,8,16,0)],
 "inner":[(8,0,16,16,1),(0,8,8,16,1),(0,0,8,8,0)],"slab":[(0,0,16,16,0)]}
FORMS={"straight":("straight",0),"outer_right":("outer",0),"outer_left":("outer",270),"inner_right":("inner",0),"inner_left":("inner",270),"slab":("slab",0)}
for shape,boxes in SHAPES.items():
    for n in range(1,9):
        # four layers follow the stairs, more than that fill them up
        top=n*2; low=-8+n*2 if n<=4 else (n-4)*4; el=[]
        for x0,z0,x1,z1,high in boxes:
            y0,y1=(0,top) if high else (-8,low)
            def side(u0,u1): return face("#snow",uv=[u0,max(0,16-(y1-y0)),u1,16])
            el.append({"from":[x0,y0,z0],"to":[x1,y1,z1],"faces":{"up":dict(face("#snow",uv=[x0,z0,x1,z1]),**({"cullface":"up"} if y1==16 else {})),
              "north":side(16-x1,16-x0),"south":side(x0,x1),"west":side(z0,z1),"east":side(16-z1,16-z0)}})
        w(M+f'block/roof_snow_{shape}_{n}.json',{"parent":"minecraft:block/block","textures":{"snow":"minecraft:block/snow","particle":"minecraft:block/snow"},"elements":el})
v={}
for form,(shape,turn) in FORMS.items():
    for d,r in rot.items():
        for n in range(1,9):
            m={"model":B+f"roof_snow_{shape}_{n}"}; y=(r+turn)%360
            if y and shape!="slab": m["y"]=y
            v[f"facing={d},form={form},layers={n}"]=m
w(A+'blockstates/roof_snow.json',{"variants":v})
# leaf piles
KINDS=("orange","yellow","red","brown")
v={}
for kind in KINDS:
    for n in range(1,9):
        v[f"kind={kind},layers={n}"]=[{"model":B+f"leaf_pile_{kind}_{n}_{k}","y":y} if y else {"model":B+f"leaf_pile_{kind}_{n}_{k}"} for k in(0,1) for y in(0,90,180,270)]
        for k in(0,1):
            tx={"pile":B+f"leaf_pile_{kind}_{k}","thin":B+f"leaf_litter_{kind}_{k}","thick":B+f"leaf_litter_{kind}_{k+2}","particle":B+f"leaf_pile_{kind}_{k}"}
            flat=lambda y,t,uv=(0,0,16,16),box=(0,0,16,16):{"from":[box[0],y,box[1]],"to":[box[2],y,box[3]],"shade":False,"faces":{"up":face(t,uv=list(uv))}}
            if n==1: el=[flat(.25,"#thin")]
            elif n==2: el=[flat(.3,"#thick"),flat(1.1,"#thin",(16,16,0,0))]
            else:
                h=2*n-1 if n<8 else 16; s=[0,16-h,16,16]
                el=[{"from":[0,0,0],"to":[16,h,16],"faces":dict({"up":face("#pile",uv=[0,0,16,16])},**{f:face("#pile",uv=s,cullface=f) for f in("north","south","west","east")})}]
                if n<8:   # loose leaves on top and around the foot, so that it does not look like a box
                    el+=[flat(h+.7,"#thin"),flat(.5,"#thick",(0,0,16,5),(0,-5,16,0)),flat(.5,"#thick",(0,11,16,16),(0,16,16,21)),flat(.5,"#thick",(0,0,5,16),(-5,0,0,16)),flat(.5,"#thick",(11,0,16,16),(16,0,21,16))]
            w(M+f'block/leaf_pile_{kind}_{n}_{k}.json',{"parent":"minecraft:block/block","textures":tx,"elements":el})
w(A+'blockstates/leaf_pile.json',{"variants":v})
w(M+'item/leaf_pile.json',{"parent":B+"leaf_pile_orange_4_0"})
for k in range(3):
    w(M+f'block/branches_{k}.json',{"parent":"minecraft:block/leaves","textures":{"all":B+f"branches_{k}"}})
w(A+'blockstates/flood_water.json',{"variants":{"":{"model":"minecraft:block/water"}}})
w(A+'blockstates/scorched_earth.json',{"variants":{"":[{"model":B+"scorched_earth"}]+[{"model":B+"scorched_earth","y":y} for y in(90,180,270)]}})
w(M+'block/scorched_earth.json',{"parent":"minecraft:block/cube_all","textures":{"all":B+"scorched_earth"}})
fire=[{"apply":[{"model":"minecraft:block/fire_floor0"},{"model":"minecraft:block/fire_floor1"}]}]
for y in(0,90,180,270):
    fire.append({"apply":[dict({"model":"minecraft:block/"+m},**({"y":y} if y else {})) for m in("fire_side0","fire_side1","fire_side_alt0","fire_side_alt1")]})
w(A+'blockstates/grass_fire.json',{"multipart":fire})
w(A+'particles/autumn_leaf.json',{"textures":["livingseasons:autumn_leaf_%d"%i for i in range(3)]})
one=lambda item,**k:{"type":"minecraft:block","pools":[dict({"rolls":1,"entries":[{"type":"minecraft:item","name":item}],"conditions":[{"condition":"minecraft:survives_explosion"}]},**k)]}
w(D+'loot_table/blocks/leaf_pile.json',one("livingseasons:leaf_pile"))
w(D+'loot_table/blocks/scorched_earth.json',one("minecraft:dirt"))
w(D+'loot_table/blocks/roof_snow.json',one("minecraft:snowball"))
bare=[]
w(T+'mineable/hoe.json',tag(bare+["livingseasons:leaf_pile"])); w(T+'dirt.json',tag(["livingseasons:scorched_earth"]))
w(T+'fire.json',tag(["livingseasons:grass_fire"])); w(T+'replaceable_by_trees.json',tag(bare+["livingseasons:leaf_pile"]))
EN.update({"block.livingseasons.leaf_pile":"Leaf Pile","block.livingseasons.roof_snow":"Snow on a Roof","block.livingseasons.flood_water":"Meltwater","block.livingseasons.grass_fire":"Grass Fire","block.livingseasons.scorched_earth":"Scorched Earth","block.livingseasons.bare_branches":"Bare Branches (%s)",
"livingseasons.command.not_winter":"That only happens in winter. Try /season set winter first.","livingseasons.command.wildfire":"Lightning has struck the dry grass!","livingseasons.command.not_dry":"The grass only burns in late summer without rain. Try /season set summer 80 first.","livingseasons.command.no_grass":"There is no open grass nearby."})
UK.update({"block.livingseasons.leaf_pile":"Купа листя","block.livingseasons.roof_snow":"Сніг на даху","block.livingseasons.flood_water":"Тала вода","block.livingseasons.grass_fire":"Пожежа в траві","block.livingseasons.scorched_earth":"Згарище","block.livingseasons.bare_branches":"Голі гілки (%s)",
"livingseasons.command.not_winter":"Таке буває лише взимку. Спершу напиши /season set winter","livingseasons.command.wildfire":"Блискавка влучила в суху траву!","livingseasons.command.not_dry":"Трава горить лише наприкінці літа й без дощу. Спершу напиши /season set summer 80","livingseasons.command.no_grass":"Поруч немає відкритої трави."})

sev=("light","moderate","severe","extreme")
def wx(d,sevs,names,dirs,rest):
    d.update({"livingseasons.severity."+s:n for s,n in zip(sev,sevs)}); d.update({"livingseasons.weather."+k:v for k,v in names.items()})
    d.update({"livingseasons.direction."+k:v for k,v in dirs.items()}); d.update(rest)
wx(EN,("light","moderate","severe","extreme"),dict(clear="clear sky",windy="wind (%s)",fog="fog (%s)",heatwave="heat wave (%s)",drizzle="drizzle (%s)",rain="rain (%s)",downpour="downpour (%s)",thunderstorm="thunderstorm (%s)",hail="hail (%s)",snowfall="snowfall (%s)",blizzard="blizzard (%s)",sleet="sleet (%s)"),
 dict(north="north",south="south",east="east",west="west"),{"livingseasons.command.weather":"Weather: %s. Wind to the %s, %s%%. About %s min left.","livingseasons.command.weather_off":"Seasonal weather is switched off in config/livingseasons.json.","livingseasons.message.warning":"Weather warning: %s","death.attack.livingseasons.hail":"%1$s was beaten down by hail","death.attack.livingseasons.hail.player":"%1$s was beaten down by hail while fighting %2$s"})
wx(UK,("слабко","помірно","сильно","жахливо"),dict(clear="ясно",windy="вітер (%s)",fog="туман (%s)",heatwave="спека (%s)",drizzle="мряка (%s)",rain="дощ (%s)",downpour="злива (%s)",thunderstorm="гроза (%s)",hail="град (%s)",snowfall="снігопад (%s)",blizzard="хуртовина (%s)",sleet="мокрий сніг (%s)"),
 dict(north="північ",south="південь",east="схід",west="захід"),{"livingseasons.command.weather":"Погода: %s. Вітер на %s, %s%%. Лишилося приблизно %s хв.","livingseasons.command.weather_off":"Сезонну погоду вимкнено в config/livingseasons.json.","livingseasons.message.warning":"Увага, погода: %s","death.attack.livingseasons.hail":"%1$s гине під градом","death.attack.livingseasons.hail.player":"%1$s гине під градом у бою з %2$s"})
w(A+'particles/hailstone.json',{"textures":["livingseasons:hailstone_0","livingseasons:hailstone_1"]})
w(D+'damage_type/hail.json',{"message_id":"livingseasons.hail","exhaustion":0.1,"scaling":"never"})
w(D+'damage_type/icicle.json',{"message_id":"livingseasons.icicle","exhaustion":0.1,"scaling":"never"}); w('data/minecraft/tags/damage_type/damages_helmet.json',tag(["livingseasons:icicle"]))
for k in("heatstroke","thirst"): w(D+f'damage_type/{k}.json',{"message_id":"livingseasons."+k,"exhaustion":0.0,"scaling":"never"})
w('data/minecraft/tags/damage_type/no_knockback.json',tag(["livingseasons:hail","livingseasons:icicle","livingseasons:heatstroke","livingseasons:thirst"]))
for t in("bypasses_armor","bypasses_effects","bypasses_enchantments"): w(f'data/minecraft/tags/damage_type/{t}.json',tag(["livingseasons:heatstroke","livingseasons:thirst"]))
TB=D+'tags/block/'
w(TB+'deciduous_leaves.json',tag(["minecraft:%s_leaves"%t for t in("oak","dark_oak","birch","cherry","acacia")]))
w(TB+'evergreen_leaves.json',tag(["minecraft:%s_leaves"%t for t in("spruce","jungle","mangrove","azalea","flowering_azalea")]))
w(TB+'heat/strong.json',tag(["minecraft:lava_cauldron"])); w(TB+'heat/medium.json',tag([])); w(TB+'heat/weak.json',tag([]))
w(TB+'windows.json',tag([])); w(TB+'not_windows.json',tag([]))
w(TB+'cold.json',tag(["minecraft:packed_ice","minecraft:blue_ice","minecraft:powder_snow"]))
EN["block.livingseasons.hailstones"]="Hailstones"; UK["block.livingseasons.hailstones"]="Град"
w('data/minecraft/tags/block/combination_step_sound_blocks.json',tag(["livingseasons:hailstones"]))
w(D+'loot_table/blocks/hailstones.json',{"type":"minecraft:block","pools":[]})
# hailstones: round stones, each drawn from the sides and from above
hv={}
def stone(el,x,z,size,angle,ball):
    h=size/2; uv=(0,0,4,4) if ball==0 else (4,0,8,4) if ball==1 else (8,0,12,4)
    for turn in(angle,angle-90 if angle>0 else angle+90):
        if abs(turn)>45: turn=45 if turn>0 else -45
        el.append({"from":[round(x-h,2),0,z],"to":[round(x+h,2),round(size,2),z],"shade":False,"rotation":{"origin":[x,0,z],"axis":"y","angle":turn},
          "faces":{f:face("#hail",uv=list(uv)) for f in("north","south")}})
    el.append({"from":[round(x-h,2),round(size*.55,2),round(z-h,2)],"to":[round(x+h,2),round(size*.55,2),round(z+h,2)],"shade":False,"faces":{"up":face("#hail",uv=list(uv))}})
for n,count in((1,4),(2,9),(3,15),(4,24)):
    hv[f"amount={n}"]=[dict({"model":B+f"hailstones_{n}_{k}"},**({"y":y} if y else {})) for k in range(3) for y in(0,90,180,270)]
    for k in range(3):
        random.seed(n*100+k); el=[]; spots=[]; tries=0
        while len(spots)<count and tries<4000:
            tries+=1
            size=random.choice((1.4,1.8,1.8,2.2,2.2,2.6)+((3,3.4) if n>2 else ()))
            x=round(random.uniform(size*.55,16-size*.55),1); z=round(random.uniform(size*.55,16-size*.55),1)
            if any((x-a)**2+(z-b)**2<((size+c)*.46)**2 for a,b,c in spots): continue
            spots.append((x,z,size))
        for x,z,size in spots: stone(el,x,z,size,45,random.randrange(3))
        w(M+f'block/hailstones_{n}_{k}.json',{"ambientocclusion":False,"textures":{"hail":B+"hailstones","particle":B+"hail_dust"},"elements":el})
w(A+'blockstates/hailstones.json',{"variants":hv})
# mud
mv={}
for n in(1,2,3):
    mv[f"size={n}"]=[dict({"model":B+f"mud_puddle_{n}_{k}"},**({"y":y} if y else {})) for k in(0,1) for y in(0,90,180,270)]
    for k in(0,1):
        w(M+f'block/mud_puddle_{n}_{k}.json',{"ambientocclusion":False,"textures":{"mud":B+f"mud_puddle_{n}_{k}","particle":"minecraft:block/mud"},
          "elements":[{"from":[0,0.3,0],"to":[16,0.3,16],"shade":False,"faces":{"up":face("#mud",uv=[0,0,16,16]),"down":face("#mud",uv=[0,16,16,0])}}]})
w(A+'blockstates/mud_puddle.json',{"variants":mv})
w(T+'inside_step_sound_blocks.json',tag(["livingseasons:mud_puddle"]))
# instruments and the sled
def item(name,**k): w(M+f'item/{name}.json',dict({"parent":"minecraft:item/generated","textures":{"layer0":"livingseasons:item/"+name}},**k))
def dial(name,key,steps):
    item(name,overrides=[{"predicate":{"livingseasons:"+key:at},"model":f"livingseasons:item/{name}_{i}"} for i,at in enumerate(steps)])
    for i in range(len(steps)): w(M+f'item/{name}_{i}.json',{"parent":"minecraft:item/generated","textures":{"layer0":f"livingseasons:item/{name}_{i}"}})
dial("season_clock","year",[0]+[(i-.5)/16 for i in range(1,16)]); dial("calendar","season",(0,.25,.5,.75)); dial("thermometer","temperature",(0,.2,.4,.6,.8)); dial("barometer","pressure",(0,.2,.4,.6,.8))
for name,face0 in(("calendar",1),("season_clock",6),("thermometer",2),("barometer",2)):
    p=R+M+f'item/{name}.json'; o=json.load(open(p)); o["textures"]["layer0"]=f"livingseasons:item/{name}_{face0}"; open(p,'w').write(json.dumps(o,indent=2)+'\n')
item("sled"); item("mud_ball")
w(M+'item/snowdrop.json',{"parent":"minecraft:item/generated","textures":{"layer0":B+"snowdrop"}})
w(M+'block/snowdrop.json',{"parent":"minecraft:block/cross","textures":{"cross":B+"snowdrop"}})
w(A+'blockstates/snowdrop.json',{"variants":{"":{"model":B+"snowdrop"}}})
w(D+'loot_table/blocks/snowdrop.json',one("livingseasons:snowdrop"))
w(T+'small_flowers.json',tag(["livingseasons:snowdrop"])); w('data/minecraft/tags/item/small_flowers.json',tag(["livingseasons:snowdrop"]))
for name,count in(("fluff",3),("gossamer",3),("petal",3),("sand",2)): w(A+f'particles/{name}.json',{"textures":[f"livingseasons:{name}_{i}" for i in range(count)]})
def recipe(name,pattern,key,hint):
    w(D+f'recipe/{name}.json',{"type":"minecraft:crafting_shaped","category":"equipment","pattern":pattern,"key":{k:({"tag":v[1:]} if v[0]=='#' else {"item":v}) for k,v in key.items()},"result":{"id":"livingseasons:"+name,"count":1}})
    w(D+f'advancement/recipes/tools/{name}.json',{"parent":"minecraft:recipes/root","criteria":{"has_ingredient":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"items":hint}]}},
      "has_the_recipe":{"trigger":"minecraft:recipe_unlocked","conditions":{"recipe":"livingseasons:"+name}}},"requirements":[["has_the_recipe","has_ingredient"]],"rewards":{"recipes":["livingseasons:"+name]}})
recipe("calendar",[" S ","PIP","PPP"],{"S":"minecraft:string","P":"minecraft:paper","I":"minecraft:ink_sac"},"minecraft:paper")
recipe("season_clock",[" L ","DKF"," S "],{"K":"minecraft:clock","D":"#minecraft:small_flowers","F":"minecraft:wheat","L":"#minecraft:leaves","S":"minecraft:snowball"},"minecraft:clock")
recipe("thermometer",["G","R","N"],{"G":"minecraft:glass_pane","R":"minecraft:redstone","N":"minecraft:iron_nugget"},"minecraft:redstone")
recipe("barometer",[" C ","CKC"," C "],{"C":"minecraft:copper_ingot","K":"minecraft:compass"},"minecraft:compass")
recipe("sled",["S S","PPP","RRR"],{"S":"minecraft:string","P":"#minecraft:planks","R":"minecraft:stick"},"minecraft:snowball")
# warm clothes and tea
def shapeless(name,parts,hint):
    w(D+f'recipe/{name}.json',{"type":"minecraft:crafting_shapeless","category":"misc","ingredients":parts,"result":{"id":"livingseasons:"+name,"count":1}})
    unlock(name,hint)
def unlock(name,hint):
    w(D+f'advancement/recipes/tools/{name}.json',{"parent":"minecraft:recipes/root","criteria":{"has_ingredient":{"trigger":"minecraft:inventory_changed","conditions":{"items":[{"items":hint}]}},
      "has_the_recipe":{"trigger":"minecraft:recipe_unlocked","conditions":{"recipe":"livingseasons:"+name}}},"requirements":[["has_the_recipe","has_ingredient"]],"rewards":{"recipes":["livingseasons:"+name]}})
WOOL={"W":"#minecraft:wool"}
recipe("warm_hat",["WWW","W W"],WOOL,"#minecraft:wool")
recipe("scarf",["WWW","  W"],WOOL,"#minecraft:wool")
recipe("mittens",["WSW"],dict(WOOL,S="minecraft:string"),"#minecraft:wool")
recipe("felt_boots",["W W","W W"],WOOL,"#minecraft:wool")
WATER={"fabric:type":"fabric:components","base":{"item":"minecraft:potion"},"components":{"minecraft:potion_contents":{"potion":"minecraft:water"}}}
for tea,part in(("herb_tea",{"tag":"minecraft:small_flowers"}),("berry_tea",{"item":"minecraft:sweet_berries"})):
    shapeless("cold_"+tea,[WATER,part,part,{"item":"minecraft:sugar"}],part.get("item") or "#"+part["tag"])
    for kind,ticks in(("smelting",200),("smoking",100),("campfire_cooking",300)):
        name=tea if kind=="smelting" else tea+"_from_"+kind
        w(D+f'recipe/{name}.json',{"type":"minecraft:"+kind,"category":"food","ingredient":{"item":"livingseasons:cold_"+tea},"result":{"id":"livingseasons:"+tea},"experience":0.1,"cookingtime":ticks})
        unlock(name,"livingseasons:cold_"+tea)
# light clothes, and tea with ice
recipe("straw_hat",[" W ","WWW"],{"W":"minecraft:wheat"},"minecraft:wheat")
recipe("linen_shirt",["S S","SRS","SSS"],{"S":"minecraft:string","R":"minecraft:red_dye"},"minecraft:string")
recipe("sandals",["S S","L L"],{"S":"minecraft:string","L":"minecraft:leather"},"minecraft:leather")
shapeless("iced_tea",[[{"item":"livingseasons:cold_herb_tea"},{"item":"livingseasons:cold_berry_tea"}],[{"item":"minecraft:ice"},{"item":"minecraft:snowball"},{"item":"livingseasons:icicle"}]],"livingseasons:cold_herb_tea")
DRESS=("warm_hat","scarf","mittens","felt_boots","straw_hat","linen_shirt","sandals")
for name in DRESS+("wool_undersuit","fur_undersuit","linen_undersuit","ice_undersuit","all_season_undersuit"): w(M+f'item/{name}.json',{"parent":"minecraft:item/generated","textures":{"layer0":f"livingseasons:item/{name}","layer1":f"livingseasons:item/{name}_trim"}})
for name in("herb_tea","berry_tea","cold_herb_tea","cold_berry_tea","iced_tea","warped_juice","flask","fan","icicle","firefly_jar","amber_firefly_jar","blue_firefly_jar","glowworm_jar"): item(name)
TI=D+'tags/item/'
def loose(must,may): return {"replace":False,"values":must+[{"id":i,"required":False} for i in may]}
w(TI+'drinks.json',loose(["minecraft:potion","minecraft:milk_bucket"]+["livingseasons:"+n for n in("herb_tea","berry_tea","cold_herb_tea","cold_berry_tea","iced_tea","warped_juice")],["#c:drinks","farmersdelight:apple_cider","farmersdelight:melon_juice","farmersdelight:hot_cocoa"]))
w(TI+'juicy.json',loose(["livingseasons:icicle","minecraft:honey_bottle","minecraft:melon_slice","minecraft:mushroom_stew","minecraft:rabbit_stew","minecraft:beetroot_soup","minecraft:suspicious_stew"],["#c:foods/soup"]))
w(TI+'fruits.json',loose(["minecraft:apple","minecraft:golden_apple","minecraft:enchanted_golden_apple","minecraft:sweet_berries","minecraft:glow_berries","minecraft:carrot"],["#c:foods/fruit","#c:foods/berry"]))
w('data/minecraft/tags/item/dyeable.json',tag(["livingseasons:"+n for n in DRESS+("wool_undersuit","fur_undersuit","linen_undersuit","ice_undersuit","all_season_undersuit")]))
w(D+'tags/item/warm_armor.json',tag([])); w(D+'tags/item/heatproof_armor.json',tag(["minecraft:netherite_"+n for n in("helmet","chestplate","leggings","boots")]))
w(D+'tags/item/cold_food.json',tag(["livingseasons:icicle"])); w(D+'tags/item/fur.json',tag(["minecraft:rabbit_hide"])); w(D+'tags/item/cold_lining.json',tag(["minecraft:packed_ice","minecraft:blue_ice"]))
# suits for below the armour, and what else helps against the heat
w(D+'recipe/take_lining_out.json',{"type":"livingseasons:take_lining_out","category":"equipment"})
recipe("wool_undersuit",["W W","WWW","W W"],WOOL,"#minecraft:wool")
recipe("fur_undersuit",["F F"," S ","F F"],{"F":"#livingseasons:fur","S":"livingseasons:wool_undersuit"},"#livingseasons:fur")
recipe("linen_undersuit",["S S","SSS","S S"],{"S":"minecraft:string"},"minecraft:string")
recipe("ice_undersuit",["I I"," S ","I I"],{"I":"#livingseasons:cold_lining","S":"livingseasons:linen_undersuit"},"#livingseasons:cold_lining")
recipe("all_season_undersuit",[" A ","WRI"," A "],{"A":"minecraft:amethyst_shard","R":"minecraft:redstone","W":"livingseasons:wool_undersuit","I":"livingseasons:ice_undersuit"},"livingseasons:ice_undersuit")
for name in("fur_undersuit","ice_undersuit","all_season_undersuit"):   # these keep the enchantments and the dye of what they are made of
    made=json.load(open(R+D+f'recipe/{name}.json')); w(D+f'recipe/{name}.json',{"type":"livingseasons:improved_clothes","pattern":made["pattern"],"key":made["key"],"result":made["result"]})
recipe("flask",[" S ","LGL"," L "],{"S":"minecraft:string","L":"minecraft:leather","G":"minecraft:glass_bottle"},"minecraft:leather")
recipe("fan",["PPP","PPP"," S "],{"P":"minecraft:paper","S":"minecraft:stick"},"minecraft:paper")
shapeless("warped_juice",[{"item":"minecraft:glass_bottle"},{"item":"minecraft:warped_fungus"},{"item":"minecraft:warped_fungus"},{"item":"minecraft:twisting_vines"}],"minecraft:warped_fungus")
for size in(32,64): w(f'resourcepacks/hd{size}/pack.mcmeta',{"pack":{"pack_format":34,"description":{"translate":"livingseasons.pack.about"}}})
w(D+'tags/block/cold_fire.json',tag(["minecraft:soul_fire","minecraft:soul_campfire","minecraft:soul_torch","minecraft:soul_wall_torch","minecraft:soul_lantern"]))
# enchantments
def enchantment(name,items,slots,weight,cost,step,anvil):
    w(D+f'enchantment/{name}.json',{"description":{"translate":"enchantment.livingseasons."+name},"supported_items":"#livingseasons:enchantable/"+items,"weight":weight,"max_level":3,
      "min_cost":{"base":cost,"per_level_above_first":step},"max_cost":{"base":cost+25,"per_level_above_first":step},"anvil_cost":anvil,"slots":slots})
enchantment("thermoregulation","temperature",["armor"],5,6,9,2); enchantment("dew","thirst",["head"],3,10,10,2)
UNDERSUITS=tuple(k+"_undersuit" for k in("wool","fur","linen","ice","all_season"))
w(D+'tags/item/enchantable/temperature.json',tag(["#minecraft:enchantable/armor"]+["livingseasons:"+n for n in DRESS+UNDERSUITS])); w(D+'tags/item/enchantable/thirst.json',tag(["#minecraft:enchantable/head_armor","livingseasons:warm_hat","livingseasons:straw_hat"]))
for t in("in_enchanting_table","tradeable","on_random_loot","non_treasure"): w(f'data/minecraft/tags/enchantment/{t}.json',tag(["livingseasons:thermoregulation","livingseasons:dew"]))
# icicles: a few under every eave, longer ones with the main one in the middle, so that it can go on in the block below
def icicle(el,r,cx,cz,wide,length,tip=True):
    top=16.0; angle=r.choice((0,22.5,45,-22.5))
    parts=((.38,1.0),(.34,.68),(.28,.36)) if tip else ((.5,1.0),(.5,.8))
    for share,thin in parts:
        h=length*share; a=max(.7,wide*thin)/2; u=r.randrange(0,12); bottom=max(0,top-h); v0,v1=round(16-top,2),round(16-bottom,2)
        f={d:face("#icicle",uv=[u,v0,round(u+2*a,2),v1]) for d in("north","south","east","west")}; f["down"]=face("#icicle",uv=[u,14,round(u+2*a,2),round(14+2*a,2)])
        e={"from":[round(cx-a,2),round(bottom,2),round(cz-a,2)],"to":[round(cx+a,2),round(top,2),round(cz+a,2)],"faces":f}
        if angle: e["rotation"]={"origin":[cx,8,cz],"axis":"y","angle":angle}
        el.append(e); top=bottom
def cluster(r,length):
    el=[]; spots=[(x,z) for x in(3.2,8,12.8) for z in(3.2,8,12.8) if (x,z)!=(8,8)]; r.shuffle(spots)
    jitter=lambda v: round(v+r.uniform(-1,1),1)
    if length==1: small=[(r.uniform(2.5,5),1.6) for _ in range(4)]; big=[]
    elif length==2: small=[(r.uniform(2.5,5.5),1.6) for _ in range(3)]; big=[(r.uniform(8,10),2.4),(r.uniform(6,8),2.0)]
    else: small=[(r.uniform(3,6),1.6) for _ in range(3)]; big=[(r.uniform(9,12),2.4),(r.uniform(6,8),2.0)]; icicle(el,r,8,8,3.2,16 if length==4 else 15.5,length<4)
    for h,wide in big+small:
        x,z=spots.pop(); icicle(el,r,jitter(x),jitter(z),wide,h)
    return el
iv={}
for n in range(1,5):
    models=[]
    for k in range(3):
        w(M+f'block/icicle_{n}_{k}.json',{"ambientocclusion":False,"textures":{"icicle":B+"icicle","particle":B+"icicle"},"elements":cluster(random.Random(n*91+k),n)})
        models+=[dict({"model":B+f"icicle_{n}_{k}"},**({"y":y} if y else {})) for y in(0,90,180,270)]
    iv[f"length={n},tail=false"]=models
    el=[]; icicle(el,random.Random(n*7),8,8,2.5,(5,10,15,16)[n-1],n<4)
    w(M+f'block/icicle_tail_{n}.json',{"ambientocclusion":False,"textures":{"icicle":B+"icicle","particle":B+"icicle"},"elements":el}); iv[f"length={n},tail=true"]={"model":B+f"icicle_tail_{n}"}
w(A+'blockstates/icicle.json',{"variants":iv})
w(D+'loot_table/blocks/icicle.json',{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"livingseasons:icicle"}],"conditions":[{"condition":"minecraft:inverted","term":{"condition":"minecraft:block_state_property","block":"livingseasons:icicle","properties":{"length":"1"}}}]}]})
# the jar with fireflies: glass, a cork, some grass inside and, when it hangs, a wire
def jar(up,kind):
    J="#jar"; box=lambda a,b,f: {"from":[a[0],a[1]+up,a[2]],"to":[b[0],b[1]+up,b[2]],"faces":f}
    side=lambda uv:{d:face(J,uv=uv) for d in("north","south","east","west")}
    el=[box((5,0,5),(11,7,11),dict(side([0,0,6,7]),up=face(J,uv=[6,0,12,6]),down=face(J,uv=[6,0,12,6]))),box((6,7,6),(10,9,10),dict(side([0,8,4,10]),up=face(J,uv=[4,8,8,12])))]
    for x0,z0,x1,z1 in((5.5,8,10.5,8),(8,5.5,8,10.5)):
        d=("north","south") if z0==z1 else ("east","west"); el.append({"from":[x0,up,z0],"to":[x1,up+5,z1],"shade":False,"faces":{k:face(J,uv=[8,7,13,12] if k in("north","east") else [13,7,8,12]) for k in d}})
    if up: el.append({"from":[6.5,10,8],"to":[9.5,16,8],"rotation":{"origin":[8,8,8],"axis":"y","angle":45},"shade":False,"faces":{k:face(J,uv=[13,0,16,6]) for k in("north","south")}})
    return {"ambientocclusion":False,"textures":{"jar":B+kind+"_jar","particle":B+kind+"_jar"},"elements":el}
for kind in("firefly","amber_firefly","blue_firefly","glowworm"):
    w(M+f'block/{kind}_jar.json',jar(0,kind)); w(M+f'block/hanging_{kind}_jar.json',jar(1,kind))
    w(A+f'blockstates/{kind}_jar.json',{"variants":{"hanging=false":{"model":B+kind+"_jar"},"hanging=true":{"model":B+"hanging_"+kind+"_jar"}}})
    w(D+f'loot_table/blocks/{kind}_jar.json',one(f"livingseasons:{kind}_jar"))
for name,textures in(("firefly",["firefly"]),("jar_firefly",["firefly"]),("butterfly",[f"butterfly_{i}" for i in range(6)]),("moth",["moth"])): w(A+f'particles/{name}.json',{"textures":["livingseasons:"+n for n in textures]})
# sounds
SOUND={"weather.wind":("weather/wind",1,16),"weather.blizzard":("weather/blizzard",1,16),"weather.hail":("weather/hail",1,16),"weather.sandstorm":("weather/sandstorm",1,16),"weather.tornado":("weather/tornado",1,160),
 "weather.avalanche":("weather/avalanche",2,128),"ambient.cicadas":("ambient/cicadas",1,16),"ambient.crickets":("ambient/crickets",1,16),"ambient.cricket":("ambient/cricket",4,16),"ambient.aurora":("ambient/aurora",1,16),"entity.sled.glide":("entity/sled_glide",1,24),
 "block.roof_snow.slide":("block/roof_slide",2,32),"block.river_ice.crack":("block/ice_crack",3,24),"block.river_ice.break":("block/ice_break",2,24),"block.leaf_pile.rustle":("block/leaves",3,16)}
SOUND.update({"weather.rain.soft":("weather/rain_soft",1,16),"weather.rain.heavy":("weather/rain_heavy",1,16),"weather.rain.roof":("weather/rain_roof",1,16),"weather.rain.leaves":("weather/rain_leaves",1,16),
 "weather.rain.window":("weather/window",6,16),"block.window.wipe":("block/wipe",4,16),"step.snow":("step/snow",6,16),"step.mud":("step/mud",6,16),"step.wet":("step/wet",6,16),
 "step.snow.soft":("step/snow_soft",4,16),"step.mud.soft":("step/mud_soft",4,16),"step.wet.soft":("step/wet_soft",4,16),"step.leaves.soft":("step/leaves_soft",4,16)})
# the rain of the game itself, with more variety
w('assets/minecraft/sounds.json',{"weather.rain":{"replace":True,"subtitle":"subtitles.weather.rain","sounds":[{"name":f"livingseasons:weather/burst_{i}","volume":1.0} for i in range(6)]},
 "weather.rain.above":{"replace":True,"subtitle":"subtitles.weather.rain","sounds":[{"name":f"livingseasons:weather/burst_{i}","volume":0.8,"pitch":0.7} for i in range(6)]}})
HEART={"player.heartbeat":{"subtitle":"livingseasons.subtitle.player.heartbeat","sounds":[{"name":"minecraft:entity.warden.heartbeat","type":"event"}]}}
w(A+'sounds.json',HEART|{k:{"subtitle":"livingseasons.subtitle."+k,"sounds":[dict({"name":"livingseasons:"+f+(f"_{i}" if n>1 else "")},**({"attenuation_distance":r} if r!=16 else {})) for i in range(n)]} for k,(f,n,r) in SOUND.items()})
EN.update({"item.livingseasons.mud_ball":"Mud Ball","entity.livingseasons.mud_ball":"Mud Ball","livingseasons.command.detail":"Windows and footprints now have %s dots per block.","livingseasons.command.windows_on":"Windows collect drops, dust, frost and snow.","livingseasons.command.windows_off":"Windows stay clean.","livingseasons.command.window_dust":"Dust on windows: %s%%","livingseasons.command.window_snow":"Snow on windows: %s%%"})
UK.update({"item.livingseasons.mud_ball":"Грудка болота","entity.livingseasons.mud_ball":"Грудка болота","livingseasons.command.detail":"Вікна й сліди тепер мають %s точок на блок.","livingseasons.command.windows_on":"На вікнах збираються краплі, пил, іній і сніг.","livingseasons.command.windows_off":"Вікна лишаються чистими.","livingseasons.command.window_dust":"Пил на вікнах: %s%%","livingseasons.command.window_snow":"Сніг на вікнах: %s%%"})
EN.update({"block.livingseasons.mud_puddle":"Mud","item.livingseasons.calendar":"Season Calendar","item.livingseasons.season_clock":"Season Clock","livingseasons.clock.time":"Time: %s","livingseasons.outlook.tomorrow":"Tomorrow: %s to %s °C","livingseasons.outlook.morning":"morning","livingseasons.outlook.noon":"noon","livingseasons.outlook.evening":"evening","livingseasons.command.tomorrow.morning":"Tomorrow morning: %s, %s °C","livingseasons.command.tomorrow.noon":"Tomorrow at noon: %s, %s °C","livingseasons.command.tomorrow.evening":"Tomorrow evening: %s, %s °C","livingseasons.command.length":"A season now lasts %s days. That is %s h %s min of play.","item.livingseasons.thermometer":"Thermometer","item.livingseasons.barometer":"Weather Station","item.livingseasons.sled":"Sled",
"entity.livingseasons.sled":"Sled","entity.livingseasons.tornado":"Tornado","livingseasons.weather.tornado":"tornado (%s)",
"livingseasons.sky.none":"empty sky","livingseasons.sky.rainbow":"rainbow","livingseasons.sky.aurora":"northern lights","livingseasons.command.sky":"In the sky: %s","livingseasons.command.no_rainbow":"A rainbow needs daylight and no rain. Try /time set 2000 and /season weather clear first.","livingseasons.command.no_aurora":"Northern lights need a clear night. Try /time set midnight and /season weather clear first.","livingseasons.command.no_tornado":"There are no tornadoes in winter. Try /season set summer first.",
"livingseasons.command.forecast":"In about %s min: %s","livingseasons.command.temperature":"It is %s °C here.","livingseasons.command.wetness":"The ground is now %s%% wet.",
"livingseasons.calendar.day":"Day %s of %s","livingseasons.calendar.next.spring":"Spring in %s d","livingseasons.calendar.next.summer":"Summer in %s d","livingseasons.calendar.next.autumn":"Autumn in %s d","livingseasons.calendar.next.winter":"Winter in %s d",
"livingseasons.thermometer.degrees":"%s °C","livingseasons.thermometer.feels":"Feels like %s °C","livingseasons.thermometer.bitter":"Bitter frost","livingseasons.thermometer.frost":"Frost","livingseasons.thermometer.cool":"Cool","livingseasons.thermometer.pleasant":"Pleasant","livingseasons.thermometer.hot":"Hot","livingseasons.thermometer.scorching":"Scorching heat",
"livingseasons.barometer.pressure":"%s hPa, %s","livingseasons.barometer.falling":"falling ↓","livingseasons.barometer.rising":"rising ↑","livingseasons.barometer.steady":"steady","livingseasons.barometer.wind":"Wind to the %s, %s%%","livingseasons.barometer.ground.dry":"Dry ground","livingseasons.barometer.ground.damp":"Damp ground","livingseasons.barometer.ground.muddy":"Muddy ground","livingseasons.barometer.now":"now: %s","livingseasons.barometer.in":"%s min: %s","livingseasons.instrument.nothing":"It shows nothing here."})
UK.update({"block.livingseasons.mud_puddle":"Болото","item.livingseasons.calendar":"Календар пір року","item.livingseasons.season_clock":"Годинник пір року","livingseasons.clock.time":"Час: %s","livingseasons.outlook.tomorrow":"Завтра: від %s до %s °C","livingseasons.outlook.morning":"ранок","livingseasons.outlook.noon":"день","livingseasons.outlook.evening":"вечір","livingseasons.command.tomorrow.morning":"Завтра вранці: %s, %s °C","livingseasons.command.tomorrow.noon":"Завтра вдень: %s, %s °C","livingseasons.command.tomorrow.evening":"Завтра ввечері: %s, %s °C","livingseasons.command.length":"Пора року тепер триває %s дн. Це %s год %s хв гри.","item.livingseasons.thermometer":"Термометр","item.livingseasons.barometer":"Метеостанція","item.livingseasons.sled":"Санки",
"entity.livingseasons.sled":"Санки","entity.livingseasons.tornado":"Смерч","livingseasons.weather.tornado":"смерч (%s)",
"livingseasons.sky.none":"порожнє небо","livingseasons.sky.rainbow":"веселка","livingseasons.sky.aurora":"північне сяйво","livingseasons.command.sky":"У небі: %s","livingseasons.command.no_rainbow":"Веселка буває вдень і без дощу. Спершу напиши /time set 2000 і /season weather clear","livingseasons.command.no_aurora":"Північне сяйво буває ясної ночі. Спершу напиши /time set midnight і /season weather clear","livingseasons.command.no_tornado":"Узимку смерчів не буває. Спершу напиши /season set summer",
"livingseasons.command.forecast":"Приблизно через %s хв: %s","livingseasons.command.temperature":"Тут %s °C.","livingseasons.command.wetness":"Земля тепер мокра на %s%%.",
"livingseasons.calendar.day":"День %s із %s","livingseasons.calendar.next.spring":"До весни: %s дн.","livingseasons.calendar.next.summer":"До літа: %s дн.","livingseasons.calendar.next.autumn":"До осені: %s дн.","livingseasons.calendar.next.winter":"До зими: %s дн.",
"livingseasons.thermometer.degrees":"%s °C","livingseasons.thermometer.feels":"Відчувається як %s °C","livingseasons.thermometer.bitter":"Лютий мороз","livingseasons.thermometer.frost":"Мороз","livingseasons.thermometer.cool":"Прохолодно","livingseasons.thermometer.pleasant":"Приємно","livingseasons.thermometer.hot":"Спекотно","livingseasons.thermometer.scorching":"Пекельна спека",
"livingseasons.barometer.pressure":"%s гПа, %s","livingseasons.barometer.falling":"падає ↓","livingseasons.barometer.rising":"росте ↑","livingseasons.barometer.steady":"стоїть","livingseasons.barometer.wind":"Вітер на %s, %s%%","livingseasons.barometer.ground.dry":"Земля суха","livingseasons.barometer.ground.damp":"Земля волога","livingseasons.barometer.ground.muddy":"Земля розкисла","livingseasons.barometer.now":"зараз: %s","livingseasons.barometer.in":"%s хв: %s","livingseasons.instrument.nothing":"Тут він нічого не показує."})
SUB={"player.heartbeat":("Heart pounds","Гупає серце"),"weather.rain.soft":("Rain falls","Іде дощ"),"weather.rain.heavy":("Rain pours","Ллє дощ"),"weather.rain.roof":("Rain drums on a roof","Дощ стукає по даху"),"weather.rain.leaves":("Rain patters on leaves","Дощ шурхотить у листі"),"weather.rain.window":("Drops tap on glass","Краплі стукають у шибку"),"block.window.wipe":("Hand wipes","Рука витирає"),"step.snow":("Snow crunches","Рипить сніг"),"step.mud":("Mud squelches","Чвакає болото"),"step.wet":("Splashing steps","Хлюпають кроки"),"step.snow.soft":("Snow crunches softly","Тихо рипить сніг"),"step.mud.soft":("Mud squelches softly","Тихо чвакає болото"),"step.wet.soft":("Soft splashing","Тихо хлюпає"),"step.leaves.soft":("Leaves rustle softly","Тихо шелестить листя"),
 "weather.wind":("Wind howls","Виє вітер"),"weather.blizzard":("Blizzard roars","Реве хуртовина"),"weather.hail":("Hail rattles","Стукотить град"),"weather.sandstorm":("Sand hisses in the wind","Сичить пісок на вітрі"),"weather.tornado":("Tornado roars","Реве смерч"),"weather.avalanche":("Avalanche thunders","Гримить лавина"),
 "ambient.cicadas":("Cicadas chirp","Сюрчать цикади"),"ambient.crickets":("Crickets sing","Співають цвіркуни"),"ambient.cricket":("Cricket chirps","Сюрчить цвіркун"),"ambient.aurora":("Northern lights hum","Бринить північне сяйво"),"entity.sled.glide":("Sled glides","Ковзають санки"),"block.roof_snow.slide":("Snow slides off a roof","Сніг сповзає з даху"),"block.river_ice.crack":("Ice cracks","Тріщить лід"),"block.river_ice.break":("Ice breaks","Ламається лід"),"block.leaf_pile.rustle":("Leaves rustle","Шелестить листя")}
for k,(a,b) in SUB.items(): EN["livingseasons.subtitle."+k]=a; UK["livingseasons.subtitle."+k]=b
PHASES={'first_thaw': ('First Thaw', 'Провесна', 'The first thaw. Roofs drip, and snowdrops come up.', 'Провесна. Капає зі стріх, проростають проліски.'), 'spring': ('Spring', 'Весна', 'Spring is here. Everything turns green.', 'Весна у розпалі. Усе зеленіє.'), 'blossom': ('Blossom Time', 'Цвітіння', 'Blossom time. Petals drift through the air.', 'Пора цвітіння. У повітрі кружляють пелюстки.'), 'early_summer': ('Early Summer', 'Початок літа', 'Early summer. Poplar fluff fills the air.', 'Початок літа. Летить тополиний пух.'), 'high_summer': ('High Summer', 'Розпал літа', 'High summer. Expect heat and thunderstorms.', 'Розпал літа. Чекай спеки й гроз.'), 'late_summer': ('Late Summer', 'Кінець літа', 'Late summer. The grass is dry, and stars fall at night.', 'Кінець літа. Трава суха, а вночі падають зорі.'), 'indian_summer': ('Indian Summer', 'Бабине літо', 'Indian summer. A few warm, still days are left.', 'Бабине літо. Ще кілька теплих тихих днів.'), 'golden_autumn': ('Golden Autumn', 'Золота осінь', 'Golden autumn. The leaves are at their brightest.', 'Золота осінь. Листя найяскравіше.'), 'first_frosts': ('First Frosts', "Передзим'я", 'The first frosts. Hoarfrost lies on the grass in the morning.', "Передзим'я. Зранку на траві лежить іній."), 'early_winter': ('Early Winter', 'Початок зими', 'Early winter.', 'Початок зими.'), 'deep_winter': ('Deep Winter', 'Люта зима', 'Deep winter. Hard frost is on its way.', 'Люта зима. Ударили морози.'), 'winter_thaw': ('Winter Thaw', 'Відлига', 'A thaw. It drips for a day, then the frost returns.', 'Відлига. День покапає, і мороз повернеться.')}
for k,(a,b,c,d) in PHASES.items(): EN["livingseasons.phase."+k]=a; UK["livingseasons.phase."+k]=b; EN["livingseasons.message.phase."+k]=c; UK["livingseasons.message.phase."+k]=d
EN.update({"block.livingseasons.snowdrop":"Snowdrop","livingseasons.weather.sandstorm":"sandstorm (%s)","livingseasons.command.season_phase":"Season: %s (%s%%), %s"})
UK.update({"block.livingseasons.snowdrop":"Пролісок","livingseasons.weather.sandstorm":"піщана буря (%s)","livingseasons.command.season_phase":"Пора року: %s (%s%%), %s"})
EN.update({"item.livingseasons.warm_hat":"Warm Hat","item.livingseasons.scarf":"Scarf","item.livingseasons.mittens":"Mittens","item.livingseasons.felt_boots":"Felt Boots",
"item.livingseasons.cold_herb_tea":"Cold Herb Tea","item.livingseasons.herb_tea":"Hot Herb Tea","item.livingseasons.cold_berry_tea":"Cold Berry Tea","item.livingseasons.berry_tea":"Hot Berry Tea","effect.livingseasons.warmed":"Warmed Up",
"livingseasons.clothes.warmth":"Frost: %s °C more","livingseasons.clothes.warm_hat":"The warmest of them all.","livingseasons.clothes.scarf":"Keeps out half of the wind.","livingseasons.clothes.mittens":"Hands stay quick in the frost.","livingseasons.clothes.felt_boots":"Soft soles, smooth prints.","livingseasons.clothes.use":"Right-click to put on",
"livingseasons.tea.hot":"Warms you up, and for %s more minutes","livingseasons.tea.cold":"Heat it on a campfire or in a furnace.",
"livingseasons.wardrobe":"Warm Clothes","livingseasons.wardrobe.good_for":"Good down to","livingseasons.wardrobe.outside":"Feels like","livingseasons.wardrobe.dry":"Dry","livingseasons.wardrobe.wet":"Wet: %s%%","livingseasons.thermometer.clothes":"Your clothes: to %s °C",
"livingseasons.message.freezing":"You are freezing. A fire, a roof, warm clothes or hot tea will help.",
"key.categories.livingseasons":"Living Seasons","key.livingseasons.settings":"Settings","key.livingseasons.wardrobe":"Warm Clothes"})
UK.update({"item.livingseasons.warm_hat":"Тепла шапка","item.livingseasons.scarf":"Шарф","item.livingseasons.mittens":"Рукавиці","item.livingseasons.felt_boots":"Валянки",
"item.livingseasons.cold_herb_tea":"Холодний трав'яний чай","item.livingseasons.herb_tea":"Гарячий трав'яний чай","item.livingseasons.cold_berry_tea":"Холодний ягідний чай","item.livingseasons.berry_tea":"Гарячий ягідний чай","effect.livingseasons.warmed":"Зігрітий",
"livingseasons.clothes.warmth":"Мороз: витримаєш ще %s °C","livingseasons.clothes.warm_hat":"Гріє найкраще.","livingseasons.clothes.scarf":"Затримує половину вітру.","livingseasons.clothes.mittens":"Руки на морозі не мерзнуть і працюють швидко.","livingseasons.clothes.felt_boots":"М'яка підошва, гладенькі сліди.","livingseasons.clothes.use":"Права кнопка: одягнути",
"livingseasons.tea.hot":"Зігріває одразу і ще %s хв","livingseasons.tea.cold":"Підігрій на багатті або в печі.",
"livingseasons.wardrobe":"Теплий одяг","livingseasons.wardrobe.good_for":"Тепло до","livingseasons.wardrobe.outside":"Зараз","livingseasons.wardrobe.dry":"Сухо","livingseasons.wardrobe.wet":"Мокро: %s%%","livingseasons.thermometer.clothes":"В одязі тепло до %s °C",
"livingseasons.message.freezing":"Ти мерзнеш. Допоможуть вогонь, дах, теплий одяг або гарячий чай.",
"key.categories.livingseasons":"Living Seasons","key.livingseasons.settings":"Налаштування","key.livingseasons.wardrobe":"Теплий одяг"})
EN.update({"item.livingseasons.straw_hat":"Straw Hat","item.livingseasons.linen_shirt":"Embroidered Shirt","item.livingseasons.sandals":"Sandals","item.livingseasons.iced_tea":"Iced Tea","effect.livingseasons.refreshed":"Refreshed",
"livingseasons.clothes.airy":"Heat: %s °C more","livingseasons.clothes.straw_hat":"A little shade to carry along.","livingseasons.clothes.linen_shirt":"Light linen that breathes.","livingseasons.clothes.sandals":"Air for the feet.",
"livingseasons.tea.cool":"Quenches thirst and refreshes for %s minutes","livingseasons.tea.cold":"Good in summer. For winter, heat it on a campfire or in a furnace.",
"livingseasons.wardrobe":"Clothes","livingseasons.wardrobe.good_for":"Good for","livingseasons.wardrobe.range":"%s…%s °C","livingseasons.wardrobe.sun":"In the sun","livingseasons.wardrobe.shade":"In the shade",
"livingseasons.thermometer.light_clothes":"Your clothes: up to %s °C","key.livingseasons.wardrobe":"Clothes",
"livingseasons.message.overheating":"It is too hot. Find shade, take a swim or drink something cold.","livingseasons.message.thirsty":"You are thirsty. Drink from a bottle, a cauldron or a river with an empty hand.",
"death.attack.livingseasons.heatstroke":"%1$s had too much sun","death.attack.livingseasons.heatstroke.player":"%1$s had too much sun while fighting %2$s","death.attack.livingseasons.thirst":"%1$s died of thirst","death.attack.livingseasons.thirst.player":"%1$s died of thirst while fighting %2$s"})
UK.update({"item.livingseasons.straw_hat":"Солом'яний бриль","item.livingseasons.linen_shirt":"Вишиванка","item.livingseasons.sandals":"Сандалі","item.livingseasons.iced_tea":"Чай із льодом","effect.livingseasons.refreshed":"Освіжений",
"livingseasons.clothes.airy":"Спека: витримаєш ще %s °C","livingseasons.clothes.straw_hat":"Трохи тіні завжди з тобою.","livingseasons.clothes.linen_shirt":"Легке полотно, у якому дихається.","livingseasons.clothes.sandals":"Ногам не душно.",
"livingseasons.tea.cool":"Тамує спрагу й освіжає на %s хв","livingseasons.tea.cold":"Добрий улітку. На зиму підігрій на багатті або в печі.",
"livingseasons.wardrobe":"Одяг","livingseasons.wardrobe.good_for":"Комфортно","livingseasons.wardrobe.range":"%s…%s °C","livingseasons.wardrobe.sun":"На сонці","livingseasons.wardrobe.shade":"У тіні",
"livingseasons.thermometer.light_clothes":"В одязі добре до %s °C","key.livingseasons.wardrobe":"Одяг",
"livingseasons.message.overheating":"Тобі зле від спеки. Сховайся в тінь, скупайся або випий холодного.","livingseasons.message.thirsty":"Хочеться пити. Напийся з пляшки, казана або з річки порожньою рукою.",
"death.attack.livingseasons.heatstroke":"%1$s дістає сонячний удар","death.attack.livingseasons.heatstroke.player":"%1$s дістає сонячний удар у бою з %2$s","death.attack.livingseasons.thirst":"%1$s помирає від спраги","death.attack.livingseasons.thirst.player":"%1$s помирає від спраги в бою з %2$s"})
EN.update({"block.livingseasons.icicle":"Icicle","block.livingseasons.firefly_jar":"Fireflies in a Jar","livingseasons.lining.wool":"Lined with wool","livingseasons.lining.fur":"Lined with fur","livingseasons.lining.ice":"Lined with ice",
"livingseasons.message.nether":"The heat down here is hellish. Iced tea, ice nearby, armour lined with ice, a splash bottle of water or fire resistance will help.","livingseasons.wardrobe.nether":"Nether",
"death.attack.livingseasons.icicle":"%1$s was struck by a falling icicle","death.attack.livingseasons.icicle.player":"%1$s was struck by a falling icicle while fighting %2$s"})
UK.update({"block.livingseasons.icicle":"Бурулька","block.livingseasons.firefly_jar":"Світлячки в банці","livingseasons.lining.wool":"Підкладка з вовни","livingseasons.lining.fur":"Підкладка з хутра","livingseasons.lining.ice":"Крижана підкладка",
"livingseasons.message.nether":"Тут пекельна спека. Поможе чай із льодом, лід поруч, крижана підкладка, вибухова пляшка води чи вогнестійкість.","livingseasons.wardrobe.nether":"Незер",
"death.attack.livingseasons.icicle":"%1$s гине під бурулькою","death.attack.livingseasons.icicle.player":"%1$s гине під бурулькою в бою з %2$s"})
for k,a,b in(("block.livingseasons.firefly_jar","Fireflies in a Jar","Світлячки в банці"),("block.livingseasons.amber_firefly_jar","Amber Fireflies in a Jar","Бурштинові світлячки в банці"),("block.livingseasons.blue_firefly_jar","Blue Ghosts in a Jar","Сині привиди в банці"),("block.livingseasons.glowworm_jar","Glowworm in a Jar","Іванів хробачок у банці"),
 ("item.livingseasons.wool_undersuit","Wool Undersuit","Вовняна піддівка"),("item.livingseasons.fur_undersuit","Fur Undersuit","Хутряна піддівка"),("item.livingseasons.linen_undersuit","Linen Undersuit","Лляна піддівка"),("item.livingseasons.ice_undersuit","Ice Undersuit","Крижана піддівка"),("item.livingseasons.all_season_undersuit","All-Season Undersuit","Всесезонна піддівка"),
 ("livingseasons.clothes.wool_undersuit","Worn below the armour.","Носиться під бронею."),("livingseasons.clothes.fur_undersuit","The warmest thing below the armour.","Найтепліша з усіх, носиться під бронею."),("livingseasons.clothes.linen_undersuit","Thin linen below the armour.","Тонке полотно під броню."),("livingseasons.clothes.ice_undersuit","Made for the nether. Cold in winter.","Саме для Незеру. Узимку в ній холодно."),("livingseasons.clothes.all_season_undersuit","Below the armour, good in frost and heat.","Під броню, і в мороз, і в спеку."),
 ("item.livingseasons.flask","Flask","Фляга"),("livingseasons.flask.sips","Sips: %s of %s","Ковтків: %s із %s"),("livingseasons.flask.fill","Fill it at water or a cauldron.","Наповнюй біля води або з казана."),("livingseasons.flask.pour","Sneak and use it to pour water over yourself.","Присядь і натисни, щоб облитися водою."),
 ("item.livingseasons.fan","Fan","Віяло"),("livingseasons.fan","Hold to cool down slowly.","Тримай кнопку, щоб поволі охолонути."),("item.livingseasons.warped_juice","Warped Juice","Викривлений сік"),("livingseasons.tea.juice","Made of what grows in the nether.","З того, що росте в Незері."),
 ("enchantment.livingseasons.thermoregulation","Thermoregulation","Терморегуляція"),("enchantment.livingseasons.dew","Dew","Роса"),
 ("item.minecraft.potion.effect.coolness","Potion of Coolness","Зілля прохолоди"),("item.minecraft.splash_potion.effect.coolness","Splash Potion of Coolness","Вибухове зілля прохолоди"),("item.minecraft.lingering_potion.effect.coolness","Lingering Potion of Coolness","Осідне зілля прохолоди"),("item.minecraft.tipped_arrow.effect.coolness","Arrow of Coolness","Стріла прохолоди"),
 ("livingseasons.message.nether","The heat down here is hellish. A linen or ice undersuit, a flask, a fan, soul fire or warped juice will help.","Тут пекельна спека. Поможуть лляна чи крижана піддівка, фляга, віяло, вогонь душ або викривлений сік."),
 ("livingseasons.wardrobe.hardy","Used to: -%s/+%s","Звик: -%s/+%s"),("livingseasons.pack","Living Seasons %s×","Живі пори року %s×"),("livingseasons.pack.about","Sharper pictures for this mod","Чіткіші малюнки цього мода"),("tag.item.livingseasons.enchantable.temperature","Keeps Warm or Cool","Регулює температуру"),("tag.item.livingseasons.enchantable.thirst","Keeps Thirst Away","Вгамовує спрагу")): EN[k]=a; UK[k]=b
# the settings screen: name in both languages, then what it does
ST="livingseasons.settings."
def both(key,a,b): EN[key]=a; UK[key]=b
both("tag.item.livingseasons.warm_armor","Warm Armor","Тепла броня")
both("tag.item.livingseasons.fur","Fur","Хутро"); both("tag.item.livingseasons.cold_lining","Ice for Suits","Лід для піддівки"); both("tag.item.livingseasons.cold_food","Cold Food","Холодна їжа"); both("tag.item.livingseasons.heatproof_armor","Heatproof Armor","Жаростійка броня")
both("tag.item.livingseasons.drinks","Drinks","Напої"); both("tag.item.livingseasons.juicy","Juicy Food","Соковита їжа"); both("tag.item.livingseasons.fruits","Fruit","Фрукти та ягоди")
both("livingseasons.settings","Living Seasons","Живі пори року")
for k,a,b in(("tab.now","Right Now","Погода зараз"),("tab.seasons","Seasons","Пори року"),("tab.snow","Snow & Ice","Сніг і лід"),("tab.disasters","Disasters","Стихії"),("tab.body","Body & Clothes","Тіло й одяг"),("tab.looks","Nature","Природа"),("tab.windows","Windows","Вікна"),("tab.sounds","Sounds","Звуки"),
 ("reset","Reset This Page","Скинути розділ"),("season","Season","Пора року"),("weather","Weather: pick a strength, then a kind","Погода: обери силу, потім вид"),("sky","In the Sky","У небі"),("time","Time of Day","Час доби"),
 ("time.day","Morning","Ранок"),("time.noon","Noon","День"),("time.night","Evening","Вечір"),("time.midnight","Midnight","Північ"),("auto","Automatic","Авто"),("dots","%s dots","%s точок"),("days","%s days","%s дн."),("times","%s×","%s×"),
 ("thirst.0","Off","Вимкнено"),("thirst.1","In the heat","У спеку"),("thirst.2","All year","Завжди"),
 ("prints.0","Pressed","Витиснуті"),("prints.1","Painted","Намальовані"),
 ("need_cheats","These buttons need cheats. In your own world: Esc, Open to LAN, Allow Cheats: ON.","Для цих кнопок потрібні чити. У своєму світі: Esc, «Відкрити для мережі», «Дозволити чити: Так»."),("need_world","Join a world to change its weather.","Зайди у світ, щоб міняти в ньому погоду."),("need_operator","Only operators of this server can change this.","На цьому сервері таке можуть міняти лише оператори.")): both(ST+k,a,b)
for k,a,b in(("clear","Clear","Ясно"),("windy","Wind","Вітер"),("heatwave","Heat Wave","Спека"),("fog","Fog","Туман"),("drizzle","Drizzle","Мряка"),("rain","Rain","Дощ"),("downpour","Downpour","Злива"),("thunderstorm","Thunderstorm","Гроза"),("hail","Hail","Град"),("snowfall","Snowfall","Снігопад"),("blizzard","Blizzard","Хуртовина"),("tornado","Tornado","Смерч"),("sandstorm","Sandstorm","Піщана буря"),("sleet","Sleet","Мокрий сніг")): both(ST+"weather."+k,a,b)
SET={
"daysPerSeason":("Length of a Season","Тривалість пори року","In days of the game. One day is 20 minutes.","У днях гри. Один день триває 20 хвилин."),
"weather":("Seasonal Weather","Погода за сезонами","Fog, hail, heat waves, blizzards and the rest. Off brings back plain rain and snow.","Тумани, град, спека, хуртовини й решта. Без цього лишаються звичайні дощ і сніг."),
"fallingLeaves":("Falling Leaves","Листопад","Leaves fall in autumn and grow back in spring.","Восени листя опадає, навесні відростає."),
"winterStopsGrowth":("Winter Stops Growth","Взимку нічого не росте","Crops under the open sky rest in the cold. A roof or warmth helps.","Грядки просто неба в холод не ростуть. Допомагає дах або тепло."),
"skyShows":("Rainbows and Northern Lights","Веселка й північне сяйво","Rainbows after rain, northern lights on cold clear nights.","Веселка після дощу, сяйво ясними холодними ночами."),
"mud":("Mud","Болото","Rain and melting snow leave patches of mud that slow everybody down.","Після дощу й відлиги лишаються калюжі болота, у яких важче йти."),
"maxSnowLayers":("Deepest Snow","Найглибший сніг","How many layers a snowfall builds up. Eight make a full block.","Скільки шарів наносить снігопад. Вісім шарів це цілий блок."),
"changeSpeed":("Speed of Snow and Ice","Швидкість снігу й льоду","How fast snow and ice come and go. Lower it if the game lags.","Як швидко сніг і лід з'являються й тануть. Зменш, якщо гра гальмує."),
"freezeWater":("Rivers Freeze","Річки замерзають","Water turns to ice in winter.","Узимку вода береться кригою."),
"wind":("Snowdrifts","Замети","Wind carries snow and piles it up behind houses and hills.","Вітер переносить сніг і насипає його за хатами й пагорбами."),
"snowPaths":("Trodden Paths","Протоптані стежки","Walking the same way again and again treads a path through deep snow.","Якщо часто ходити тим самим шляхом, у глибокому снігу з'являється стежка."),
"thinIce":("Thin Ice","Тонкий лід","River ice cracks and breaks under somebody who runs.","Лід на річці тріщить і ламається під тим, хто біжить."),
"icicles":("Icicles","Бурульки","They grow under eaves in winter. When it thaws they drip and fall.","Узимку ростуть на стріхах, у відлигу капають і падають."),
"iciclesHurt":("Icicles Hurt","Бурульки ранять","A falling icicle hurts. A helmet helps.","Бурулька, що падає, ранить. Шолом захищає."),
"avalanches":("Avalanches","Лавини","A snowball or a blast can bring down a snowy slope.","Сніжка або вибух можуть зрушити сніг на схилі."),
"floods":("Floods","Повені","Rivers and lakes rise in spring.","Навесні річки й озера виходять із берегів."),
"tornadoes":("Tornadoes","Смерчі","The rarest and worst weather.","Найрідкісніша й найстрашніша погода."),
"tornadoBreaksBlocks":("Tornadoes Break Buildings","Смерч ламає будівлі","A severe one tears out thatch, fences, glass and the like.","Сильний смерч вириває солому, паркани, скло й подібне."),
"wildfires":("Grass Fires","Пожежі","Lightning sets dry grass on fire in late summer. Houses are safe.","Наприкінці літа блискавка підпалює суху траву. Хати не горять."),
"wildfireSize":("Largest Fire","Найбільша пожежа","How many blocks of grass one fire can burn.","Скільки блоків трави може вигоріти за одну пожежу."),
"hailHurts":("Hail Hurts","Град б'є","Hail hurts everybody without a roof.","Град ранить усіх, хто не під дахом."),
"hailBreaksGlass":("Hail Breaks Glass","Град б'є шибки","Heavy hail also smashes windows.","Великий град розбиває вікна."),
"freezingPlayers":("Players Freeze","Гравці мерзнуть","In hard frost one cools down without a fire, warm clothes or hot tea.","На сильному морозі замерзаєш без вогню, теплого одягу чи гарячого чаю."),
"coldStrength":("How Hard the Frost Is","Сила морозу","200% freezes players twice as fast.","200% означає, що гравці мерзнуть удвічі швидше."),
"overheatingPlayers":("Players Overheat","Гравці перегріваються","In the blazing sun one gets a heatstroke without shade, water or light clothes.","На палючому сонці можна дістати удар. Рятують тінь, вода й легкий одяг."),
"netherHeat":("The Nether Is Hot","Спека в Незері","Down there one overheats without cool clothes, drinks, ice, soul fire or fire resistance.","Там перегріваєшся без прохолодного одягу, пиття, льоду, вогню душ чи вогнестійкості."),
"heatStrength":("How Hard the Heat Is","Сила спеки","200% is twice as hard, for heat and thirst.","200% означає, що спека й спрага вдвічі сильніші."),
"thirst":("Thirst","Спрага","Drops above the food. Drink from bottles, cauldrons or rivers with an empty hand.","Краплі над їжею. Пити можна з пляшки, казана або з річки порожньою рукою."),
"hardening":("Getting Used to It","Загартування","Whoever spends much time in frost or heat stands up to six degrees more.","Хто довго буває на морозі чи в спеці, витримує до шести градусів більше."),
"animalsSeekShade":("Animals Seek Shade and Shelter","Тварини шукають тінь і дах","On hot days they walk under trees and roofs; in a long snowfall they look for a roof or huddle up.","У спеку вони йдуть під дерева й дахи, а в довгий снігопад шукають дах або туляться одна до одної."),
"bodyIcon":("Body Icon","Значок тіла","A picture beside the hotbar that shows cold or heat. It only appears when it matters.","Малюнок біля панелі предметів показує холод або спеку. З'являється лише тоді, коли це важливо."),
"showClothes":("Show Clothes","Показувати одяг","Hats, scarves, shirts and shoes can be seen on players.","Шапки, шарфи, вишиванки й взуття видно на гравцях."),
"dressedVillagers":("Villagers Dress for the Season","Селяни вдягаються за погодою","Hats and scarves in winter, straw hats in summer.","Узимку шапки й шарфи, улітку солом'яні брилі."),
"snowOnBodies":("Snow on Players and Animals","Сніг на гравцях і мобах","Snow settles on them and melts in the warmth.","Сніг осідає на них і тане в теплі."),
"breath":("Breath and Smoke","Пара й дим","Breath in the cold, steam above fires, smoke from chimneys.","Пара з рота на морозі, пара над вогнем, дим із труб."),
"textureDetail":("Texture Detail","Чіткість текстур","Pictures of this mod with 16, 32 or 64 dots. Automatic follows your resource pack.","Малюнки цього мода на 16, 32 або 64 точки. «Авто» підлаштовується під твій ресурспак."),
"bushyLeaves":("Bushy Leaves","Пишне листя","Leaves stick out of their blocks. Switch off if forests lag.","Листя виступає за межі блоків. Вимкни, якщо в лісі гальмує."),
"weatherClouds":("Clouds Follow the Weather","Хмари за погодою","They gather before bad weather and darken in a storm.","Збираються перед негодою й темніють у грозу."),
"fireflies":("Fireflies","Світлячки","On warm summer nights, most of all near water. Catch them in a glass bottle.","Теплими літніми ночами, найбільше біля води. Їх можна ловити в скляну пляшку."),
"butterflies":("Butterflies and Moths","Метелики","Over flowers by day, around lamps at night.","Удень над квітами, вночі біля ліхтарів."),
"footprints":("Footprints","Сліди","In snow, mud and sand. New snow, wind and rain cover them.","На снігу, болоті й піску. Їх засипає сніг, замітає вітер і змиває дощ."),
"footprintStyle":("Kind of Footprints","Вигляд слідів","Pressed ones go down into snow, sand and mud blocks. Painted ones are easier on a slow computer.","Витиснуті вдавлюються в сніг, пісок і блоки болота. Намальовані легші для слабкого комп'ютера."),
"bareFeet":("Bare Feet","Босі ноги","Without boots one leaves the prints of bare feet.","Без черевиків лишаєш сліди босих ніг."),
"dirtyFeet":("Dirty Feet on the Floor","Брудні сліди в хаті","After mud or snow, prints stay on clean floors for a while.","Після болота чи снігу сліди лишаються й на чистій підлозі."),
"windowEffects":("Living Windows","Живі вікна","Drops, dust, frost, snow and leaves on the glass.","Краплі, пил, іній, сніг і листя на шибках."),
"windowDetail":("Detail","Чіткість","Dots per block for windows and footprints.","Скільки точок на блок мають вікна й сліди."),
"drawing":("Drawing with Snow and Mud","Малювання снігом і болотом","Sneak with a snowball or mud ball and drag along a wall.","Присядь зі сніжкою чи грудкою болота й веди по стіні."),
"weatherSounds":("Rain and Step Sounds","Звуки дощу й кроків","The mod's own sounds for rain and for steps in snow, mud, water and leaves.","Власні звуки дощу та кроків по снігу, болоту, воді й листю."),
"crickets":("Crickets","Цвіркуни","They sing on summer nights, faster when it is warm.","Співають літніми ночами. Що тепліше, то швидше."),
"weatherVolume":("Weather Volume","Гучність погоди","Wind, rain, hail, blizzards and tornadoes.","Вітер, дощ, град, хуртовина й смерч."),
"stepVolume":("Step Volume","Гучність кроків","Steps in snow, mud, water and leaves.","Кроки по снігу, болоту, воді й листю.")}
for k,(a,b,c,d) in SET.items(): both("livingseasons.setting."+k,a,b); both("livingseasons.setting."+k+".about",c,d)
w(A+'lang/en_us.json',EN); w(A+'lang/uk_ua.json',UK)
TX=R+A+'textures/'; os.makedirs(TX+'block',exist_ok=True); os.makedirs(TX+'particle',exist_ok=True)
hx=lambda c:(c>>16&255,c>>8&255,c&255,255)
# each kind of tree: dark edge, two middle tones, light tone, and a guest from another tree
LEAVES={"orange":(0xA8662C,(0xC98238,0xD69446),0xE6B05C,0xD8BC58),"yellow":(0xAE8C34,(0xCDAA42,0xDABB50),0xEBD170,0xC9BE5E),
 "red":(0x8E3C2C,(0xB25240,0xC0634A),0xD68460,0xD09A4E),"brown":(0x6E5034,(0x8C6844,0x9B7750),0xB4916A,0xB08A4C)}
LEAF=((".XX.","XXXX",".XX.","..X."),("..X.",".XXX","XXX.",".X.."),(".X..","XXX.","XXXX","..X."),("X.X.","XXX.",".XXX","..X."),(".XX","XXX","XX."),("XX.","XXX",".XX"))
def scatter_leaves(colors,count,base):
    """Leaves drawn one over the other, each with a lit side and a dark edge."""
    edge,mid,light,guest=colors; im=Image.new('RGBA',(16,16),hx(edge) if base else (0,0,0,0))
    if base:
        for y in range(16):
            for x in range(16): im.putpixel((x,y),hx(random.choice((edge,mid[0]))))
    for _ in range(count):
        shape=random.choice(LEAF); ox,oy=random.randrange(16),random.randrange(16); body=guest if random.random()<.1 else random.choice(mid); lit=light if random.random()<.45 else None
        cells=[(x,y) for y,row in enumerate(shape) for x,c in enumerate(row) if c=='X']
        for x,y in cells:
            c=body
            if lit and (x,y-1) not in cells: c=lit
            elif (x,y+1) not in cells and random.random()<.7: c=edge
            im.putpixel(((ox+x)%16,(oy+y)%16),hx(c))
    return im
for kind,colors in LEAVES.items():
    for k in(0,1):
        random.seed(11+k+len(kind)*7); scatter_leaves(colors,62,True).save(TX+f'block/leaf_pile_{kind}_{k}.png')
        random.seed(31+k+len(kind)*7); scatter_leaves(colors,10,False).save(TX+f'block/leaf_litter_{kind}_{k}.png')
        random.seed(51+k+len(kind)*7); scatter_leaves(colors,30,False).save(TX+f'block/leaf_litter_{kind}_{k+2}.png')
def branches(name,dark,mid,light,seed):
    random.seed(seed)
    im=Image.new('RGBA',(16,16),(0,0,0,0))
    def put(x,y,c):
        if 0<=x<16 and 0<=y<16: im.putpixel((int(x),int(y)),hx(c))
    # one forked limb that reaches the edges, with twigs
    for start in range(2):
        x=random.randrange(2,14); y=15 if start==0 else random.choice((4,8,12)); dx=random.choice((-1,1)) if start==0 else (1 if x<8 else -1)
        if start: x=0 if dx==1 else 15
        for i in range(17):
            put(x,y,random.choice((dark,mid)))
            if i%3==2:
                tx,ty,td=x,y,random.choice((-1,1))
                for k in range(random.randrange(2,6)):
                    tx+=td; ty-=random.choice((0,1,1)); put(tx,ty,random.choice((mid,light)))
            if start==0:
                y-=1
                if random.random()<.4: x+=dx
            else:
                x+=dx
                if random.random()<.45: y-=1
    im.save(TX+f'block/{name}.png')
for k in range(3): branches(f'branches_{k}',0xB0B0B0,0xD8D8D8,0xFFFFFF,40+k)
random.seed(21)
im=Image.new('RGBA',(16,16))
for y in range(16):
    for x in range(16): im.putpixel((x,y),hx(random.choice((0x1E1712,0x271D16,0x2F231A,0x3A2A1E,0x181310,0x271D16))))
for _ in range(7): im.putpixel((random.randrange(16),random.randrange(16)),hx(0x5A5551))
im.save(TX+'block/scorched_earth.png')
im=Image.new('RGBA',(16,16),(0,0,0,0)); random.seed(5)
arms=[(8,8,1,0),(8,8,-1,0),(8,8,0,1),(8,8,0,-1),(8,8,1,1),(8,8,-1,-1),(3,12,1,-1),(12,4,1,1),(5,3,-1,1),(11,12,-1,1)]
for i,(a,b) in enumerate(((0,3),(3,6),(6,10)),1):
    for x,y,dx,dy in arms[a:b]:
        for s in range(8):
            if 0<=x<16 and 0<=y<16: im.putpixel((x,y),(0x24,0x3C,0x66,230))
            if 0<=x+1<16 and 0<=y<16 and random.random()<.25 : im.putpixel((x+1,y),(0xD6,0xE6,0xFF,200))
            x+=dx if dx else random.choice((-1,0,0,1)); y+=dy if dy else random.choice((-1,0,0,1))
    im.save(TX+f'block/cracks_{i}.png')
shapes=[["........","..###...",".#####..",".######.","..#####.","...####.",".....#..","......#."],["........","...#....","..###.#.",".#####..",".#####..","..###...","...#....","...#...."],["........",".##.....",".####...","..#####.","..#####.","...###..","....#.#.","........"]]
for i,sh in enumerate(shapes):
    im=Image.new('RGBA',(8,8),(0,0,0,0))
    for y,r in enumerate(sh):
        for x,c in enumerate(r):
            if c=='#': im.putpixel((x,y),random.choice(((255,255,255,255),(225,225,225,255),(205,205,205,255))))
    im.save(TX+f'particle/autumn_leaf_{i}.png')
for i,sh in enumerate((["..##..",".####.","######","######",".####.","..##.."],[".###..","#####.","######",".#####",".####.","..#..."])):
    im=Image.new('RGBA',(8,8),(0,0,0,0))
    for y,r in enumerate(sh):
        for x,c in enumerate(r):
            if c=='#': im.putpixel((x+1,y+1),(255,255,255,255) if x+y<4 else (214,230,244,255) if x+y<7 else (168,192,216,255))
    im.save(TX+f'particle/hailstone_{i}.png')
random.seed(77); im=Image.new('RGBA',(16,16))
for y in range(16):
    for x in range(16): im.putpixel((x,y),hx(random.choice((0xFFFFFF,0xF4FAFF,0xE6F1FB,0xD6E6F5,0xF4FAFF,0xC8DCEE))))
im.save(TX+'block/hail_dust.png')
im=Image.new('RGBA',(32,32),(0,0,0,0))
for b in range(3):   # three balls of ice, lit from the upper left
    for y in range(8):
        for x in range(8):
            dx,dy=x-3.5,y-3.5; r=(dx*dx+dy*dy)**.5
            if r>4.05: continue
            lit=1-((dx+1.6)**2+(dy+1.8)**2)**.5/7.2
            c=(255,255,255) if lit>.83 else (240,248,255) if lit>.62 else (218,232,246) if lit>.42 else (186,206,228) if lit>.24 else (150,174,202)
            if b==1 and (x,y) in((4,4),(5,3)): c=(200,218,238)
            if b==2 and (x,y) in((3,5),(2,4)): c=(204,220,238)
            im.putpixel((b*8+x,y),c+(255,))
im.save(TX+'block/hailstones.png')
# mud
import math
for n in(1,2,3):
    for k in(0,1):
        random.seed(n*31+k); im=Image.new('RGBA',(16,16),(0,0,0,0))
        blobs=[(random.uniform(4,12),random.uniform(4,12),random.uniform(2.4,3.6)) for _ in range(3)] if n==1 else [(8,8,6.2)]+[(random.uniform(3,13),random.uniform(3,13),2.8) for _ in range(3)] if n==2 else [(8,8,12.5)]
        for y in range(16):
            for x in range(16):
                d=min(math.hypot(x+.5-a,y+.5-b)-r for a,b,r in blobs)+random.uniform(-.8,.8)
                if n==3 and d>-1.9 and random.random()<.55 or n<3 and d>0: continue
                deep=d<-2.2
                c=random.choice((0x3B291A,0x463120,0x463120,0x513A27)) if deep else random.choice((0x513A27,0x5C432E,0x463120))
                im.putpixel((x,y),hx(c))
        for _ in range(2*n):   # little pools that catch the sky
            x,y=random.randrange(3,12),random.randrange(3,13)
            for dx in range(random.randrange(2,4)):
                if im.getpixel((x+dx,y))[3]: im.putpixel((x+dx,y),hx(0x6E6A66 if dx else 0x8A8A8C))
        im.save(TX+f'block/mud_puddle_{n}_{k}.png')
# pictures of the instruments
os.makedirs(TX+'item',exist_ok=True); os.makedirs(TX+'particle',exist_ok=True); os.makedirs(TX+'entity',exist_ok=True); os.makedirs(TX+'gui',exist_ok=True)
def pixels(rows,pal,size=(16,16)):
    im=Image.new('RGBA',size,(0,0,0,0))
    for y,r in enumerate(rows):
        for x,c in enumerate(r):
            if c in pal: im.putpixel((x,y),hx(pal[c]))
    return im
sheet_rows=["................","...o......o.....","..ooo....ooo....",".ebobbbbbbobbe..",".ebbbbbbbbbbbe..",".ebbbbbbbbbbbe..",".epppppppppppe..",".epppppppppppe..",".epppppppppppe..",".epppppppppppe..",".epppppppppppe..",".epppppppppppe..",".epppppppppppe..",".eqqqqqqqqqqqe..","..eeeeeeeeeee...","................"]
signs=[("....g....","..g.g.g..","...ggg...","....g....","....g...."),("....y....",".y.yyy.y.","..yyyyy..",".y.yyy.y.","....y...."),("...rr....","..rrrr...","..rrrr...","...rr....","....r...."),("..w.w.w..","...www...",".wwwwwww.","...www...","..w.w.w..")]
for i,(bar,sign) in enumerate(zip((0x5FA832,0xE0A82C,0xC85A1E,0x5E9AD0),signs)):
    im=pixels(sheet_rows,dict(o=0x9A9A9A,e=0x6E5236,b=bar,p=0xF2E8D0,q=0xDCCCA8))
    for y,r in enumerate(sign):
        for x,c in enumerate(r):
            if c!='.': im.putpixel((2+x+1,7+y+1),hx(dict(g=0x3F8A22,y=0xE0A020,r=0xB8401C,w=0x4E8AC4)[c]))
    im.save(TX+f'item/calendar_{i}.png')
tube=["......eee.......",".....egggew.....",".....egggew.....",".....egggeww....",".....egggew.....",".....egggew.....",".....egggeww....",".....egggew.....",".....egggew.....",".....egggeww....",".....egggew.....","....egggggew....","...egggggggew...","...egggggggew...","...egggggggew...","....eeeeeeew...."]
for i in range(5):
    cold=i<2; c=0x3E86D8 if cold else 0xD23A2C; light=0x7FB4EC if cold else 0xF07A62
    im=pixels(tube,dict(e=0x5A4630,g=0xEAF2F6,w=0x8A6E4A))
    for y in range(12,15):
        for x in range(4,11):
            if im.getpixel((x,y))[:3]==hx(0xEAF2F6)[:3]: im.putpixel((x,y),hx(light if (x,y) in((5,12),(5,13)) else c))
    for y in range(11-i*2-1,12): im.putpixel((7,y),hx(c))
    im.save(TX+f'item/thermometer_{i}.png')
for i in range(5):
    im=Image.new('RGBA',(16,16),(0,0,0,0))
    for y in range(16):
        for x in range(16):
            r=math.hypot(x-7.5,y-7.5)
            if r<7.8: im.putpixel((x,y),hx(0x7A3F22 if r>7.0 else 0xC8703C if r>6.1 else 0x9A5430 if r>5.3 else 0xF4ECD8))
    for a in range(-2,3):   # marks
        an=math.radians(a*50-90); im.putpixel((round(7.5+4.6*math.cos(an)),round(7.5+4.6*math.sin(an))),hx(0x6A5A48))
    an=math.radians((i-2)*50-90)
    for s in range(0,9): im.putpixel((round(7.5+s*.45*math.cos(an)),round(7.5+s*.45*math.sin(an))),hx(0xB02A20 if s>1 else 0x3A2A1A))
    im.putpixel((7,8),hx(0x3A2A1A)); im.putpixel((8,8),hx(0x3A2A1A)); im.putpixel((5,11),hx(0x5E9AD0)); im.putpixel((10,11),hx(0xE0A82C))
    im.save(TX+f'item/barometer_{i}.png')
im=Image.new('RGBA',(16,16),(0,0,0,0)); random.seed(3)
for y in range(16):
    for x in range(16):
        d=math.hypot(x-7.4,y-8)+random.uniform(-.35,.35)
        if d<5.2:
            lit=-(x-7.4)-(y-8); im.putpixel((x,y),hx(0x2C1D12 if d>4.4 else 0x6B4D33 if lit>4 else 0x57402B if lit>1 else 0x463120 if lit>-3 else 0x382618))
for x,y in((5,5),(6,4)): im.putpixel((x,y),hx(0x8A7460))
im.save(TX+'item/mud_ball.png')
pixels(["................","................","................","............rr..","...........r.kk.","..........r...k.","bbbbbbbbbbbb..kk","BbBBbBBBbBBBb..k","bbbbbbbbbbbbb..k",".k..k....k..k..k",".k..k....k..k.kk",".k..k....k..k.k.","kkkkkkkkkkkkkkk.",".KKKKKKKKKKKKK..","................","................"],
 dict(b=0xC29A62,B=0xA67E48,k=0x6B4A2B,K=0x4E3520,r=0xB03A2A)).save(TX+'item/sled.png')
# the season clock: spring, summer, autumn and winter, clockwise from the top
QUARTERS=((0x8CC65A,0x6FAE42),(0xF0CC58,0xDDB23C),(0xE08A44,0xC97234),(0xA8CDEE,0x86B2DC))
def dial_face(size,rim):
    im=Image.new('RGBA',(size,size),(0,0,0,0)); c=(size-1)/2
    for y in range(size):
        for x in range(size):
            dx,dy=x-c,y-c; r=math.hypot(dx,dy); a=(math.degrees(math.atan2(dx,-dy)))%360
            if r>size/2: continue
            if r>size/2-rim: col=0x5A4127 if r>size/2-1.1 else 0xD8A23E if dy<dx*.4 else 0xA87828
            else:
                light,dark=QUARTERS[int(a//90)]; col=light if r<(size/2-rim)*.62 else dark
                if size>20 and min(a%90,90-a%90)*r<40: col=0x5A4127
            im.putpixel((x,y),hx(col))
    return im
face48=dial_face(48,4)
for i in range(16):
    a=math.radians(i*22.5-90); face48.putpixel((round(23.5+18.5*math.cos(a)),round(23.5+18.5*math.sin(a))),hx(0x3A2A1A))
face48.save(TX+'gui/season_dial.png')
for i in range(16):
    im=dial_face(16,2); a=math.radians(i*22.5-90)
    for s in range(11): im.putpixel((round(7.5+s*.45*math.cos(a)),round(7.5+s*.45*math.sin(a))),hx(0x3A2A1A))
    im.save(TX+f'item/season_clock_{i}.png')
# the sled: wood with the grain along the boards
random.seed(9); im=Image.new('RGBA',(128,64),(0,0,0,0))
for x in range(52):
    grain=random.choice((0,0,-10,8,-16))
    for y in range(23):
        b=grain+random.choice((0,0,0,-6,5)); im.putpixel((x,y),(190+b,148+b,92+b,255))
for x in range(52):
    grain=random.choice((0,-8,8))
    for y in range(24,51): b=grain+random.choice((0,0,-6,5)); im.putpixel((x,y),(112+b,76+b,44+b,255))
for x in range(52,128):
    for y in range(8): b=random.choice((0,0,-8,6)); im.putpixel((x,y),(122+b,86+b,50+b,255))
    for y in range(8,14): b=random.choice((0,0,-10,8)); im.putpixel((x,y),(172+b,56+b//2,42+b//2,255))
im.save(TX+'entity/sled.png')
# the tornado: streaks of dust that fit together at every edge
import numpy as np
rng=np.random.default_rng(4); n=64; yy,xx=np.mgrid[0:n,0:n]/n*2*np.pi; f=np.zeros((n,n))
for _ in range(70):
    a,b=rng.integers(0,4),rng.integers(1,15); f+=np.sin(a*xx+b*yy*rng.choice((-1,1))+rng.uniform(0,6.28))/(1+.12*b+.5*a)
f=(f-f.min())/(f.max()-f.min()); f=np.clip((f-.5)*1.7+.5+rng.uniform(-.07,.07,(n,n)),0,1)
shade=(130+f*125).astype(np.uint8); alpha=(70+np.clip(f*1.5,0,1)*185).astype(np.uint8)
Image.fromarray(np.dstack([shade,shade,shade,alpha]),'RGBA').save(TX+'entity/tornado.png')
# weather icons, in the order of the Weather enum
icons=Image.new('RGBA',(16*14,16),(0,0,0,0))
def put(i,x,y,c):
    if 0<=x<16 and 0<=y<16: icons.putpixel((i*16+x,y),hx(c))
def sun(i,cx,cy,r,c=0xF0B428,rays=True):
    for y in range(16):
        for x in range(16):
            if math.hypot(x-cx,y-cy)<=r: put(i,x,y,c)
    if rays:
        for k in range(8):
            an=k*math.pi/4
            for s in(r+1.6,r+2.6): put(i,round(cx+s*math.cos(an)),round(cy+s*math.sin(an)),c)
def cloud(i,y0,c,dark):
    for y in range(16):
        for x in range(16):
            inside=math.hypot(x-5,y-y0-5)<=3.1 or math.hypot(x-9,y-y0-3.6)<=3.9 or math.hypot(x-12,y-y0-5.4)<=2.6
            if inside and y<=y0+7: put(i,x,y,c if y<y0+6 else dark)
def lines(i,xs,y0,length,c,slant=0):
    for x in xs:
        for s in range(length): put(i,x-(s*slant)//2,y0+s,c)
sun(0,7.5,7.5,3.4)
for y,x0,x1 in((4,2,10),(7,1,13),(10,4,11)):
    for x in range(x0,x1): put(1,x,y,0x6E8494)
    put(1,x1,y-1,0x6E8494); put(1,x1,y-2,0x6E8494); put(1,x1-1,y-3,0x6E8494)
for k,y in enumerate((4,6,8,10,12)):
    for x in range(2+k%2*2,14-(k+1)%2*2): put(2,x,y,0x9AA4AA if k%2 else 0x7C888E)
sun(3,7.5,7.5,4.2,0xE0521C); sun(3,7.5,7.5,2.6,0xF6A02C,False)
cloud(4,1,0xB4C0C8,0x98A6B0); lines(4,(5,9),11,2,0x4E8AC4)
cloud(5,1,0x98A6B0,0x7C8A94); lines(5,(4,7,10,13),10,3,0x3E78B8,1)
cloud(6,0,0x74828C,0x5C6A74); lines(6,(3,5,7,9,11,13),8,6,0x2E66A8,1)
cloud(7,0,0x66727C,0x4E5A64)
for x,y in((8,8),(7,9),(7,10),(8,10),(9,10),(8,11),(7,12),(7,13),(6,14)): put(7,x,y,0xF0B428)
cloud(8,0,0x8A98A2,0x707E88)
for x,y in((4,10),(8,9),(12,10),(6,13),(10,13)):
    for dx,dy in((0,0),(1,0),(0,1),(1,1)): put(8,x+dx,y+dy,0xF4FAFF if dx+dy<2 else 0xA8C0D8)
    put(8,x-1,y+1,0x7C94AC)
cloud(9,0,0xAEBCC6,0x92A2AE)
for x,y in((4,11),(8,10),(12,11),(6,14),(10,14)):
    for dx,dy in((0,0),(1,0),(-1,0),(0,1),(0,-1)): put(9,x+dx,y+dy,0x5E9AD0 if dx or dy else 0xFFFFFF)
for y,x0,x1 in((3,1,12),(7,3,15),(11,0,11)):
    for x in range(x0,x1): put(10,x,y,0x5E86AC)
for x,y in((3,5),(8,5),(12,5),(5,9),(10,9),(3,13),(8,13)):
    for dx,dy in((0,0),(1,0),(-1,0),(0,1),(0,-1)): put(10,x+dx,y+dy,0x5E9AD0 if dx or dy else 0xFFFFFF)
for y in range(1,15):
    width=6.5*(1-(y-1)/14)**1.3+.8; mid=7.5+math.sin(y*.8)*1.1
    for x in range(16):
        if abs(x-mid)<=width: put(11,x,y,0x5A5650 if (y+x//3)%3 else 0x8A847A)
random.seed(6)
for y,x0,x1 in((2,3,13),(5,0,11),(8,4,16),(11,1,12),(13,5,14)):
    for x in range(x0,x1):
        put(12,x,y,0xC89A52 if x%5 else 0xE2BC78)
        if random.random()<.45: put(12,x,y+1,0xB2823E)
for _ in range(14): put(12,random.randrange(16),random.randrange(1,15),0xE8CB90)
# sleet: rain and wet flakes from one grey cloud
cloud(13,0,0x8E9AA4,0x74828C); lines(13,(4,9,14),10,3,0x3E78B8,1)
for x,y in((6,12),(11,11),(8,14)):
    for dx,dy in((0,0),(1,0),(0,1),(1,1)): put(13,x+dx,y+dy,0xE8F0F6 if dx+dy<2 else 0xA8B8C8)
icons.save(TX+'gui/weather.png')
# the snowdrop, and what floats in the air
pixels(["................","................","......g.........",".....g.g....g...",".....w.g...g.g..","....www.g..g.w..","....wWw.g.g.www.","....w.w.gg..wWw.","........gg..w.w.","..l.....gg......","..ll....gg...l..","...ll...gg..ll..","...lL...gg.lL...","....lL..gglL....","....lLL.ggLl....",".....lLLggll...."],
 dict(g=0x5E9A3C,l=0x7FB858,L=0x4E8A34,w=0xFFFFFF,W=0xB8DC9A)).save(TX+'block/snowdrop.png')
def blob(name,rows,pal): pixels(rows,pal,(8,8)).save(TX+f'particle/{name}.png')
F=dict(a=0xFFFFFF,b=0xE8ECEC)
blob('fluff_0',["........","...b....","..aab...",".baaaa..","..aaab..","...ab...","........","........"],F)
blob('fluff_1',["........",".b...b..","..a.a...","...a....","..a.a...",".b.a.b..","...b....","........"],F)
blob('fluff_2',["........","........","...ab...","..baa...","...ab...","........","........","........"],F)
blob('gossamer_0',["........","a.......",".aa.....","...ab...",".....aa.",".......b","........","........"],F)
blob('gossamer_1',["........","........","......ab","....aa..","..ab....","aa......","........","........"],F)
blob('gossamer_2',["...a....","....a...","....b...","....a...","...a....","...a....","..b.....","..a....."],F)
P=dict(a=0xFFE4EE,b=0xF6C4D8,c=0xFFFFFF)
blob('petal_0',["........","...a....","..aca...","..aab...","..bbb...","...b....","........","........"],P)
blob('petal_1',["........","........","..aa....",".acab...","..abb...","...b....","........","........"],P)
blob('petal_2',["........","...cc...","..caa...","..aab...","...b....","........","........","........"],P)
S=dict(a=0xFFFFFF,b=0xD8D8D8)
blob('sand_0',["........","........","..ab....","..bba...","........","....a...","........","........"],S)
blob('sand_1',["........","..a.....","........","...ab...","....a...",".b......","........","........"],S)
# snow on backs and heads: three ever thicker sprinklings of powder, each with all the flakes of the one before,
# so that the next can fade in over it; it settles in little drifts first, and fills in between them later
SPRINKLINGS=(.2,.4,.6)
random.seed(12); im=Image.new('RGBA',(64,256),(255,255,255,0))
drift=[[random.random() for _ in range(64)] for _ in range(64)]
drift=[[sum(drift[(y+b)%64][(x+a)%64]*k for a,b,k in((0,0,2),(1,0,1.5),(0,1,1.5),(-1,0,1.5),(0,-1,1.5),(1,1,1),(-1,-1,1),(1,-1,1),(-1,1,1),(2,0,.6),(0,2,.6),(-2,0,.6),(0,-2,.6))) for x in range(64)] for y in range(64)]
arrival=[[drift[y][x]+random.random()*2.2 for x in range(64)] for y in range(64)]
ranked=sorted(v for r_ in arrival for v in r_)
shade=[[random.random() for _ in range(64)] for _ in range(64)]
for band,share in enumerate(SPRINKLINGS):
    limit=ranked[int(4096*share)-1]
    for y in range(64):
        for x in range(64):
            if arrival[y][x]<=limit:
                t=shade[y][x]
                im.putpixel((x,band*64+y),((255,255,255) if t<.6 else (240,246,252) if t<.9 else (224,234,246))+(255,))
# below them, for upright sides: flakes that stick to fur and cloth in clumps
grid=[[random.random() for _ in range(64)] for _ in range(64)]
soft=[[sum(grid[(y+b)%64][(x+a)%64]*k for a,b,k in((0,0,3),(1,0,2),(0,1,2),(1,1,1.5),(-1,0,1),(0,-1,1),(2,0,.7),(0,2,.7))) for x in range(64)] for y in range(64)]
edge=sorted(v for r_ in soft for v in r_)[int(4096*.73)]; core=sorted(v for r_ in soft for v in r_)[int(4096*.83)]
for y in range(64):
    for x in range(64):
        if soft[y][x]>edge: im.putpixel((x,192+y),((255,255,255) if soft[(y-1)%64][x]<=edge else (238,245,252) if random.random()<.7 else (224,234,246))+((245,) if soft[y][x]>core else (170,)))
im.save(TX+'entity/snow_cover.png')
# butterflies: one wing each, the body on the left and the head on top
WING=["..hhhhh.","bhffffhh","bffsffhh","bfffffh.","bffffh..","bffsff..",".hffffh.","..hhhh.."]
for i,(h,f,s_) in enumerate(((0x5A2418,0xC8402A,0x6C9CF0),(0xD8C030,0xF6E650,0xF08A2A),(0x2E4488,0x5C90F4,0xC4DCFF),(0x50504C,0xF8F8F0,0x3A3A38),(0x241E16,0xF6E88C,0x3C60CC),(0x3A2418,0xF0882A,0xFADA70))):
    blob(f'butterfly_{i}',WING,dict(h=h,f=f,s=s_,b=0x2A2018))
blob('moth',WING,dict(h=0x8C7C68,f=0xCDBFA8,s=0x6E604E,b=0x5A4C3C))
im=Image.new('RGBA',(16,16),(0,0,0,0))
for y in range(16):
    for x in range(16):
        d=math.hypot(x-7.5,y-7.5); a=255 if d<1.6 else 235 if d<2.3 else max(0,int(120*(1-(d-2.3)/5.2)**2)) if d<7.5 else 0
        im.putpixel((x,y),(255,255,235 if d<2.3 else 190,a))
im.save(TX+'particle/firefly.png')
# ice that has run down and frozen: streaks of light and shade, clearer towards the tip
random.seed(44); im=Image.new('RGBA',(16,16))
for x in range(16):
    streak=random.choice((0,0,1,1,2)); 
    for y in range(16):
        if random.random()<.16: streak=random.choice((0,1,1,2))
        c=((168,212,242),(202,232,250),(244,252,255))[streak]; im.putpixel((x,y),c+(int(236-3.2*y),))
im.save(TX+'block/icicle.png')
pixels(["................",".kkkkkkkkkkkkk..",".kcwbckbwckcwk..",".kcwbckbwckcwk..","..kwbk.kwk.kwk..","..kwbk.kwk.kck..","..kwbk.kwk..k...","..kwbk..k.......","..kcbk..........","...kwk..........","...kwk..........","...kck..........","....k...........","....k...........","................","................"],
 dict(k=0x5C94C4,c=0xA8D4F2,w=0xF2FBFF,b=0xCAE6FA)).save(TX+'item/icicle.png')
# a jar with grass and fireflies
im=Image.new('RGBA',(16,16),(0,0,0,0)); g,G,wh=hx(0xA8C4CE)[:3],hx(0xD6ECF2)[:3],(255,255,255)
for y in range(7):
    for x in range(6):
        if x in(0,5) or y in(0,6): im.putpixel((x,y),(G if y in(0,) else g)+(255,))
for x,y in((1,1),(1,2),(2,1),(4,5)): im.putpixel((x,y),wh+(255,))
for y in range(6):
    for x in range(6):
        if x in(0,5) or y in(0,5): im.putpixel((6+x,y),g+(255,))
for x in range(4):
    for y in range(2): im.putpixel((x,8+y),hx((0xB98A5A,0xA87848,0xC2945F,0xA07044)[(x+y)%4]))
    for y in range(4): im.putpixel((4+x,8+y),hx((0xC69A68,0xB98A5A,0xAF8050)[(x*3+y)%3]))
for x,y,c in((8,11,0x4E8A34),(8,10,0x5E9A3C),(9,11,0x5E9A3C),(9,10,0x7FB858),(9,9,0x7FB858),(10,11,0x4E8A34),(11,11,0x5E9A3C),(11,10,0x5E9A3C),(12,11,0x4E8A34),(12,10,0x7FB858),(12,9,0x5E9A3C),(10,8,0xF4FF8A),(11,8,0xC8E850),(8,8,0xE0F870)): im.putpixel((x,y),hx(c))
for y in range(6): im.putpixel((14,y),hx(0x6A6E74 if y%2 else 0x9A9EA4))
im.putpixel((13,5),hx(0x6A6E74)); im.putpixel((15,5),hx(0x6A6E74))
GLOWS=dict(firefly=(0xC8E850,0xF4FF8A,0xE0F870),amber_firefly=(0xF0962C,0xFFD890,0xF8B858),blue_firefly=(0x58A8F8,0xD8F4FF,0x98D0FF),glowworm=(0x3CE08C,0xD0FFE0,0x84F4B4))
for kind,(deep,bright,mid) in GLOWS.items():
    for (x,y),c in(((10,8),bright),((11,8),deep),((8,8),mid)): im.putpixel((x,y),hx(c))
    im.save(TX+f'block/{kind}_jar.png')
for kind,(deep,bright,mid) in GLOWS.items():
    pixels(["................",".....kkkkkk.....",".....kKKKKk.....",".....eeeeee.....","....ewggggge....","...ewgggggge....","...ewggyggge....","...egggYyggye...","...eggggggyYe...","...egygggggge...","...eyYyggggge...","...egygLggLge...","...eLglLgLLge...","...eLLlLlLLLe...","....eeeeeeee....","................"],
     dict(k=0x8A6240,K=0xC2945F,e=0x6E8C98,g=0x2E4A4C,w=0xE8F6FA,y=deep,Y=bright,L=0x4E8A34,l=0x7FB858)).save(TX+f'item/{kind}_jar.png')
# warm clothes as they are worn: grey where dye goes, with the fur in its own colour
def wool(im,x0,y0,wide,high,base,rib=0,seed=1):
    r=random.Random(seed*977+x0*31+y0)
    for y in range(y0,y0+high):
        for x in range(x0,x0+wide):
            b=base+r.choice((-10,-5,0,0,4,9))-(14 if rib and (x-x0)%rib==0 else 0)+(6 if (x+y)%2 else 0)
            b=max(0,min(255,b)); im.putpixel((x,y),(b,b,b,255))
def fur(im,x0,y0,wide,high,seed=1):
    r=random.Random(seed*131+x0*7+y0)
    for y in range(y0,y0+high):
        for x in range(x0,x0+wide):
            c=r.choice(((250,247,240),(240,235,226),(228,221,210),(246,242,234),(216,208,196))); im.putpixel((x,y),c+(255,))
def faces(u,v,wi,he,de):
    """The six sides of a box in a texture: top, bottom, right, front, left, back."""
    return((u+de,v,wi,de),(u+de+wi,v,wi,de),(u,v+de,de,he),(u+de,v+de,wi,he),(u+de+wi,v+de,de,he),(u+2*de+wi,v+de,wi,he))
cl=Image.new('RGBA',(64,64),(0,0,0,0))
for i,f in enumerate(faces(0,0,8,4,8)): wool(cl,*f,214 if i else 226,rib=0 if i<2 else 2,seed=i)
for x in range(32):   # a lighter band with a pattern around the hat
    b=cl.getpixel((x,10)); cl.putpixel((x,10),(252,252,252,255) if x%4 in(0,1) else (150,150,150,255))
for i,f in enumerate(faces(0,12,8,2,8)): fur(cl,*f,seed=i)
for i,f in enumerate(faces(32,0,3,3,3)): fur(cl,*f,seed=i+9)
for i,f in enumerate(faces(44,0,1,4,4)): fur(cl,*f,seed=i+20)
for i,f in enumerate(faces(0,22,8,3,8)): wool(cl,*f,206,rib=0 if i<2 else 3,seed=i+3)
for i,f in enumerate(faces(32,8,3,9,1)): wool(cl,*f,212,seed=i+5)
for x in range(32,40):   # stripes and a fringe at the end of the scarf
    for y in(13,14): cl.putpixel((x,y),(250,250,250,255))
    cl.putpixel((x,16),(140,140,140,255)); cl.putpixel((x,17),(236,236,236,255) if x%2 else (170,170,170,255))
for u,wi in((0,4),(16,3)):
    for i,f in enumerate(faces(u,33,wi,5,4)): wool(cl,*f,210,seed=i+u)
    for i,f in enumerate(faces(u,42,wi,1,4)): fur(cl,*f,seed=i+u+31)
    for x in range(u+4,u+4+wi): cl.putpixel((x,39),(252,252,252,255) if (x-u)%2 else (150,150,150,255))
for i,f in enumerate(faces(40,8,1,2,2)): wool(cl,*f,204,seed=i+61)
for i,f in enumerate(faces(32,33,4,6,4)): wool(cl,*f,196 if i!=1 else 120,seed=i+70)
for x in range(32,48): cl.putpixel((x,42),(110,110,110,255))
for i,f in enumerate(faces(46,8,4,2,1)): wool(cl,*f,196,seed=i+80)
for x in range(46,56): cl.putpixel((x,10),(110,110,110,255))
for i,f in enumerate(faces(32,43,4,1,4)): fur(cl,*f,seed=i+90)
cl.save(TX+'entity/clothes.png')
# the wool or fur that looks out of lined armour, and its sign on the item
ln=Image.new('RGBA',(64,64)); random.seed(77)
for y in range(64):
    for x in range(64): c=random.choice((255,250,244,236,228,214,200)); ln.putpixel((x,y),(c,c,c,255))
ln.save(TX+'entity/lining.png')
tufts=Image.new('RGBA',(21,7),(0,0,0,0))
for i,(rows,pal) in enumerate(((["..eee..",".ewwwe.","ewwcwwe","ewcwwce","ewwwcwe",".ecwce.","..eee.."],dict(e=0x4A4A52,w=0xFFFFFF,c=0xD4D4DC)),(["..e.e..",".eweeee","ewwcwwe","ecwwcwe","ewcwwce",".ewcwe.","..eee.."],dict(e=0x4A2E1A,w=0xE4BE90,c=0xB88E60)),([".eeeee.","ewwwwbe","ewwbbbe","ewbbwbe","ebbwbbe","ebbbbbe",".eeeee."],dict(e=0x2A5A8C,w=0xF2FBFF,b=0x8CC4F0)))):
    tufts.paste(pixels(rows,pal,(7,7)),(i*7,0))
tufts.save(TX+'gui/lining.png')
# light clothes as they are worn
lc=Image.new('RGBA',(64,64),(0,0,0,0))
def put(x,y,c): lc.putpixel((x,y),hx(c))
def straw(u,v,wi,he,de,seed):
    """Woven straw: rings seen from above, plaits seen from the side."""
    r=random.Random(seed)
    for i,(x0,y0,a,b) in enumerate(faces(u,v,wi,he,de)):
        for y in range(b):
            for x in range(a):
                ring=int(max(abs(x-(a-1)/2),abs(y-(b-1)/2))) if i<2 else y
                c=236-(24 if (ring+(x+y)%2)%2 else 0)+r.choice((-8,-3,0,4,8))-(22 if i==1 else 0)
                if i<2 and wi==14 and ring>=6 and r.random()<.16: continue   # a few broken straws at the rim
                lc.putpixel((x0+x,y0+y),(c,c,c,255))
straw(0,0,8,3,8,1); straw(0,11,14,1,14,2)
for x0,y0,a,b in faces(0,26,8,1,8)[2:]:
    for x in range(a): put(x0+x,y0,0xB8322C if x%4 else 0x8E2420)
for (u,v,wi,he,de,seed) in((0,35,8,12,4,3),(48,35,4,6,4,4),(48,45,3,6,4,5)):
    r_=random.Random(seed)
    for x0,y0,a,b in faces(u,v,wi,he,de):
        for y in range(b):
            for x in range(a):
                c=244+r_.choice((-9,-4,0,0,3,7))-(7 if (x+y)%2 else 0)-(10 if y==b-1 and b>6 else 0); lc.putpixel((x0+x,y0+y),(c,c,c,255))
# the embroidery is not dyed: red and black crosses down the front, around the collar, the hem and the cuffs
front=["rkrkkrkr","..krrk..","..rkkr..","..krrk..","...rr...","..krrk..","..rkkr..","..krrk..","...rr...","........","........","rkrrkrrk"]
thread=dict(r=0xC22A2A,k=0x26201F)
top,_,right,face_,left,back=faces(24,35,8,12,4)
for y,row in enumerate(front):
    for x,c in enumerate(row):
        if c in thread: put(face_[0]+x,face_[1]+y,thread[c])
for side in(right,left,back):
    for x in range(side[2]):
        put(side[0]+x,side[1]+11,thread["rkr"[x%3]])
        if side is back: put(side[0]+x,side[1],thread["rk"[x%2]])
for x in range(8): put(top[0]+x,top[1],thread["rk"[x%2]]); put(top[0]+x,top[1]+3,thread["kr"[x%2]])
for u,wi in((0,4),(16,3)):
    for x0,y0,a,b in faces(u,51,wi,1,4)[2:]:
        for x in range(a): put(x0+x,y0,thread["rrk"[x%3]])
for x0,y0,a,b in faces(32,0,4,1,5):
    for y in range(b):
        for x in range(a): c=150+(x*7+y*5)%3*9; lc.putpixel((x0+x,y0+y),(c,c,c,255))
_,_,right,face_,left,back=faces(32,51,4,2,4)
for x0,y0,a,b in(right,face_,left,back):
    for x in range(a): lc.putpixel((x0+x,y0),(225,225,225,255))
for x in(1,2): lc.putpixel((face_[0]+x,face_[1]+1),(205,205,205,255))
for side in(right,left): lc.putpixel((side[0]+1,side[1]+1),(205,205,205,255)); lc.putpixel((side[0]+2,side[1]+1),(190,190,190,255))
lc.save(TX+'entity/light_clothes.png')
# the same things in the hand: a grey picture for the dye, and one with the fur
def clothing(name,rows):
    grey=dict(a=0xF0F0F0,b=0xD2D2D2,c=0xB0B0B0,d=0x808080,e=0x5C5C5C); furs=dict(w=0xFBF7EE,x=0xE6DED0,y=0xBFB5A4,z=0x8C8272)
    pixels(rows,grey).save(TX+f'item/{name}.png'); pixels(rows,furs).save(TX+f'item/{name}_trim.png')
clothing("warm_hat",["......yxy.......",".....ywwwy......",".....zxwxz......","....eedddee.....","...eabbbbbce....","..eabbabbbcce...","..eabaabbbbce...",".eabbabbbbbcce..",".edadadadadade..",".zyyyyyyyyyyyz..","zxwwxwwwxwwxwyz.","zwxwwwxwwwwxwxz.",".zzzzzzzzzzzzz..",".zxwz......zxwz.",".zwxz......zwxz.","..zz........zz.."])
clothing("scarf",["................","...eeeeeeee.....","..eabbbbbbce....",".eabcccccbbce...",".eabe....ebce...",".eabce..eebce...","..eabbeeabbce...","...eabbbbbce....","....eeabbcee....",".....eabbce.....",".....eabbbce....","......eabbce....","......eaaaae....","......eabbce....","......eddddde...","......e.e.e.e..."])
clothing("mittens",["................","......ee........",".....eabe.......","....eabbce..ee..","....eabbce.eabe.",".ee.eabbceeabbce","eabeeabbceeabbce","eabbeabbceeabbce",".eabbbbcee.abbce","..eadadade.eadde","..eabbbbce.eabbe","..zyyyyyyzzyyyyz","..zxwwxwxz.zxwxz","..zwxwwwxz.zwwwz","..zyyyyyyz.zyyyz","...zzzzzz...zzz."])
clothing("felt_boots",["................","..zzzzz..zzzzz..",".zxwwxyzzxwwxyz.",".zwxwwyzzwxwwyz.",".zyyyyyzzyyyyyz.","..eabce..eabce..","..eabce..eabce..","..eabce..eabce..","..eabce..eabce..","..eabce..eabce..","..eabbcee.abbcee","..eabbbbceabbbbc","..eabbbbceabbbbc","..eddddddeeddddd","..eeeeeeeeeeeeee","................"])
def bottle(name,c,steam):
    tea=dict(g=0xD8ECF2,h=0xFFFFFF,e=0x6E8C98,k=0x8A6240,K=0xB88A5C,a=c[0],b=c[1],d=c[2],s=0xF4F8FA,t=0xD4DEE6)
    rows=["................","......kKKk......","......ekke......",".....eghge......",".....egghe......","....egghgge.....","...eggggggge....","..eaaaaaaaaae...","..ehbbbbbbbde...","..ehbbbbbbbde...","..ehbbabbbbde...","..ebbbbbabbde...","..ebbbbbbbdde...","...ebbbbddde....","....eeeeeee.....","................"]
    if steam: rows=["....s....t......",".....s..t.......","....t...s.......",".....t..t.......","......kk........","....eeeeeee.....","...eggggggge....","..eaaaaaaaaae...","..ehbbbbbbbde...","..ehbbbbbbbde...","..ehbbabbbbde...","..ebbbbbabbde...","..ebbbbbbbdde...","...ebbbbddde....","....eeeeeee.....","................"]
    pixels(rows,tea).save(TX+f'item/{name}.png')
for tea,c in(("herb_tea",(0xE8C860,0xD0A23C,0x9C7424)),("berry_tea",(0xE87C6C,0xC8463E,0x8C2A2C))): bottle("cold_"+tea,c,False); bottle(tea,c,True)
# what is worn under the armour: the same cut, with a collar, cuffs and fastenings of its own
SUIT=["................","....eeeeeeee....","..eeabbbbbbcee..",".eabbabbbbbcbce.",".eabeabbbbceace.",".eabeabbbbceace.",".eabeabbbbceace.",".eddeabbbbcedde.","....eabbbbce....","....eabbbbce....","....eabeebce....","....eabeebce....","....eabeebce....","....eabeebce....","....eddeedde....","....eeeeeeee...."]
SUITS=dict(wool=(0xCDB89C,{(5,2):0xF4EEE2,(6,2):0xE6DCCA,(7,2):0xF4EEE2,(8,2):0xE6DCCA,(9,2):0xF4EEE2,(10,2):0xE6DCCA,(7,4):0x7A4A2A,(7,6):0x7A4A2A,(7,8):0x7A4A2A},0xE6DCCA),
 fur=(0x9A6A44,{(4,2):0xE4D2B4,(5,2):0xF2E6D0,(6,2):0xD8C2A0,(7,2):0xF2E6D0,(8,2):0xE4D2B4,(9,2):0xF2E6D0,(10,2):0xD8C2A0,(11,2):0xE4D2B4,(6,3):0xE4D2B4,(9,3):0xD8C2A0,(7,5):0xC8AE88,(8,9):0xC8AE88,(6,7):0xC8AE88},0xF2E6D0),
 linen=(0xEFE6D2,{(6,2):0xB8323A,(7,2):0x2A2622,(8,2):0xB8323A,(9,2):0x2A2622,(7,3):0xB8323A,(8,3):0xB8323A,(7,5):0xC9BB9C,(8,6):0xC9BB9C,(7,7):0xC9BB9C},0xC9BB9C),
 ice=(0xB4DCF4,{(5,2):0xF2FCFF,(8,2):0xF2FCFF,(10,2):0x7CC0EA,(7,4):0xFFFFFF,(6,5):0xE2F6FF,(7,5):0x5AA6DC,(8,5):0xE2F6FF,(7,6):0xFFFFFF,(9,8):0xFFFFFF,(6,8):0x7CC0EA,(5,11):0xF2FCFF,(10,12):0xF2FCFF},0x7CC0EA),
 all_season=(0x64788A,{(5,2):0xF0A03C,(6,2):0xF0A03C,(7,2):0xE8D48A,(8,2):0xE8D48A,(9,2):0x58B8E8,(10,2):0x58B8E8,(7,4):0xE8D48A,(8,4):0xC8AE5A,(7,6):0xE8D48A,(8,6):0xC8AE5A,(5,5):0xF0A03C,(5,6):0xF0A03C,(10,5):0x58B8E8,(10,6):0x58B8E8},0xE8D48A))
for kind,(base,marks,cuff) in SUITS.items():
    pixels(SUIT,dict(a=0xFFFFFF,b=0xE4E4E4,c=0xC2C2C2,d=0xB0B0B0,e=0x5E5E5E)).save(TX+f'item/{kind}_undersuit.png')
    im=Image.new('RGBA',(16,16),(0,0,0,0))
    for (x,y),c in marks.items(): im.putpixel((x,y),hx(c))
    for y,xs in((7,(2,3,12,13)),(14,(5,6,9,10))):
        for x in xs: im.putpixel((x,y),hx(cuff if x%2 else (cuff>>1&0x7F7F7F)+0x484848 if kind!='linen' else cuff))
    im.save(TX+f'item/{kind}_undersuit_trim.png')
    # as it is worn, laid out like the skin of a player: grey for the dye, and what keeps its colour
    grey=Image.new('RGBA',(64,64),(0,0,0,0)); over=Image.new('RGBA',(64,64),(0,0,0,0)); r_=random.Random(len(kind)*97)
    limbs=((16,16,8,12,4),(40,16,4,12,4),(32,48,4,12,4),(0,16,4,12,4),(16,48,4,12,4))
    for part,(u,v,wi,he,de) in enumerate(limbs):
        for side,(x0,y0,a,b) in enumerate(faces(u,v,wi,he,de)):
            for y in range(b):
                for x in range(a):
                    rib={'wool':(-16 if x%2 else 0),'fur':r_.choice((-26,-12,0,8)),'linen':(-8 if (x+y)%2 else 0),'ice':(-14 if (x+y)%4==0 else 10 if (x-y)%5==0 else 0),'all_season':(-18 if y%4==3 else 0)}[kind]
                    c=max(0,min(255,232+rib+r_.choice((-6,-2,0,3,6))-(10 if side==5 else 0))); grey.putpixel((x0+x,y0+y),(c,c,c,255))
                    end=side>1 and y>=b-2 and part>0; neck=side>1 and part==0 and y<1
                    if end or neck or side==0 and part==0 and kind=='fur':
                        t=hx(cuff); k=r_.uniform(.84,1.06); over.putpixel((x0+x,y0+y),tuple(min(255,int(q*k)) for q in t[:3])+(255,))
                    if part==0 and side==3:
                        if kind in('wool','all_season') and x==3 and y in(2,5,8): over.putpixel((x0+x,y0+y),hx(0x7A4A2A if kind=='wool' else 0xE8D48A))
                        if kind=='linen' and y<6 and x in(3,4): over.putpixel((x0+x,y0+y),hx(0xB8323A if (x+y)%2 else 0x2A2622))
                    if kind=='ice' and side>1 and r_.random()<.10: over.putpixel((x0+x,y0+y),hx(r_.choice((0xFFFFFF,0x8CCBF0,0x5AA6DC))))
                    if kind=='all_season' and side>1 and part>0 and not end and y%4==1: over.putpixel((x0+x,y0+y),hx(0xF0A03C if part in(1,3) else 0x58B8E8))
    grey.save(TX+f'entity/{kind}_undersuit.png'); over.save(TX+f'entity/{kind}_undersuit_trim.png')
# a leather flask, a fan of paper, and juice from the nether
pixels(["................",".....kk.........","....kKKk........","....eKKe.ss.....","...eeeeee..s....","..eabbbbce..s...",".eabbaabbce.s...",".eabaabbbbce....",".eabaabbbbce....",".ebbbbbbbbce....",".ebbbbbbbcce....",".ecbbbbbccde....","..ecbbbccde.....","...edcccde......","....eeeee.......","................"],
 dict(k=0x8A6240,K=0xC2945F,e=0x3C2415,a=0xC08A58,b=0x9A6238,c=0x7C4C2A,d=0x5E3820,s=0x4A2E1A)).save(TX+'item/flask.png')
pixels(["................","......eeee......","...eepwpprpee...","..ewprpwpwprwe..",".eprwpwprpwpwpe.",".ewpwprpwpwprwe.","eprpwpwpwprpwpwe","ewpwprpwpwpwprpe",".eewpwpwprpwpee.","...eewpwpwpee...",".....ebppbe.....","......ebbe......",".......bB.......",".......bB.......",".......ee.......","................"],
 dict(e=0x6B4A2B,p=0xF4E2C0,w=0xFFF8E4,r=0xD8604A,b=0xA67E48,B=0x8A6240)).save(TX+'item/fan.png')
bottle("warped_juice",(0x6CE8D4,0x22A898,0x14685E),False)
def light_clothing(name,rows):
    pixels(rows,dict(a=0xFFFFFF,b=0xE4E4E4,c=0xC2C2C2,d=0x8E8E8E,e=0x5E5E5E)).save(TX+f'item/{name}.png'); pixels(rows,dict(r=0xC22A2A,k=0x26201F)).save(TX+f'item/{name}_trim.png')
light_clothing("straw_hat",["................","................",".....eeeeee.....","....eabababe....","...eabababbce...","...ebababbbce...","...eabababbce...","...krrrrrrrrk...",".eeekrrrrrrkeee.","eababeeeeeebabce","ebababababababce","ecbabababababcde",".edcbcbcbcbcdde.","..eeeeeeeeeeee..","................","................"])
light_clothing("linen_shirt",["................","....ee....ee....","..eeabrkrkabee..",".eaabbkrrkbbabe.","eaabbbrkkrbbbabe","eabbbbkrrkbbbbce","eabbebrkkrbebbce","erkrebkrrkbekrke","ekrkebrkkrbcrkre",".eeeeabrrbbceee.","....eabkkbbce...","....eabrrbbce...","....eabbbbbce...","....erkrrkrke...","....eddddddde...","....eeeeeeee...."])
light_clothing("sandals",["................","...eee....eee...","..eaaae..eaaae..",".eaabbe..ebbaae.",".eddcde..edcdde.",".edcdde..eddcde.",".eabdbe..ebdbae.",".eabdbe..ebdbae.","..eabbe..ebbae..","..edcde..edcde..","..eddde..eddde..","..eabbe..ebbae..","..eabbe..ebbae..","..ebbce..ecbbe..","...eee....eee...","................"])
ice=pixels(["................","......kKKk......","......ekke......",".....eghge......",".....egghe......","....egghgge.....","...eiIgggiie....","..eiIIaaiIIIe...","..ehiibbbiibde..","..ehbbiIbbbbde..","..ehbbiiabbbde..","..ebbbbbabbbde..","..ebbbbbbbbdde..","...ebbbbbddde...","....eeeeeeee....","................"],dict(g=0xD8ECF2,h=0xFFFFFF,e=0x6E8C98,k=0x8A6240,K=0xB88A5C,a=0xF0C078,b=0xD8924A,d=0xA8652E,i=0xBFE4F6,I=0xF4FCFF))
ice.save(TX+'item/iced_tea.png')
# the icon that shows how warm one is: flame, embers, pale, frost, snowflake and a drop
BODY=[["................",".......r........","......rr........","......rrr...r...",".....rror..rr...","....rroor..rr...","...rrooorrrrr...","...rrooooorrrr..","..rroooyoooorr..","..rrooyyyoooor..","..rrooyyyyooor..","..rrooywwyooor..","...rroywwyoor...","....rrowwyrr....",".....rrrrrr.....","................"]]
BODY.append([r.replace('w','y').replace('y','o') if i<8 else r for i,r in enumerate(["................","................","................",".......r........","......rr........",".....rrr..r.....",".....ror.rr.....","....rroorrr.....","....rooooorr....","...rrooyooorr...","...rroyyyooor...","...rroyyyooor...","....rroyyorr....",".....rrrrrr.....","....kkkkkkkk....","................"])])
BODY.append(["................","................","................",".......c........",".......cc.......","......ccc.......",".....ccbc..c....",".....cbbcccc....","....ccbbbbcc....","....cbbwbbbc....","....cbwwwbbc....","....ccbwwbcc....",".....cccccc.....","....kkkkkkkk....","................","................"])
FL=["................",".......s........",".....s.s.s......","......sss.......","..s....s....s...","...s...s...s....","..sss..s..sss...",".....s.s.s......",".sssssssssssss..",".....s.s.s......","..sss..s..sss...","...s...s...s....","..s....s....s...","......sss.......",".....s.s.s......",".......s........"]
BODY+= [FL,FL]
DROP=["................","................","................","................","................","................",".........d......",".........dd.....","........dpd.....","........dppd....",".......dpbbd....",".......dwbbbd...",".......dwbbbd...","........dbbd....",".........dd.....","................"]
bp=dict(r=0xE0552A,o=0xF59A2E,y=0xFFD85A,w=0xFFF8D8,k=0x5A3A22,c=0x9CB4C8,b=0xD2E0EA)
sheet2=Image.new('RGBA',(144,16),(0,0,0,0))
for i,rows in enumerate(BODY): sheet2.paste(pixels(rows,bp if i<3 else dict(s=0xC4E4FA if i==3 else 0xFFFFFF)),(i*16,0))
for y in range(16):   # a cold blue rim around the last snowflake
    for x in range(16):
        if not sheet2.getpixel((64+x,y))[3] and any(0<=x+a<16 and 0<=y+b<16 and BODY[4][y+b][x+a:x+a+1]=='s' for a,b in((1,0),(-1,0),(0,1),(0,-1))): sheet2.putpixel((64+x,y),hx(0x3F7FD0))
sheet2.paste(pixels(DROP,dict(d=0x24508C,p=0x9CCCF4,b=0x5AA0E4,w=0xF0F8FF)),(80,0))
SUN=["................",".......r........","..r....r....r...","...r.......r....","......ooo.......",".....oyyyo......","....oyywyyo.....",".rr.oywwyyo.rr..","....oyywyyo.....",".....oyyyo......","......ooo.......","...r.......r....","..r....r....r...",".......r........","................","................"]
SUN2=[".......r........",".r.....r.....r..","..r...rrr...r...","...rroooorrr....","....ooyyyoor....","...royyyyyor....","..rroyywwyyorr..","rrroyywwwyyorrr.","..rroyywwyyorr..","...royyyyyor....","....ooyyyoor....","...rroooorrr....","..r...rrr...r...",".r.....r.....r..",".......r........","................"]
sheet2.paste(pixels(SUN,dict(r=0xE8A52C,o=0xF0A828,y=0xFFD85A,w=0xFFF4C0)),(96,0)); sheet2.paste(pixels(SUN2,dict(r=0xF08A24,o=0xF59A2E,y=0xFFD048,w=0xFFF8D8)),(112,0)); sheet2.paste(pixels(SUN2,dict(r=0xD8301E,o=0xF0552A,y=0xFF9A3A,w=0xFFE08A)),(128,0))
sheet2.save(TX+'gui/body.png')
# drops of water above the food: full, half and empty
drop=["....e....","...ebe...","...ebe...","..ebbbe..",".ebwbbbe.",".ebwbbde.",".ebbbdde.","..eddde..","...eee..."]
water=Image.new('RGBA',(27,9),(0,0,0,0)); full=pixels(drop,dict(e=0x12305E,b=0x3F92E8,w=0xD8F0FF,d=0x2A6CC0),(9,9)); water.paste(full,(0,0))
water.paste(pixels([row if y in(0,8) else ''.join(c if x>3 else '.' for x,c in enumerate(row)) for y,row in enumerate(drop)],dict(e=0x12305E,b=0x3F92E8,w=0xD8F0FF,d=0x2A6CC0),(9,9)),(9,0))
water.paste(pixels(drop,dict(e=0x14181E,b=0x343C46,w=0x343C46,d=0x2A313A),(9,9)),(18,0)); water.save(TX+'gui/water.png')
# the hot glow around the view
glow=Image.new('RGBA',(256,256)); random.seed(21)
for y in range(256):
    for x in range(256):
        a=abs(x-127.5)/127.5; b=abs(y-127.5)/127.5; t=max(0.0,min(1.0,(math.sqrt(a*a*a*a+b*b*b*b)-.42)/.75)); t=t*t*(3-2*t)
        glow.putpixel((x,y),(255,int(150-70*t),int(58-34*t),max(0,min(255,int(t*215+random.random())))))
glow.save(TX+'gui/heat.png'); 
for pack in("","resourcepacks/hd32/","resourcepacks/hd64/"): w(pack+A+'textures/gui/heat.png.mcmeta',{"texture":{"blur":True,"clamp":True}})
os.makedirs(TX+'mob_effect',exist_ok=True); eff=Image.new('RGBA',(18,18),(0,0,0,0)); eff.paste(pixels(BODY[0],bp),(1,1)); eff.save(TX+'mob_effect/warmed.png')
cool=Image.new('RGBA',(18,18),(0,0,0,0)); cool.paste(pixels(["................",".......e........","......ebe.......","......ebe.......",".....ebbbe......","....ebbbbbe.....","....ebbbbbe.....","...ebwbbbbbe....","...ebwbwbbbe....","..ebwbwwwbbbe...","..ebwbbwbbbde...","..ebbbbbbbbde...","..ebbbbbbbdde...","...ebbbbddde....","....eeeeeee.....","................"],dict(e=0x1B4A86,b=0x58B8E8,w=0xF0FBFF,d=0x3A8CCB)),(1,1)); cool.save(TX+'mob_effect/refreshed.png')
# the wardrobe
gui=Image.new('RGBA',(256,256),(0,0,0,0))
def rect(x0,y0,x1,y1,c):
    for y in range(y0,y1):
        for x in range(x0,x1): gui.putpixel((x,y),hx(c))
rect(2,0,174,202,0x000000); rect(0,2,176,200,0x000000); rect(1,1,175,201,0x000000)
rect(2,1,173,199,0xFFFFFF); rect(1,2,174,198,0xFFFFFF); rect(3,3,175,201,0x555555); rect(3,3,173,199,0xC6C6C6)
def slot(x,y,wide=18,high=18,c=0x8B8B8B):
    rect(x,y,x+wide,y+high,0xFFFFFF); rect(x,y,x+wide-1,y+high-1,0x373737); rect(x+1,y+1,x+wide-1,y+high-1,c)
slot(7,17,67,90,0x2A3440)
for y in range(18,106):   # a snowy evening in the mirror
    for x in range(8,73):
        t=(y-18)/88; gui.putpixel((x,y),(int(30+46*t),int(44+58*t),int(66+66*t),255))
rr=random.Random(5)
for _ in range(60): gui.putpixel((rr.randrange(8,73),rr.randrange(18,102)),(206,220,234,255))
for x in range(8,73):
    for y in range(102+int(1.6*math.sin(x/7)),106): gui.putpixel((x,y),(228,236,244,255))
for y in range(17,107):   # and a summer noon for the warm half of the year
    for x in range(176,243): gui.putpixel((x,y-17),gui.getpixel((x-169,y)))
for y in range(1,89):
    for x in range(177,242):
        t=y/88; gui.putpixel((x,y),(int(116+84*t),int(176+44*t),int(226+2*t),255))
for y in range(1,89):
    for x in range(177,242):
        d=math.hypot(x-226,y-13)
        if d<6.5: gui.putpixel((x,y),hx(0xFFF2B0))
        elif d<9.5: gui.putpixel((x,y),hx(0xF4E6B4 if (x+y)%2 else 0xD8DED0))
        h=78+3*math.sin((x-177)/9)
        if y>h: gui.putpixel((x,y),hx(rr.choice((0xE0C060,0xD6B04C,0xC99E3E,0xE8CE78)) if y>h+2 else 0xE8CE78))
hints=("warm_hat","scarf","wool_undersuit","mittens","felt_boots")
for i,name in enumerate(hints):
    slot(79,17+i*18); a=Image.open(TX+f'item/{name}.png').convert('RGBA'); b=Image.open(TX+f'item/{name}_trim.png').convert('RGBA')
    for y in range(16):
        for x in range(16):
            if a.getpixel((x,y))[3] or b.getpixel((x,y))[3]: gui.putpixel((80+x,18+i*18+y),hx(0x747474 if (x+y)%2 else 0x7A7A7A))
for r_ in range(3):
    for c_ in range(9): slot(7+c_*18,119+r_*18)
for c_ in range(9): slot(7+c_*18,177)
gui.save(TX+'gui/wardrobe.png')
# Newer parts of the mod draw and write their own things, each in a file of its own.
import glob,sys
from types import SimpleNamespace
sys.path.insert(0,'tools')
api=SimpleNamespace(R=R,A=A,D=D,M=M,B=B,T=T,TB=TB,TX=TX,EN=EN,UK=UK,w=w,tag=tag,loose=loose,one=one,face=face,item=item,recipe=recipe,shapeless=shapeless,unlock=unlock,both=both,pixels=pixels,bottle=bottle,hx=hx)
for part in sorted(glob.glob('tools/part_*.py')):
    random.seed(7); __import__(os.path.basename(part)[:-3]).build(api)
w(A+'lang/en_us.json',EN); w(A+'lang/uk_ua.json',UK)
# everything at a glance
names=['block/'+n for n in('leaf_pile_orange_0','leaf_litter_orange_0','leaf_litter_orange_2','leaf_pile_yellow_0','leaf_pile_red_0','leaf_litter_red_2','leaf_pile_brown_0','hail_dust','mud_puddle_1_0','mud_puddle_2_0','mud_puddle_3_0','mud_puddle_3_1')]+['item/'+n for n in["icicle","firefly_jar","sandals","iced_tea","cold_berry_tea"]+[f'calendar_{i}' for i in range(4)]+[f'thermometer_{i}' for i in range(0,5,2)]+[f'barometer_{i}' for i in range(0,5,2)]+['sled']+[f'season_clock_{i}' for i in range(0,16)]]
sheet=Image.new('RGBA',(12*20+4,20*5+54),(106,134,66,255))
for i,n in enumerate(names):
    im=Image.open(TX+n+'.png').crop((0,0,24 if n=='block/hailstones' else 16,16)); sheet.paste(im,(4+i%12*20,4+i//12*20),im)
sheet.paste(face48,(192,62),face48); sheet.paste(icons,(4,84),icons); im=Image.open(TX+'entity/tornado.png').crop((0,0,64,40)); sheet.paste(im,(4,106),im); im=Image.open(TX+'entity/sled.png').crop((0,0,128,40)); sheet.paste(im,(76,112),im)
sheet.resize((sheet.width*6,sheet.height*6),0).convert('RGB').save('/tmp/tex.png')
