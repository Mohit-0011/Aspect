'use strict';
const byId = id => document.getElementById(id);
const glyph = name => '<svg class="ic" aria-hidden="true"><use href="#i-' + name + '"/></svg>';
const label = (el, text) => { el.setAttribute('aria-label', text); el.title = text; };
const menu = byId('menu'), links = byId('links');
function navigation(open) {
  menu.setAttribute('aria-expanded', String(open));
  menu.innerHTML = glyph(open ? 'close' : 'menu');
  links.classList.toggle('open',open);
}
menu.onclick = event => {
  event.stopPropagation();
  navigation(!links.classList.contains('open'));
};
document.addEventListener('click', () => {
  if (links.classList.contains('open')) navigation(false);
});

const video = byId('video'), stage = byId('stage'), note = byId('note');
const list = byId('list'), toggle = byId('toggle'), center = byId('center');
const seek = byId('seek'), mute = byId('mute'), fit = byId('fit'), rate = byId('rate');
const samples = {
  shorts: ['Island_Surf','Cappadocia','Into_the_Clouds'],
  wide: ['Above_the_Dolomites','Rainy_Streets','The_Lineup']
};
const queue = {};
for (const [key, names] of Object.entries(samples)) {
  queue[key] = names.map(name => ({
    src:'media/' + name + '.mp4', poster:'media/' + name + '.webp',
    title:name.replaceAll('_',' '), duration:name === 'The_Lineup' ? 5 : 10
  }));
}
const modeButtons = [...document.querySelectorAll('[data-mode]')];
const speeds = [0.5,0.75,1,1.25,1.5,2];
let mode='shorts', current, speed=1, cover=false, local=null, start=null;
let chosen={shorts:0,wide:0};
function time(value) {
  value = Number.isFinite(value) ? Math.max(0, Math.floor(value)) : 0;
  return Math.floor(value/60) + ':' + String(value%60).padStart(2,'0');
}
function position() {
  const end = video.duration || current.duration;
  const share = end ? 100*video.currentTime/end : 0;
  seek.value = share;
  seek.style.setProperty('--percent',share+'%');
  byId('timing').textContent = time(video.currentTime)+' / '+time(end);
  seek.setAttribute('aria-valuetext',time(video.currentTime)+' of '+time(end));
}
function status(message='') {
  note.hidden = !message;
  note.textContent = message;
}
function setFit(fill) {
  cover = fill;
  video.style.objectFit=fill?'cover':'contain';
  fit.textContent=fill?'Cover':'Fit';
  label(fit,fill?'Switch to Fit':'Switch to Cover');
}
function reflect() {
  const paused = video.paused;
  center.hidden=!paused;
  toggle.innerHTML=glyph(paused?'play':'pause');
  label(toggle,paused?'Play':'Pause');
}
function sound() {
  mute.innerHTML=glyph(video.muted?'muted':'audio');
  label(mute,video.muted?'Unmute':'Mute');
}
function play() {
  status();
  const source = current;
  video.play().catch(error=>{
    if (current !== source || error.name === 'AbortError') return;
    reflect();
    status(error.name === 'NotAllowedError' ? 'Tap play to start.' :
      current.local ? 'This browser cannot play that file. Try a different video.' : 'This clip could not load. Try another or check your connection.');
  });
}
function select(type, index, autoplay=true) {
  video.pause();
  mode=type; chosen[mode]=index; current=queue[mode][index]; status();
  modeButtons.forEach(button=>button.setAttribute('aria-pressed',String(button.dataset.mode===type)));
  list.replaceChildren();
  queue[type].forEach((item,i)=>{
    const btn=document.createElement('button');
    btn.type='button';btn.className='clip';
    btn.setAttribute('aria-pressed',String(i===index));
    if(item.local) btn.innerHTML='<span class="local-icon">'+glyph('folder')+'</span>';
    else {
      const img=document.createElement('img');
      img.src=item.poster;img.alt='';btn.append(img);
    }
    const title=document.createElement('span');
    title.textContent=item.title;
    btn.append(title);
    if(i===index) btn.insertAdjacentHTML('beforeend',glyph('play'));
    btn.onclick=()=>{if (i===chosen[mode]) changePlay();else select(type,i);};
    list.append(btn);
  });
  byId('now').textContent=current.title;
  byId('modehint').textContent=current.local ? 'This video is open on your device only.' : (mode==='wide' ? 'Use Fit or Cover to change the framing.' : 'Swipe up on the video or pick another clip.');
  byId('credit').hidden=!!current.local;
  byId('backdrop').style.backgroundImage=current.poster ? 'url("'+current.poster+'")' : 'none';
  if (current.poster) video.poster=current.poster; else video.removeAttribute('poster');
  video.setAttribute('aria-label',current.title);
  video.src=current.src;
  video.muted=true; mute.hidden=!current.local; sound();
  video.playbackRate=speed;
  setFit(false);position();reflect();
  if(autoplay) play();
}
function changePlay(){if(video.paused) play();else video.pause();}
function cycle(dir=1) {
  const length=queue[mode].length;
  select(mode,(chosen[mode]+length+dir)%length);
}
modeButtons.forEach(b=>b.onclick=()=>{ if (b.dataset.mode!==mode) select(b.dataset.mode,chosen[b.dataset.mode]); });
center.onclick=toggle.onclick=changePlay;
video.onclick=e=>{if(!start?.swiped) changePlay();start=null;};
video.addEventListener('pointerdown',e=>{start={x:e.clientX,y:e.clientY,swiped:false};});
video.addEventListener('pointerup',e=>{
  if(!start)return;
  const delta=start.y-e.clientY;
  if(Math.abs(delta)>48 && Math.abs(delta)>Math.abs(e.clientX-start.x)){
    start.swiped=true;
    cycle(delta>0?1:-1);
  }
});
video.addEventListener('pointercancel',()=>start=null);
byId('try').addEventListener('click',()=>{ if (video.paused) play(); });
byId('next').onclick=()=>cycle();
fit.onclick=()=>setFit(!cover);
mute.onclick=()=>{ video.muted=!video.muted; sound(); };
rate.onclick=()=>{
  speed=speeds[(speeds.indexOf(speed)+1)%speeds.length];
  video.playbackRate=speed;
  rate.textContent=speed+'×';label(rate,'Playback speed '+speed+'×. Change speed');
};
seek.oninput=()=>{ if(Number.isFinite(video.duration)) video.currentTime=Number(seek.value)*video.duration/100;position(); };
video.addEventListener('timeupdate',position);
video.addEventListener('loadedmetadata',()=>{position();video.playbackRate=speed;});
video.addEventListener('playing',()=>{status();reflect();});
video.addEventListener('pause',reflect);
video.addEventListener('error',()=>{reflect();status(current.local?'This type of video is not supported here. Try a different file.':'Cannot load this clip. Check your connection or open a local video.');});
byId('fs').onclick=async()=>{
  try{
    if(document.fullscreenElement) await document.exitFullscreen();
    else if(stage.requestFullscreen) await stage.requestFullscreen();
    else if(video.webkitEnterFullscreen) video.webkitEnterFullscreen();
    else stage.classList.toggle('expanded');
  }catch{stage.classList.toggle('expanded');}
};
stage.addEventListener('keydown',e=>{
  if(e.target.closest('input,button')) return;
  if(e.key===' ' || e.key==='k'){e.preventDefault();changePlay();}
  if(e.key==='ArrowRight'||e.key==='ArrowLeft'){
    e.preventDefault();
    if(Number.isFinite(video.duration))video.currentTime=Math.max(0,Math.min(video.duration,video.currentTime+(e.key==='ArrowRight'?2:-2)));
  }
});
document.addEventListener('visibilitychange',()=>{if(document.hidden)video.pause();});
if('IntersectionObserver' in window) new IntersectionObserver(entries=>{
  if (!entries[0].isIntersecting && !document.fullscreenElement && !stage.classList.contains('expanded')) video.pause();
}).observe(stage);
const file=byId('file');
let request=0;
byId('choose').onclick=()=>file.click();
file.onchange=()=>{
  const f=file.files[0];if(!f)return;
  file.value='';
  const token=++request;
  const src=URL.createObjectURL(f),probe=document.createElement('video');
  probe.preload='metadata';probe.muted=true;
  video.pause();status('Reading video…');
  const fail=()=>{ URL.revokeObjectURL(src); if(token===request)status('This browser cannot open that video. Try an MP4 file.'); };
  probe.onerror=fail;
  probe.onloadedmetadata=()=>{
    if(token!==request||!probe.videoWidth||!Number.isFinite(probe.duration)){fail();return;}
    if(local) {
      for (const k of Object.keys(queue)) {
        queue[k]=queue[k].filter(item=>item!==local);
        if(chosen[k]>=queue[k].length)chosen[k]=0;
      }
      URL.revokeObjectURL(local.src);
    }
    const type=probe.videoHeight>probe.videoWidth?'shorts':'wide';
    local={local:true,src,duration:probe.duration,title:f.name};
    probe.onerror=null;probe.removeAttribute('src');probe.load();
    queue[type].push(local);
    select(type,queue[type].length-1);
  };
  probe.src=src;
};
select('shorts',0,false);

// The guide illustrates the Android controls independently of the web player.
const gestures = [...document.querySelectorAll('[data-gesture]')];
const gestureArt = document.querySelector('.gesture-art');
const gestureTips = document.querySelectorAll('[data-tip]');
gestures.forEach(button => {
  button.addEventListener('click', () => {
    const gesture = button.dataset.gesture;
    gestures.forEach(choice => choice.setAttribute('aria-pressed', String(choice === button)));
    gestureTips.forEach(tip => { tip.hidden = tip.dataset.tip !== gesture; });
    gestureArt.dataset.scene = gesture;
  });
});

const all=byId('all'),gallery=byId('gallery'),viewer=byId('viewer'),shots=[...gallery.querySelectorAll('button')];
let shot=0;
function show(index) {
  shot=(index+shots.length)%shots.length;
  const btn=shots[shot],img=btn.querySelector('img');
  byId('large').src=img.src;byId('large').alt=img.alt;
  byId('count').textContent=(shot+1)+' / '+shots.length;
  byId('caption').textContent=btn.textContent.trim();
  if(!viewer.open){video.pause();viewer.showModal();}
}
all.onclick=()=>{
  const opened=gallery.classList.toggle('open');
  all.setAttribute('aria-expanded',String(opened));all.textContent=opened?'Show fewer':'Show all 8';
};
document.querySelectorAll('[data-index]').forEach(btn=>btn.onclick=()=>show(Number(btn.dataset.index)));
byId('before').onclick=()=>show(shot-1);
byId('after').onclick=()=>show(shot+1);
byId('close').onclick=()=>viewer.close();
viewer.onclick=e=>{if(e.target===viewer)viewer.close();};
document.addEventListener('keydown',e=>{
  if(e.key==='Escape'){if(links.classList.contains('open'))navigation(false);stage.classList.remove('expanded');}
  if(!viewer.open)return;
  if(e.key==='ArrowRight')show(shot+1);
  if(e.key==='ArrowLeft')show(shot-1);
});
const copy=byId('copy');
copy.onclick=async()=>{
  try{
    await navigator.clipboard.writeText(copy.dataset.url);
    copy.querySelector('span').textContent='Copied';
    setTimeout(()=>copy.querySelector('span').textContent='Copy URL',2500);
  }catch{window.prompt('Copy this address into F-Droid',copy.dataset.url);}
};
