/* La marée de Vivavoix (Vague.java, Maree.java) et de petites scènes qui jouent l'appli.
   Sans ce script, ou si le visiteur refuse les animations, chaque scène reste sur son image finale. */
{
const T=[[25, "#ff9a6b", "#ff6f7d", "#ae3541", "#7a295e", 4], [75, "#ffd65c", "#ffa94a", "#856000", "#8f4308", 4], [155, "#a5df77", "#4fc894", "#3c7431", "#0f6153", 4], [200, "#6fe3cf", "#3fbbdc", "#0f7272", "#17527f", 0], [255, "#8cc4ff", "#7f9dff", "#2563b8", "#3b3f9f", 0], [300, "#c3a6ff", "#ff9fc4", "#6742b8", "#93316f", 2], [350, "#ffa6cf", "#e592f2", "#a82f6d", "#6b2f91", 4], [260, "#cfd8e3", "#a9b8ca", "#4b5a6d", "#343f50", 0]],html=document.documentElement;
const $=(s,e=document)=>e.querySelector(s),$$=(s,e=document)=>[...e.querySelectorAll(s)];
const lire=c=>{try{return localStorage.getItem(c)}catch{}},garder=(c,v)=>{try{localStorage.setItem(c,v)}catch{}};
const calme=matchMedia('(prefers-reduced-motion:reduce)');
let arret=calme.matches||lire('arret')==='1';
const doux='cubic-bezier(.2,.8,.2,1)',saut='cubic-bezier(.3,1.6,.5,1)';

/* ---------- La marée ---------- */
const vers=(a,b,v,n)=>a+(b-a)*(1-(1-v)**n);
const eaux=[];
class Eau{
  constructor(toile,{niveau=0,depart=1,force=1,libre=false,couches=2}={}){
    Object.assign(this,{toile,but:niveau,haut:arret?niveau:depart,force,libre,couches,vitesse:.05,repos:3,houle:6,son:0,temps:Math.random()*9,visible:true,doigt:0,x:.5});
    this.c=toile.getContext('2d');
    this.taille=new ResizeObserver(()=>this.mesurer());this.taille.observe(toile);
    this.mesurer();eaux.push(this);
  }
  mesurer(){const d=Math.min(devicePixelRatio||1,2);this.d=d;this.w=this.toile.width=Math.round(this.toile.clientWidth*d);this.h=this.toile.height=Math.round(this.toile.clientHeight*d);this.teindre()}
  teindre(){const s=getComputedStyle(this.toile),g=this.c.createLinearGradient(0,0,this.w,this.h);g.addColorStop(0,s.color);g.addColorStop(1,s.borderTopColor);this.encre=g;this.dessiner()}
  niveau(n){this.son=Math.max(this.son,Math.min(1,n))}
  ecart(x,t){const s=Math.sin(x*9+t*3)+.6*Math.sin(x*19-t*4.4)+.25*Math.sin(x*37+t*7);return(this.libre?.75:Math.sin(Math.PI*x))*s/1.85}
  avancer(ms){const n=ms/16.67;this.temps+=ms/1000*(this.libre?.45:.8);this.haut=vers(this.haut,this.but,this.vitesse,n);
    const v=this.repos+this.son*17;this.houle=vers(this.houle,v,v>this.houle?.35:.1,n);this.son*=.86**n;this.doigt*=.94**n;this.dessiner()}
  dessiner(){const{c,w,h,d}=this;if(!w||!h||!this.encre)return;c.clearRect(0,0,w,h);if(this.haut>.995)return;c.fillStyle=this.encre;
    const pas=this.libre?110:48,ampleur=this.houle*d*this.force;
    for(let k=this.couches-1;k>=0;k--){const leve=k*9*d*this.force,t=this.temps*(1-k*.17)+k*2.1;c.globalAlpha=[1,.42,.2][k];c.beginPath();
      for(let i=0;i<=pas;i++){const x=i/pas,bosse=this.doigt*34*d*Math.exp(-(((x-this.x)*9)**2));
        c.lineTo(x*w,this.haut*h-leve-bosse+ampleur*(1+k*.35)*this.ecart(k%2?1-x:x,t))}
      c.lineTo(w,h);c.lineTo(0,h);c.closePath();c.fill()}
    c.globalAlpha=1}
}
const regard=new IntersectionObserver(l=>l.forEach(e=>{e.target._suivi.visible=e.isIntersecting}),{rootMargin:'60px'});
const suivre=(el,o)=>{el._suivi=o;regard.observe(el);return o};
const eau=(s,o)=>{const t=$(s);return suivre(t,new Eau(t,o))};

/* ---------- Le temps des scènes : il s'arrête hors de l'écran ou quand on met en pause ---------- */
const scenes=[];
class Scene{
  constructor(s,jouer){this.el=$(s);this.temps=0;this.attentes=[];this.visible=false;this.eaux=[];this.parle=false;this.voix=0;this.jouer=jouer;suivre(this.el,this);scenes.push(this)}
  dormir(ms){return new Promise(r=>this.attentes.push([this.temps+ms,r]))}
  async lancer(){if(this.lancee)return;this.lancee=true;for(;;)await this.jouer(this)}
  avancer(ms){this.temps+=ms;const n=ms/16.67,t=this.temps/1000;
    const cri=this.parle?.35+.65*Math.abs(Math.sin(t*9.7)*Math.cos(t*3.1+1)):0;this.voix=vers(this.voix,cri,.3,n);
    if(this.parle)this.eaux.forEach(e=>e.niveau(cri));
    if(this.onde)this.onde.style.setProperty('--voix',this.voix.toFixed(3));
    this.chaque?.(t,n);
    const dus=this.attentes.filter(a=>a[0]<=this.temps);if(dus.length){this.attentes=this.attentes.filter(a=>a[0]>this.temps);dus.forEach(a=>a[1]())}}
  /** Écrit une phrase mot à mot, comme la dictée : les derniers mots restent pâles tant qu'ils ne sont pas sûrs. */
  async dicter(p,phrase,rythme=1){p.textContent='';this.parle=true;const mots=phrase.split(' '),faits=[];
    for(const m of mots){const i=document.createElement('i');i.textContent=m;i.className='pale';p.append(i,' ');faits.push(i);
      i.animate([{opacity:0,translate:'0 .35em'},{}],{duration:260,easing:doux});
      if(faits.length>2)faits[faits.length-3].className='';
      await this.dormir((110+m.length*38)*rythme)}
    this.parle=false;await this.dormir(260);faits.forEach(i=>i.className='')}
}
const presser=e=>e.animate([{scale:1},{scale:.9,offset:.35},{scale:1}],{duration:380,easing:doux});
let avant=0,tourne=false;
const image=t=>{if(arret){tourne=false;return}const ms=Math.min(50,t-avant||16);avant=t;
  scenes.forEach(s=>s.visible&&s.avancer(ms));eaux.forEach(e=>e.visible&&e.avancer(ms));requestAnimationFrame(image)};
const demarrer=()=>{if(arret||tourne)return;tourne=true;avant=performance.now();scenes.forEach(s=>s.lancer());requestAnimationFrame(image)};

/* ---------- Accueil : une conversation dictée ---------- */
html.classList.add('js');
const haut=$('.haut'),mer=eau('.haut>canvas',{depart:1,niveau:.12,force:1.7,libre:true,couches:3});
const poserMer=()=>{mer.but=112/haut.offsetHeight;if(arret){mer.haut=mer.but;mer.dessiner()}};
const surMer=new ResizeObserver(poserMer);surMer.observe(haut);poserMer();mer.vitesse=.03;
const petite=eau('.panneau canvas',{niveau:.09,depart:.09});
const CONVERSATION=[['Je pars du travail, j’arrive vers 19 h.','Super, on mange chez Léa.'],['Parfait, j’apporte le dessert et les boissons.','Tu es génial !'],['On se retrouve devant la gare ?','Oui, à tout de suite.']];
let tour=0;
const scene1=new Scene('.haut .tel',async s=>{
  const fil=$('.fil'),dicte=$('.panneau .dicte'),bouton=$('.panneau b'),etat=$('.panneau .tete span');
  const pousser=(texte,moi)=>{const p=document.createElement('p');p.textContent=texte;if(moi)p.className='m';fil.append(p);
    const h=p.offsetHeight+8;$$('p',fil).forEach(x=>x!==p&&x.animate([{translate:`0 ${h}px`},{}],{duration:460,easing:doux}));
    while(fil.children.length>5)fil.firstChild.remove();return p};
  const mode=parle=>{bouton.classList.toggle('parle',parle);etat.textContent=parle?'Je t’écoute':'Prêt'};
  if(!s.debut){s.debut=true;dicte.textContent='';mode(false);petite.but=petite.haut=1;$$('p',fil).slice(1).forEach(p=>p.remove());await s.dormir(1100)}
  const[dit,reponse]=CONVERSATION[tour++%3];
  presser(bouton);await s.dormir(150);mode(true);petite.vitesse=.11;petite.but=.09;await s.dormir(520);
  await s.dicter(dicte,dit);await s.dormir(420);
  presser(bouton);await s.dormir(140);
  const de=dicte.getBoundingClientRect();dicte.textContent='';mode(false);petite.vitesse=.07;petite.but=1;
  const p=pousser(dit,true),a=p.getBoundingClientRect();
  p.animate([{translate:`${de.left-a.left}px ${de.top-a.top}px`,scale:1.08,opacity:.6},{}],{duration:620,easing:doux});
  await s.dormir(950);
  const points=pousser('',false);points.className='points';points.innerHTML='<i></i><i></i><i></i>';
  points.animate([{scale:.6,opacity:0},{}],{duration:300,easing:saut});await s.dormir(1250);
  points.className='';points.textContent=reponse;points.animate([{scale:.92},{}],{duration:320,easing:saut});await s.dormir(1500);
});
scene1.eaux=[petite,mer];scene1.onde=haut;
/* Le téléphone flotte et suit la souris ; la surface de l'eau se soulève sous elle. */
let px=0,py=0,ax=0,ay=0;
if(matchMedia('(hover:hover)').matches)haut.addEventListener('pointermove',e=>{const r=haut.getBoundingClientRect();
  mer.x=(e.clientX-r.left)/r.width;mer.doigt=Math.min(1,mer.doigt+Math.hypot(e.movementX,e.movementY)/160);px=mer.x-.5;py=(e.clientY-r.top)/r.height-.5},{passive:true});
scene1.chaque=(t,n)=>{ax=vers(ax,px,.06,n);ay=vers(ay,py,.06,n);
  scene1.el.style.transform=`perspective(1100px) translateY(${(Math.sin(t*1.1)*7).toFixed(2)}px) rotateY(${(-9+ax*20).toFixed(2)}deg) rotateX(${(3-ay*14).toFixed(2)}deg)`};

/* ---------- Windows : maintenir, parler, relâcher ---------- */
if($('.pc')){
  const vague=eau('.flotte canvas',{niveau:.13,depart:.13});let n=0;
  const TEXTES=['Salut Julien, la réunion de demain est déplacée à quinze heures.','Le client a demandé une page de plus.','Tu peux me renvoyer le document ce soir ?'];
  const s2=new Scene('.pc',async s=>{
    const ecrit=$('.ecrit'),flotte=$('.flotte'),dicte=$('.dicte',flotte),heure=$('.heure',flotte),touches=$$('.pc kbd');
    if(n%3===0){ecrit.animate([{},{opacity:0}],{duration:300});await s.dormir(280);ecrit.textContent='';dicte.textContent='';flotte.classList.add('parti');await s.dormir(700)}
    for(const k of touches){k.classList.add('tenue');await s.dormir(130)}
    dicte.textContent='';heure.textContent='0:00';vague.haut=1;vague.but=.13;vague.vitesse=.12;flotte.classList.remove('parti');await s.dormir(480);
    const debut=s.temps;s.chaque=()=>{heure.textContent='0:0'+Math.min(9,Math.floor((s.temps-debut)/1000))};
    await s.dicter(dicte,TEXTES[n%3]);await s.dormir(350);s.chaque=null;
    touches.forEach(k=>k.classList.remove('tenue'));flotte.classList.add('parti');
    const i=document.createElement('i');i.textContent=TEXTES[n%3]+' ';ecrit.append(i);
    i.animate([{backgroundSize:'100% 100%'},{backgroundSize:'0% 100%'}],{duration:1100,easing:'ease-out'});
    n++;await s.dormir(n%3?1500:3200)});
  s2.eaux=[vague];
}

/* ---------- Les trois tuiles ---------- */
new Scene('.t1',async s=>{const m=$$('.t1 i');m.forEach(i=>{i.textContent=i.dataset.brut;i.style.opacity=0});await s.dormir(200);
  for(const i of m){i.style.opacity=.62;i.animate([{opacity:0,translate:'0 .3em'},{}],{duration:240,easing:doux});await s.dormir(190)}
  await s.dormir(650);
  for(const i of m){i.style.opacity=1;if(i.textContent!==i.dataset.net){i.textContent=i.dataset.net;i.animate([{scale:1.22,color:'var(--accent)'},{}],{duration:520,easing:saut})}await s.dormir(70)}
  await s.dormir(3200)});
new Scene('.t2',async s=>{const m=$('.t2 mark'),d=$('.t2 .doigt');m.textContent='garde';m.className='';await s.dormir(1100);
  d.style.left=m.offsetLeft+m.offsetWidth/2+'px';d.style.top=m.offsetTop+m.offsetHeight/2+'px';
  d.animate([{opacity:0,scale:2.2},{opacity:.5,scale:1,offset:.45},{opacity:.5,scale:.8,offset:.6},{opacity:0,scale:1.9}],{duration:900,easing:'ease-out'});await s.dormir(460);
  m.className='choisi';presser(m);await s.dormir(500);m.textContent='';m.className='choisi ecoute';for(let i=0;i<4;i++)m.append(document.createElement('b'));await s.dormir(1300);
  m.className='choisi';m.textContent='gare';m.animate([{scale:.8},{}],{duration:420,easing:saut});await s.dormir(3000)});
new Scene('.t3',async s=>{const b=$$('.t3 i');b.forEach(i=>{i.className='';i.style.scale='1 .12'});await s.dormir(400);
  for(const i of b){i.style.scale='1 1';i.animate([{scale:'1 .12'},{scale:'1 1.25',offset:.5},{scale:'1 1'}],{duration:420,easing:doux});await s.dormir(48)}
  await s.dormir(500);
  for(const i of b){i.className='lui';i.animate([{translate:'0 0'},{translate:'0 -9px',offset:.4},{translate:'0 0'}],{duration:420,easing:doux});await s.dormir(42)}
  await s.dormir(2400)});

/* ---------- Duo : la couleur de celui qui parle gagne du terrain ---------- */
const duo=eau('.face canvas',{niveau:.5,depart:.5,couches:1});
const s4=new Scene('.duo .tel',async s=>{
  const[lui,moi]=$$('.moitie'),q=(m,k)=>$(k,m);
  const jouer=async(qui,autre,niveau,cle)=>{for(const m of[lui,moi])q(m,'p').textContent='';
    presser(q(qui,'.parler'));qui.classList.add('actif');duo.but=niveau;duo.vitesse=.06;await s.dormir(420);
    await s.dicter(q(qui,'p'),qui.dataset[cle]);qui.classList.remove('actif');await s.dormir(380);
    autre.classList.add('dit');await s.dicter(q(autre,'p'),autre.dataset[cle],.75);autre.classList.remove('dit');duo.but=.5;await s.dormir(1900)};
  await jouer(moi,lui,.36,'a');await jouer(lui,moi,.64,'b')});
s4.eaux=[duo];

$$('.bord').forEach(t=>{const e=suivre(t,new Eau(t,{niveau:.55,depart:.55,force:1.5,libre:true}));e.repos=9});

/* ---------- Couleurs : l'eau monte avec la page, puis la teinte choisie se répand ---------- */
const bande=$('.couleurs'),teinte=eau('.couleurs>canvas',{niveau:.08,depart:1,force:1.6,libre:true,couches:3});teinte.vitesse=.09;teinte.repos=5;
const monter=()=>{const r=bande.getBoundingClientRect(),p=(innerHeight-r.top)/(innerHeight*.62);teinte.but=Math.max(.08,Math.min(1,1.05-p))};
addEventListener('scroll',monter,{passive:true});monter();
const B=$$('.bacs button');
B.forEach((b,i)=>b.onclick=()=>{const t=T[i],o=T[t[5]];
  const poser=()=>{['--h','--j1','--j2','--n1','--n2'].forEach((n,k)=>html.style.setProperty(n,t[k]));
    ['--J1','--J2','--N1','--N2'].forEach((n,k)=>html.style.setProperty(n,o[k+1]));
    B.forEach(x=>x.setAttribute('aria-pressed',x===b));eaux.forEach(e=>{e.teindre();e.son=1})};
  if(arret||!document.startViewTransition)return poser();
  const r=$('i',b).getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2,R=Math.hypot(Math.max(x,innerWidth-x),Math.max(y,innerHeight-y));
  document.startViewTransition(poser).ready.then(()=>html.animate({clipPath:[`circle(0 at ${x}px ${y}px)`,`circle(${R}px at ${x}px ${y}px)`]},{duration:850,easing:'cubic-bezier(.5,0,.2,1)',pseudoElement:'::view-transition-new(root)'})).catch(()=>{})});
matchMedia('(prefers-color-scheme:dark)').addEventListener('change',()=>eaux.forEach(e=>e.teindre()));

/* ---------- Entrées : rien n'est caché d'avance, le mouvement part quand on arrive ---------- */
if(!arret){
  const h=$('h1');h.innerHTML=h.textContent.split(' ').map(m=>`<span>${m.replace(/&/g,'&amp;').replace(/</g,'&lt;')}</span>`).join(' ');
  $$('span',h).forEach((m,i)=>m.animate([{opacity:0,translate:'0 .5em',rotate:'3deg'},{}],{duration:800,delay:120+i*150,easing:doux,fill:'backwards'}));
  $$('.haut .lead,.magasins,.etat').forEach((e,i)=>e.animate([{opacity:0,translate:'0 24px'},{}],{duration:800,delay:420+i*130,easing:doux,fill:'backwards'}));
}
const entrees=new IntersectionObserver(l=>l.forEach(e=>{if(!e.isIntersecting)return;entrees.unobserve(e.target);if(arret||scrollY<8)return;
  e.target.animate([{opacity:0,translate:'0 44px'},{}],{duration:900,delay:(e.target.dataset.rang||0)*90,easing:doux,fill:'backwards'})}),{threshold:.05});
$$('main h2,main .lead,.trois .dans>div,.langues,.prive p,dl>div').forEach(e=>entrees.observe(e));
$$('.trois .dans>div').forEach((e,i)=>e.dataset.rang=i);
$$('.bacs button').forEach((e,i)=>{e.dataset.rang=i*.6;entrees.observe(e)});

/* ---------- Langue et pause ---------- */
const L=$('#langue');
L.onchange=()=>{garder('langue',L.value);location.href='../'+L.value+'/'};
$$('.toutes a').forEach(a=>a.onclick=()=>garder('langue',a.hreflang));
addEventListener('pageshow',()=>{L.value=html.lang});
const P=$('#pause'),montrer=()=>{P.setAttribute('aria-pressed',arret);html.classList.toggle('arret',arret)};
P.hidden=false;montrer();
P.onclick=()=>{arret=!arret;garder('arret',arret?'1':'0');montrer();demarrer()};
demarrer();
}
