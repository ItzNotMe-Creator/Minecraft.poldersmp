// Native protocol verification, not graphical resource-pack rendering.
const mineflayer=require('mineflayer'),assert=require('node:assert/strict'),crypto=require('node:crypto');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));let offer,titles=0,sounds=0;
const b=mineflayer.createBot({host:'127.0.0.1',port:25580,username:'SovereignTest',version:'1.21.11',auth:'offline'});
b.on('error',e=>{throw e});b.on('messagestr',s=>{console.log(s);if(s.includes('PROBE FAIL'))throw Error(s)});
b._client.on('add_resource_pack',p=>{offer=p;console.log('PACK OFFER',p.uuid,p.hash,p.forced)});
b._client.on('packet',(p,m)=>{if(/title|sound/.test(m.name)){let s=JSON.stringify(p,(_,v)=>typeof v==='bigint'?String(v):v);if(s.includes('poldersmp:cinematic')){if(m.name.includes('title'))titles++;else sounds++;}}});
function msg(text,action,timeout=25000){return new Promise((res,rej)=>{const cb=s=>{if(s.includes(text)){clearTimeout(timer);b.off('messagestr',cb);res(s)}};const timer=setTimeout(()=>{b.off('messagestr',cb);rej(Error('Missing '+text))},timeout);b.on('messagestr',cb);action?.();});}
async function cmd(c){b.chat(c);await sleep(1150)}
async function until(f,ms=25000){let t=Date.now();while(Date.now()-t<ms){if(f())return;await sleep(100)}throw Error('Timeout');}
function status(n,id=offer.uuid){b._client.write('resource_pack_receive',{uuid:id,result:n})}
async function loaded(){status(3);await sleep(100);status(4);await sleep(100);status(0);await sleep(500)}
async function done(){await until(()=>b.game.gameMode==='survival');await sleep(500);await msg('STATE INVENTORY HEALTH VISUAL JOURNAL CLEANUP PASS',()=>b.chat('/celestialprobe done'));await sleep(1150)}
async function main(){await new Promise(r=>b.once('spawn',r));b.physicsEnabled=false;await sleep(1500);
 await msg('CELESTIAL SETUP PASS',()=>b.chat('/celestialprobe setup'));await sleep(1150);
 await msg('PACK SETUP PASS',()=>b.chat('/celestialprobe packsetup optional'));await sleep(1150);
 assert.equal(offer.hash,'7af5c6700a6d42f24de1643e548f9252ea36dafb');assert.equal(offer.forced,false);
 await cmd('/joinintro preview');await msg('PACK WAIT PASS',()=>b.chat('/celestialprobe packwaiting'));await sleep(1150);
 status(0,crypto.randomUUID());await sleep(250);assert.equal(b.game.gameMode,'survival');status(3);status(4);await sleep(250);assert.equal(b.game.gameMode,'survival');
 await loaded();await until(()=>b.game.gameMode==='spectator');await sleep(600);await msg('CUSTOM MODELS PASS 48',()=>b.chat('/celestialprobe custom'));await sleep(5500);
 await msg('CUSTOM MODELS PASS 74',()=>b.chat('/celestialprobe custom'));await done();assert(titles>0);assert(sounds>=4);console.log('FULL CUSTOM INTRO PASS');
 await cmd('/joinintro preview');await until(()=>b.game.gameMode==='spectator');await sleep(700);status(7);await done();console.log('DISCARD CLEANUP PASS');
 await cmd('/joinintro pack offer');await sleep(300);status(1);await sleep(500);await cmd('/joinintro preview');await until(()=>b.game.gameMode==='spectator');await cmd('/joinintro skip');await done();console.log('OPTIONAL FALLBACK SKIP PASS');
 await cmd('/joinintro pack offer');await cmd('/joinintro preview');await msg('PACK WAIT PASS',()=>b.chat('/celestialprobe packwaiting'));await sleep(1150);await cmd('/joinintro skip');await done();console.log('SKIP WAITING PASS');
 await cmd('/celestialprobe packsetup required');await sleep(300);assert.equal(offer.forced,true);const ended=new Promise(r=>b.once('end',r));status(1);await ended;console.log('REQUIRED DECLINE DISCONNECT PASS');console.log('PACK NATIVE SUITE PASS',JSON.stringify({titles,sounds}));
}
main().then(()=>{b.quit();setTimeout(()=>process.exit(0),300)}).catch(e=>{console.error(e);b.quit();setTimeout(()=>process.exit(1),300)});setTimeout(()=>process.exit(1),180000).unref();
