"""Builds the Nebokrai touch layout from Zalith Launcher 2's default_layout.json.
usage: gen_layout.py default_layout.json nebokrai_layout.json [nebokrai_touch_layout.json]"""
import json,copy,sys,hashlib
d=json.load(open(sys.argv[1]))
L={l['name']:l for l in d['layers']}
tpl=L['layer2']['normalButtons'][0]
uid=lambda s,n:hashlib.md5(('nebokrai:'+s).encode()).hexdigest()[:n]
def txt(uk,ru,en): return {"default":en,"matchQueue":[{"language_tag":"uk","value":uk},{"language_tag":"ru","value":ru}]}
# x,y,w,h: fractions of the screen; sizes are tied to screen width so that nothing overlaps on 16:9 or tablets
def btn(id,t,x,y,w,h,ev,style=None):
    b=copy.deepcopy(tpl); b['text']=txt(*t); b['uuid']=uid(id,18)
    b['position']={"x":round(x/(1-w)*1e4),"y":round(y/(1-h)*1e4)}
    b['buttonSize'].update(widthPercentage=round(w*1e4),heightPercentage=round(h*1e4),widthReference='screen_width',heightReference='screen_height')
    if style: b['buttonStyle']=style
    b['clickEvents']=[{"type":a,"key":k} for a,k in ev]
    b['isSwipple']=b['isPenetrable']=b['isToggleable']=False
    return b
K=lambda *k:[('key','GLFW_KEY_'+i) for i in k]
mid=next(b for b in L['tab']['normalButtons'] if b['text']['default']=='F3')['buttonStyle'] # square corners
def layer(name,btns,hide=False):
    l=copy.deepcopy(L['control']); l.update(name=name,uuid=uid('layer:'+name,12),hide=hide,normalButtons=btns); l.pop('joystickButtons',None)
    if 'textBoxes' in l: l['textBoxes']=[]
    return l
# keep the launcher's own buttons, but in the same screen-width units
def redo(b,x,y,w,h):
    n=btn('x',('','',''),x,y,w,h,[]); b['position']=n['position']; b['buttonSize']=n['buttonSize']
bw,bh=.095,.138
for b,(x,y),t in zip(L['layer2']['normalButtons'],[(.69,.475),(.787,.475),(.69,.618),(.787,.618)],
    [('Удар','Удар','Attack'),('Дія','Действие','Use'),('Присід','Присесть','Sneak'),('Стрибок','Прыжок','Jump')]):
    redo(b,x,y,bw,bh); b['text']=txt(*t)
for b,(x,y) in [(next(q for q in L['tab']['normalButtons'] if q['text']['default']==n),p) for n,p in {'Esc':(0,0),'F3':(.105,0),'F5':(.21,0),'Tab':(0,.11),'T':(.105,.11),'IME':(.21,.11)}.items()]: redo(b,x,y,.103,.108)
for b,x in zip(L['control']['normalButtons'],(.075,.195)): redo(b,x,.276,.118,.108)
next(b for b in L['tab']['normalButtons'] if b['text']['default']=='T')['text']=txt('Чат','Чат','Chat')
next(b for b in L['tab']['normalButtons'] if b['text']['default']=='IME')['text']=txt('Клавіатура','Клавиатура','Keyboard')
# the inventory button stays clear of the hotbar even on 4:3
next(b for b in L['tab']['normalButtons'] if b['text']['default']=='E')['position']['x']=8900
more=layer('more',[
 btn('drop',('Викинути','Выбросить','Drop'),.53,.12,.085,.1,K('Q'),mid),
 btn('swap',('В ліву руку','В левую руку','Off-hand'),.617,.12,.085,.1,K('F'),mid),
 btn('hide',('Сховати команду','Скрыть команду','Hide party'),.704,.12,.085,.1,K('O'),mid),
 btn('ult2',('Ульта 2','Ульта 2','Ult 2'),.791,.12,.085,.1,K('LEFT_ALT','LEFT_SHIFT','V'),mid)],hide=True)
util=layer('nebokrai',[
 btn('pda',('КПК','КПК','PDA'),.53,.0,.085,.1,K('K'),mid),
 btn('bag',('Рюкзак','Рюкзак','Backpack'),.617,.0,.085,.1,K('B'),mid),
 btn('map',('Карта','Карта','Map'),.704,.0,.085,.1,K('N'),mid),
 btn('more',('Ще…','Ещё…','More…'),.791,.0,.085,.1,[('switch_layer',more['uuid'])],mid)])
poke=layer('pokemon',[
 btn('prev',('▲','▲','▲'),.60,.33,.07,.125,K('UP'),mid),
 btn('send',('Покемон','Покемон','Pokémon'),.672,.33,.11,.125,K('R'),mid),
 btn('next',('▼','▼','▼'),.784,.33,.07,.125,K('DOWN'),mid),
 btn('summary',('Огляд','Сводка','Summary'),.60,.475,.085,.125,K('M'),mid)])
prof=layer('profession',[
 btn('ab1',('Здібність 1','Способн. 1','Ability 1'),.893,.33,.1,.138,K('V'),mid),
 btn('ab2',('Здібність 2','Способн. 2','Ability 2'),.893,.475,.1,.138,K('LEFT_ALT','V'),mid),
 btn('ult',('Ульта','Ульта','Ultimate'),.893,.618,.1,.138,K('LEFT_SHIFT','V'),mid)])
new=[util,poke,prof,more]
gui=L['gui']['normalButtons'][0]; gui['clickEvents']+= [{"type":"switch_layer","key":l['uuid']} for l in new[:3]]
redo(gui,.895,0,.105,.1)
d['layers']+=new
d['info']['name']={"default":"Nebokrai","matchQueue":[{"language_tag":"uk","value":"Небокрай"},{"language_tag":"ru","value":"Небокрай"}]}
d['info']['versionCode']=1; d['info']['versionName']='1.0'
json.dump(d,open(sys.argv[2],'w'),ensure_ascii=False,indent=1)
# With the TouchController mod the game draws its own buttons. What is left for the launcher: closing a window and typing.
if len(sys.argv)>3:
    t=copy.deepcopy(d)
    menu=layer('menu',[
     btn('close',('✕','✕','✕'),.0,.0,.055,.1,K('ESCAPE'),mid),
     btn('ime',('Клавіатура','Клавиатура','Keyboard'),.0,.115,.1,.08,[('launcher_event','launcher.event.switch_ime')],mid)])
    menu['visibilityType']='in_menu'
    t['layers']=[menu]
    t['info']['name']={"default":"Nebokrai: touch","matchQueue":[{"language_tag":"uk","value":"Небокрай: як у Bedrock"},{"language_tag":"ru","value":"Небокрай: как в Bedrock"}]}
    json.dump(t,open(sys.argv[3],'w'),ensure_ascii=False,indent=1)
