// node yn.js <serverDir> <port> <mcVersion> <java> <args...>
const {spawn}=require('child_process'),fs=require('fs'),path=require('path'),mineflayer=require('mineflayer'),{Vec3}=require('vec3')
const [dir,port,ver,java,...args]=process.argv.slice(2)
const sleep=ms=>new Promise(r=>setTimeout(r,ms));let log='',srv,bot,fails=0,Block
const ok=(c,m)=>{console.log((c?'PASS ':'FAIL ')+m);if(!c)fails++}
const say=c=>srv.stdin.write(c+'\n')
async function until(re,ms,from=0){const t=Date.now();while(Date.now()-t<ms){const m=log.slice(from).match(re);if(m)return m;await sleep(100)}return null}
async function start(){log='';const t0=Date.now();srv=spawn(java,args,{cwd:dir});srv.stdout.on('data',d=>log+=d);srv.stderr.on('data',d=>log+=d)
 if(!await until(/Done \(/,200000)){console.log(log.slice(-3000));throw Error('server did not start')}console.log('  started in',Math.round((Date.now()-t0)/1000)+'s')}
async function stop(){const s=srv;say('stop');await new Promise(r=>{const k=setTimeout(()=>{console.log('FAIL server had to be killed');fails++;s.kill('SIGKILL');r()},60000);s.on('exit',()=>{clearTimeout(k);r()})})}
async function status(){const n=log.length;say('yesterday status');const m=await until(/Remembering (\d+) sounds in (\d+) runs/,5000,n);return m?[+m[1],+m[2]]:null}
async function join(){bot=mineflayer.createBot({host:'127.0.0.1',port:+port,username:'Tester',version:ver,auth:'offline'});bot.heard=[]
 bot._client.on('sound_effect',p=>bot.heard.push({t:Date.now(),x:p.x/8,y:p.y/8,z:p.z/8,id:JSON.stringify(p.soundId??p.sound??p.soundEvent),v:p.volume}))
 bot.moved=[]
 bot._client.on('block_action',p=>bot.moved.push({t:Date.now(),what:'lid',x:p.location.x,y:p.location.y,z:p.location.z,open:p.byte2>0}))
 bot._client.on('block_change',p=>{const b=bot.registry.blocksByStateId[p.type];if(!b||b.name!='oak_door')return
  bot.moved.push({t:Date.now(),what:'door',x:p.location.x,y:p.location.y,z:p.location.z,open:String(Block.fromStateId(p.type,0).getProperties().open)=='true'})})
 Block=require('prismarine-block')(bot.registry)
 bot.on('kicked',r=>console.log('KICKED',JSON.stringify(r)));bot.on('error',e=>console.log('BOTERR',e.message))
 await Promise.race([new Promise(r=>bot.once('spawn',r)),sleep(20000).then(()=>{throw Error('bot did not spawn')})]);await sleep(1500)}
const near=(h,a,b,r=3)=>Math.hypot(h.x-a,h.z-b)<=r
;(async()=>{try{
 const cfgFile=path.join(dir,'config/yesterdays_noise.properties'),old=fs.existsSync(path.join(dir,'world/data/yesterdays_noise.bin'))
 fs.mkdirSync(path.join(dir,'config'),{recursive:true});fs.writeFileSync(cfgFile,'minSecondsBetween=5\nmaxSecondsBetween=5\nvolume=banana\nboldChance=0\noldMemoryChance=1\n')
 await start();ok(!/yesterdays_noise.*(error|exception)|Mixin apply.*failed/i.test(log),'server starts with the mod')
 if(old){const s=await status();ok(s&&s[0]>0,'reads a memory file from version 1.0.0 '+s);say('yesterday clear')}
 for(const c of ['gamerule doDaylightCycle false','gamerule doMobSpawning false','gamerule doWeatherCycle false','time set 1000','difficulty peaceful'])say(c)
 await join()
 const shut='setblock 0 -60 2 oak_door[half=lower,facing=south,open=false]',shut2='setblock 0 -59 2 oak_door[half=upper,facing=south,open=false]'
 for(const c of ['fill -20 -60 -20 20 -55 20 air','setblock 2 -60 1 chest',shut,shut2,'setblock -1 -60 0 dirt','tp Tester 0.5 -60 0.5 0 0','give Tester cobblestone 8'])say(c)
 await sleep(2000)
 const at=(x,y,z)=>bot.blockAt(new Vec3(x,y,z))
 const chest=await bot.openContainer(at(2,-60,1));await sleep(6000);chest.close();await sleep(500)
 await bot.dig(at(-1,-60,0),true);await sleep(300)
 await bot.equip(bot.inventory.items().find(i=>i.name=='cobblestone'),'hand');await bot.placeBlock(at(-1,-61,0),new Vec3(0,1,0)).catch(e=>console.log('place:',e.message))
 await bot.look(Math.PI,0,true);bot.setControlState('back',true);await sleep(1800);bot.setControlState('back',false)
 say('tp Tester 0.5 -60 0.5 0 0');await sleep(500);await bot.activateBlock(at(0,-60,2));await sleep(4500)
 const s=await status();console.log('  remembered',s);ok(s&&s[0]>=8&&s[1]==1,'chest, digging, placing, steps and door are one run, despite 6 seconds in the chest')
 const total=s?s[0]:0;for(const c of ['setblock 0 -59 2 air','setblock 0 -60 2 air',shut,shut2])say(c);await sleep(500)
 // 10 blocks west of the spot, facing further west (mineflayer yaw PI/2 = west)
 const away=async()=>{say('tp Tester -10.5 -60 0.5 90 0');await sleep(400);await bot.look(Math.PI/2,0,true);await sleep(1100);bot.heard=[];bot.moved=[]}
 const here=()=>bot.heard.filter(h=>near(h,0.5,0.5,9)).length
 const shutNow=async()=>{const n=log.length;say('execute if block 0 -60 2 oak_door[open=false] if block 0 -59 2 oak_door[open=false] run say REALSHUT');return !!await until(/REALSHUT/,3000,n)}
 const first=async(ms)=>{const t=Date.now();while(!here()&&Date.now()-t<ms)await sleep(50);return here()>0}
 await away();say('execute as Tester at Tester run yesterday replay');let m=await until(/Replaying (\d+) sounds/,3000)
 let d=Date.now();while(!bot.moved.some(x=>x.what=='door'&&x.open)&&Date.now()-d<20000)await sleep(50)
 const real=await shutNow();await sleep(3500)
 const door=y=>bot.moved.filter(x=>x.what=='door'&&x.y==y).map(x=>x.open),lid=bot.moved.filter(x=>x.what=='lid').map(x=>x.open)
 console.log('  replay',m&&m[1],'heard',here(),'lid',lid,'door',door(-60),door(-59))
 ok(m&&here()==+m[1],'command replays every sound at its original place')
 ok(lid[0]===true&&lid.at(-1)===false,'player sees the chest lid open, then shut')
 ok([-60,-59].every(y=>door(y)[0]===true&&door(y).at(-1)===false),'player sees both door halves open, then the real shut door again')
 ok(real,'the real door stays shut while the player sees it open')
 const s2=await status();ok(s2&&s&&s2[0]==s[0],'replays are not recorded again')
 await away();say('time set 14000');await sleep(9000);ok(here()==0,'first night: today\'s sounds stay silent (delayDays=1)')
 await away();say('time set 30000');await sleep(6000);ok(here()==0,'next day: silent in daylight')
 await away();say('time set 38000');await sleep(33000);ok(here()==total,'next night: heard once in full, not repeated the same night ('+here()+' of '+total+')')
 await away();say('time set 62000');ok(await first(12000),'night after that: heard again');await bot.look(-Math.PI/2,0,true);await sleep(1300);const g=here();await sleep(14000)
 ok(here()==g&&g<total,'turning around stops it shortly after ('+g+' of '+total+')');ok(bot.moved.filter(x=>x.what=='lid').at(-1)?.open===false,'and the chest looks shut again')
 say('tp Tester 0.5 -60 0.5 90 0');await sleep(1000);bot.heard=[];say('time set 86000');await sleep(9000);ok(bot.heard.length==0,'silent when standing on the spot')
 await away();say('time set '+(20*24000+14000));ok(await first(12000),'three weeks later: an old memory is heard')
 const b=await status();ok(/1 of them old/.test(log),'and is counted as an old memory')
 bot.quit();await sleep(1000);await stop()
 const cfg=fs.readFileSync(cfgFile,'utf8');ok(/volume=1\.0/.test(cfg)&&/minSecondsBetween=5/.test(cfg),'config: bad value reset, good value kept')
 ok(!/yesterdaysnoise.*Exception|Exception.*yesterdaysnoise/i.test(log)&&!/ERROR.*Yesterday/i.test(log),'no errors in the log')
 if(b){await start();const a=await status();ok(a&&a[0]==b[0]&&a[1]==b[1],'memory survives a restart '+b+' -> '+a);await stop()}
}catch(e){console.log('ERROR',e.stack);fails++;try{srv.kill('SIGKILL')}catch{}}
fs.writeFileSync(path.join(dir,'test.log'),log);console.log(fails?`${fails} FAILED`:'ALL PASSED');process.exit(fails?1:0)})()
