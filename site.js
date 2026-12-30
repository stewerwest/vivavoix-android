/* La marée de Vivavoix (Vague.java, Maree.java), de petites scènes qui jouent l'appli, et une mise en scène au défilement.
   Trois niveaux, sur la balise html :
     plein  : tout bouge ;
     leger  : l'appareil demande moins d'animations. L'eau et les démonstrations vivent, sans zoom, ni parallaxe, ni vol ;
     arret  : le visiteur a mis en pause.
   Sans ce script, chaque scène reste sur son image finale. */
{
const T=[[25, "#ff9a6b", "#ff6f7d", "#ae3541", "#7a295e", 4], [75, "#ffd65c", "#ffa94a", "#856000", "#8f4308", 4], [155, "#a5df77", "#4fc894", "#3c7431", "#0f6153", 4], [200, "#6fe3cf", "#3fbbdc", "#0f7272", "#17527f", 0], [255, "#8cc4ff", "#7f9dff", "#2563b8", "#3b3f9f", 0], [300, "#c3a6ff", "#ff9fc4", "#6742b8", "#93316f", 2], [350, "#ffa6cf", "#e592f2", "#a82f6d", "#6b2f91", 4], [260, "#cfd8e3", "#a9b8ca", "#4b5a6d", "#343f50", 0]],DUO={"en": ["English", "Speak", "A table for two, please.", "Of course, follow me."], "es": ["Español", "Hablar", "Una mesa para dos, por favor.", "Por supuesto, síganme."], "de": ["Deutsch", "Sprechen", "Einen Tisch für zwei, bitte.", "Natürlich, folgen Sie mir."], "it": ["Italiano", "Parla", "Un tavolo per due, per favore.", "Certo, seguitemi."], "pt": ["Português", "Falar", "Uma mesa para dois, por favor.", "Claro, sigam-me."], "ro": ["Română", "Vorbește", "O masă pentru două persoane, vă rog.", "Desigur, urmați-mă."], "nl": ["Nederlands", "Spreken", "Een tafel voor twee, alstublieft.", "Natuurlijk, volgt u mij."], "da": ["Dansk", "Tal", "Et bord til to, tak.", "Selvfølgelig, følg med mig."], "sv": ["Svenska", "Prata", "Ett bord för två, tack.", "Självklart, följ med mig."], "fi": ["Suomi", "Puhu", "Pöytä kahdelle, kiitos.", "Totta kai, seuratkaa minua."], "et": ["Eesti", "Räägi", "Laud kahele, palun.", "Muidugi, tulge minuga."], "lv": ["Latviešu", "Runāt", "Galdiņu diviem, lūdzu.", "Protams, nāciet man līdzi."], "lt": ["Lietuvių", "Kalbėti", "Staliuką dviem, prašau.", "Žinoma, eikite paskui mane."], "pl": ["Polski", "Mów", "Stolik dla dwojga, proszę.", "Oczywiście, proszę za mną."], "cs": ["Čeština", "Mluvit", "Stůl pro dva, prosím.", "Jistě, pojďte za mnou."], "sk": ["Slovenčina", "Hovoriť", "Stôl pre dvoch, prosím.", "Samozrejme, poďte za mnou."], "sl": ["Slovenščina", "Govori", "Mizo za dva, prosim.", "Seveda, sledite mi."], "hr": ["Hrvatski", "Govori", "Stol za dvoje, molim.", "Naravno, pođite za mnom."], "bg": ["Български", "Говори", "Маса за двама, моля.", "Разбира се, последвайте ме."], "ru": ["Русский", "Говорить", "Столик на двоих, пожалуйста.", "Конечно, пройдёмте за мной."], "uk": ["Українська", "Говорити", "Столик на двох, будь ласка.", "Звичайно, ходімо за мною."], "el": ["Ελληνικά", "Μιλήστε", "Ένα τραπέζι για δύο, παρακαλώ.", "Βεβαίως, ακολουθήστε με."], "hu": ["Magyar", "Beszéd", "Két személyre kérek asztalt.", "Természetesen, kövessenek."]},html=document.documentElement;
const $=(s,e=document)=>e.querySelector(s),$$=(s,e=document)=>[...e.querySelectorAll(s)];
const lire=c=>{try{return localStorage.getItem(c)}catch{}},garder=(c,v)=>{try{localStorage.setItem(c,v)}catch{}};
const calme=matchMedia('(prefers-reduced-motion:reduce)'),souris=matchMedia('(hover:hover) and (pointer:fine)').matches;
let choix=lire('mouvement'),niveau=choix==='arret'?'arret':calme.matches&&choix!=='plein'?'leger':'plein';
const fixe=()=>niveau==='arret',plein=()=>niveau==='plein';
const doux='cubic-bezier(.2,.8,.2,1)',saut='cubic-bezier(.3,1.6,.5,1)';
const vers=(a,b,v,n)=>a+(b-a)*(1-(1-v)**n),borner=(x,a=0,b=1)=>Math.max(a,Math.min(b,x)),lisse=x=>x*x*(3-2*x);
const entre=(p,a,b)=>lisse(borner((p-a)/(b-a)));
html.classList.add('js',niveau);

/* ---------- La marée ---------- */
const eaux=[];let finesse=1;
class Eau{
  constructor(toile,{niveau=0,depart=1,force=1,libre=false,couches=2,vie=false}={}){
    Object.assign(this,{toile,but:niveau,haut:fixe()?niveau:depart,force,libre,couches,vie,vitesse:.05,repos:3,houle:6,son:0,temps:Math.random()*9,visible:true,doigt:0,x:.5,bulles:[],gouttes:[],ronds:[]});
    this.c=toile.getContext('2d');this.taille=new ResizeObserver(()=>this.mesurer());this.taille.observe(toile);this.mesurer();eaux.push(this);
  }
  mesurer(){const d=Math.min(devicePixelRatio||1,this.vie?1.5:2,Math.sqrt(1.8e6/(this.toile.clientWidth*this.toile.clientHeight||1)))*finesse;this.d=d;this.w=this.toile.width=Math.round(this.toile.clientWidth*d);this.h=this.toile.height=Math.round(this.toile.clientHeight*d);this.teindre()}
  teindre(){const s=getComputedStyle(this.toile),g=this.c.createLinearGradient(0,0,this.w,this.h);g.addColorStop(0,s.color);g.addColorStop(1,s.borderTopColor);this.encre=g;this.dessiner()}
  niveau(n){this.son=Math.max(this.son,Math.min(1,n))}
  ecart(x,t){const s=Math.sin(x*9+t*3)+.6*Math.sin(x*19-t*4.4)+.25*Math.sin(x*37+t*7);return(this.libre?.75:Math.sin(Math.PI*x))*s/1.85}
  /** Hauteur de la surface à l'abscisse x (0 à 1), en pixels de la toile. */
  surface(x){return this.haut*this.h-this.doigt*34*this.d*Math.exp(-(((x-this.x)*9)**2))+this.houle*this.d*this.force*this.ecart(x,this.temps)}
  bulle(x,y,r){if(this.bulles.length<46)this.bulles.push({x,y,r:(r||2+Math.random()*7)*this.d,v:(.5+Math.random()*1.1)*this.d,p:Math.random()*7})}
  /** Un doigt dans l'eau : un rond, la surface se soulève et des gouttes sautent. */
  plouf(x,y,n=16){this.x=x/this.w;this.doigt=1.5;this.son=1;this.ronds.push({x,y,r:0,a:.7});if(!plein())return;
    const s=this.haut*this.h;for(let i=0;i<n;i++)this.gouttes.push({x:x+(Math.random()-.5)*60*this.d,y:s,vx:(Math.random()-.5)*5*this.d,vy:-(3+Math.random()*7)*this.d,r:(2+Math.random()*5)*this.d})}
  avancer(ms){const n=ms/16.67,d=this.d;this.temps+=ms/1000*(this.libre?.55:.8);this.haut=vers(this.haut,this.but,this.vitesse,n);
    const v=this.repos+this.son*17;this.houle=vers(this.houle,v,v>this.houle?.35:.1,n);this.son*=.86**n;this.doigt*=.94**n;
    if(this.vie&&plein()&&finesse>.5&&Math.random()<(.05+this.son*.35)*n)this.bulle(Math.random()*this.w,this.h);
    this.bulles=this.bulles.filter(b=>{b.y-=b.v*n*(1+b.r/d/9);b.x+=Math.sin(this.temps*3+b.p)*.5*d*n;return b.y>this.surface(b.x/this.w)+b.r});
    this.gouttes=this.gouttes.filter(g=>{g.vy+=.34*d*n;g.x+=g.vx*n;g.y+=g.vy*n;return g.vy<0||g.y<this.surface(borner(g.x/this.w))});
    this.ronds=this.ronds.filter(r=>{r.r+=5*d*n;r.a*=.955**n;return r.a>.02});this.dessiner()}
  dessiner(){const{c,w,h,d}=this;if(!w||!h||!this.encre)return;c.clearRect(0,0,w,h);if(this.haut>.995)return;c.fillStyle=this.encre;
    const pas=this.libre?110:48,ampleur=this.houle*d*this.force;
    for(let k=Math.min(this.couches,finesse<1?2:3)-1;k>=0;k--){const leve=k*9*d*this.force,t=this.temps*(1-k*.17)+k*2.1;c.globalAlpha=[1,.42,.2][k];c.beginPath();
      for(let i=0;i<=pas;i++){const x=i/pas,bosse=this.doigt*34*d*Math.exp(-(((x-this.x)*9)**2));
        c.lineTo(x*w,this.haut*h-leve-bosse+ampleur*(1+k*.35)*this.ecart(k%2?1-x:x,t))}
      c.lineTo(w,h);c.lineTo(0,h);c.closePath();c.fill()}
    c.globalAlpha=1;for(const g of this.gouttes){c.beginPath();c.arc(g.x,g.y,g.r,0,7);c.fill()}
    c.strokeStyle='#fff';c.fillStyle='#fff';c.lineWidth=1.5*d;
    for(const b of this.bulles){c.globalAlpha=.16;c.beginPath();c.arc(b.x,b.y,b.r,0,7);c.fill();c.globalAlpha=.5;c.stroke()}
    for(const r of this.ronds){c.globalAlpha=r.a;c.beginPath();c.arc(r.x,r.y,r.r,0,7);c.stroke();c.beginPath();c.arc(r.x,r.y,r.r*.6,0,7);c.stroke()}
    c.globalAlpha=1}
}
const regard=new IntersectionObserver(l=>l.forEach(e=>{e.target._suivi.visible=e.isIntersecting}),{rootMargin:'60px'});
const suivre=(el,o)=>{el._suivi=o;regard.observe(el);return o};
const eau=(s,o)=>{const t=$(s);return suivre(t,new Eau(t,o))};
/* La souris laisse des bulles, un clic fait une éclaboussure. */
const baigner=(zone,e)=>{
  if(souris)zone.addEventListener('pointermove',v=>{const r=e.toile.getBoundingClientRect(),f=Math.hypot(v.movementX,v.movementY);e.x=(v.clientX-r.left)/r.width;e.doigt=Math.min(1.1,e.doigt+f/130);
    if(plein()&&f>5&&Math.random()<.4)e.bulle((v.clientX-r.left)*e.d,(v.clientY-r.top)*e.d,2+Math.random()*4)},{passive:true});
  zone.addEventListener('pointerdown',v=>{const r=e.toile.getBoundingClientRect();if(!fixe())e.plouf((v.clientX-r.left)*e.d,(v.clientY-r.top)*e.d)})};

/* ---------- Le temps des scènes : il s'arrête hors de l'écran ou en pause ---------- */
const scenes=[];let micro=null;
class Scene{
  constructor(s,jouer){this.el=$(s);this.temps=0;this.attentes=[];this.visible=false;this.eaux=[];this.parle=false;this.voix=0;this.jouer=jouer;suivre(this.el,this);scenes.push(this)}
  dormir(ms){return new Promise(r=>this.attentes.push([this.temps+ms,r]))}
  async lancer(){if(this.lancee)return;this.lancee=true;for(;;)await this.jouer(this)}
  avancer(ms){this.temps+=ms;const n=ms/16.67,t=this.temps/1000;
    const cri=micro?micro():this.parle?.35+.65*Math.abs(Math.sin(t*9.7)*Math.cos(t*3.1+1)):0;this.voix=vers(this.voix,cri,.3,n);
    if(cri)this.eaux.forEach(e=>e.niveau(cri));
    if(this.onde)this.onde.style.setProperty('--voix',this.voix.toFixed(3));
    this.chaque?.(t,n);
    const dus=this.attentes.filter(a=>a[0]<=this.temps);if(dus.length){this.attentes=this.attentes.filter(a=>a[0]>this.temps);dus.forEach(a=>a[1]())}}
  /** Écrit une phrase mot à mot, comme la dictée : les derniers mots restent pâles tant qu'ils ne sont pas sûrs. */
  async dicter(p,phrase,rythme=1){p.textContent='';this.parle=true;const faits=[];
    for(const m of phrase.split(' ')){const i=document.createElement('i');i.textContent=m;i.className='pale';p.append(i,' ');faits.push(i);
      i.animate([{opacity:0,translate:'0 .5em',scale:1.25},{}],{duration:300,easing:doux});
      if(faits.length>2)faits[faits.length-3].className='';
      await this.dormir((110+m.length*38)*rythme)}
    this.parle=false;await this.dormir(260);faits.forEach(i=>i.className='')}
}
const presser=e=>e.animate([{scale:1},{scale:.86,offset:.35},{scale:1}],{duration:420,easing:saut});

/* ---------- Lettres ---------- */
/* Les écritures liées ou empilées restent en mots entiers : couper leurs lettres les casserait. */
const LIEES=/[\u0590-\u109f\u1780-\u17ff]/;
/* Japonais, chinois, thaï : pas d'espaces, on coupe aux mots pour que la ligne puisse se replier. */
const COLLEES=/[\u0e00-\u0eff\u1000-\u109f\u1780-\u17ff\u3040-\u30ff\u3400-\u9fff]/;
const morceaux=(m,langue)=>{if(!COLLEES.test(m))return[m];const r=[];
  for(const s of new Intl.Segmenter(langue,{granularity:'word'}).segment(m))s.isWordLike||!r.length?r.push(s.segment):r[r.length-1]+=s.segment;return r};
const decouper=(el,lettres)=>{const texte=el.textContent,langue=el.lang||html.lang;el.setAttribute('aria-label',texte);el.textContent='';const parts=[];
  texte.split(' ').forEach((m,k)=>{if(k)el.append(' ');for(const n of morceaux(m,langue)){const mot=document.createElement('span');mot.className='mot';mot.ariaHidden='true';el.append(mot);
    const bouts=lettres&&!LIEES.test(n)?[...new Intl.Segmenter(langue).segment(n)].map(s=>s.segment):[n];
    for(const b of bouts){const s=document.createElement('span');s.textContent=b;mot.append(s);parts.push(s)}}});return parts};

/* ---------- Accueil ---------- */
const haut=$('.haut'),piste=$('.piste'),mer=eau('.piste .haut>canvas',{depart:1,niveau:.12,force:1.7,libre:true,couches:3,vie:true});
const poserMer=()=>{mer.but=112/haut.offsetHeight;if(fixe()){mer.haut=mer.but;mer.dessiner()}};
const surMer=new ResizeObserver(poserMer);surMer.observe(haut);poserMer();mer.vitesse=.045;baigner(haut,mer);
const petite=eau('.panneau canvas',{niveau:.09,depart:.09});
const titre=decouper($('h1'),true);
const CONVERSATION=[['Je pars du travail, j’arrive vers 19 h.','Super, on mange chez Léa.'],['Parfait, j’apporte le dessert et les boissons.','Tu es génial !'],['On se retrouve devant la gare ?','Oui, à tout de suite.']];
let tour=0;
const scene1=new Scene('.haut .tel',async s=>{
  const fil=$('.fil'),dicte=$('.panneau .dicte'),bouton=$('.panneau b'),etat=$('.panneau .tete span');
  const pousser=(texte,moi)=>{const p=document.createElement('p');p.textContent=texte;if(moi)p.className='m';fil.append(p);
    const h=p.offsetHeight+8;$$('p',fil).forEach(x=>x!==p&&x.animate([{translate:`0 ${h}px`},{}],{duration:460,easing:doux}));
    while(fil.children.length>5)fil.firstChild.remove();return p};
  const mode=parle=>{bouton.classList.toggle('parle',parle);etat.textContent=parle?'Je t’écoute':'Prêt'};
  if(!s.debut){s.debut=true;dicte.textContent='';mode(false);petite.but=petite.haut=1;$$('p',fil).slice(1).forEach(p=>p.remove());await s.dormir(plein()?1500:700)}
  const[dit,reponse]=CONVERSATION[tour++%3];
  presser(bouton);await s.dormir(150);mode(true);petite.vitesse=.11;petite.but=.09;await s.dormir(480);
  await s.dicter(dicte,dit);await s.dormir(380);
  presser(bouton);await s.dormir(140);
  const de=dicte.offsetTop+dicte.offsetParent.offsetTop;dicte.textContent='';mode(false);petite.vitesse=.07;petite.but=1;
  const p=pousser(dit,true);
  p.animate([{translate:`-20px ${de-p.offsetTop}px`,scale:1.12,opacity:.6},{}],{duration:680,easing:doux});
  await s.dormir(850);
  const points=pousser('',false);points.className='points';points.append(...[1,2,3].map(()=>document.createElement('i')));
  points.animate([{scale:.4,opacity:0},{}],{duration:340,easing:saut});await s.dormir(1050);
  points.className='';points.textContent=reponse;points.animate([{scale:.85},{}],{duration:360,easing:saut});await s.dormir(1200);
});
scene1.eaux=[petite,mer];scene1.onde=haut;
let px=0,py=0,ax=0,ay=0,zoom=0;
if(souris)haut.addEventListener('pointermove',e=>{const r=haut.getBoundingClientRect();px=(e.clientX-r.left)/r.width-.5;py=(e.clientY-r.top)/r.height-.5},{passive:true});
const texteHaut=$('.accroche'),barres=$('.barres'),tel=$('.haut .tel');
scene1.chaque=(t,n)=>{
  titre.forEach((l,i)=>{const v=scene1.voix*(.5+.5*Math.sin(t*11+i*1.3));l.style.transform=`translateY(${(plein()?Math.sin(t*1.7+i*.42)*2.4:0).toFixed(2)}px) scaleY(${(1+v*.3).toFixed(3)})`});
  if(!plein()){tel.style.transform=texteHaut.style.transform=texteHaut.style.opacity=barres.style.opacity='';return}
  ax=vers(ax,px,.07,n);ay=vers(ay,py,.07,n);
  /* On plonge dans le téléphone : il se redresse, glisse au centre et grossit jusqu'à ce que son eau remplisse l'écran. */
  const z=entre(zoom,.08,1),k=1-z,tr=zoom>.001;
  const cx=tr?haut.offsetWidth/2-(tel.offsetParent.offsetLeft+tel.offsetLeft+tel.offsetWidth/2):0;
  const cy=tr?haut.offsetHeight/2-(tel.offsetParent.offsetTop+tel.offsetTop+tel.offsetHeight*.76):0;
  tel.style.transform=`translate3d(${(cx*z).toFixed(1)}px,${(cy*z+Math.sin(t*1.2)*11*k).toFixed(1)}px,0) perspective(1000px) rotateY(${((-15+ax*34)*k).toFixed(2)}deg) rotateX(${((5-ay*22)*k).toFixed(2)}deg) rotateZ(${((3+Math.sin(t*.8)*1.6)*k).toFixed(2)}deg) scale(${(1+z*z*5.2).toFixed(3)})`;
  tel.style.opacity=1-entre(zoom,.86,1);
  const f=entre(zoom,0,.45);texteHaut.style.transform=`translate3d(${ax*-26}px,${(-160*f+ay*-16).toFixed(1)}px,0)`;texteHaut.style.opacity=1-f;
  barres.style.opacity=1-entre(zoom,.1,.5);barres.style.transform=`translate3d(${ax*-60}px,${ay*-40}px,0)`;
};
haut.addEventListener('focusin',()=>{if(zoom>.1)scrollTo({top:0})});

/* ---------- Le ruban : la même phrase dans trente langues flotte sur la houle, poussée par le défilement ---------- */
const rangs=$$('.ruban div').map((el,i)=>({el,i,sens:i%2?-1:1,x:0,large:0,lettres:$$('span',el).flatMap(s=>decouper(s,true)).map(l=>({l,x:0}))}));
const surRuban=new ResizeObserver(()=>rangs.forEach(r=>{r.large=r.el.scrollWidth/2;r.lettres.forEach(o=>o.x=o.l.offsetLeft+o.l.offsetWidth/2)}));surRuban.observe($('.ruban'));const ruban=suivre($('.ruban'),{visible:false});rangs.forEach(r=>surRuban.observe(r.el));

/* ---------- Windows : maintenir, parler, relâcher ---------- */
const pc=$('.pc');
if(pc){
  const vague=eau('.flotte canvas',{niveau:.13,depart:.13});let n=0;
  const TEXTES=['Salut Julien, la réunion de demain est déplacée à quinze heures.','Le client a demandé une page de plus.','Tu peux me renvoyer le document ce soir ?'];
  const s2=new Scene('.pc',async s=>{
    const ecrit=$('.ecrit'),flotte=$('.flotte'),dicte=$('.dicte',flotte),heure=$('.heure',flotte),touches=$$('.pc kbd');
    if(n%3===0){ecrit.animate([{},{opacity:0}],{duration:300});await s.dormir(280);ecrit.textContent='';dicte.textContent='';flotte.classList.add('parti');await s.dormir(450)}
    for(const k of touches){k.classList.add('tenue');await s.dormir(130)}
    dicte.textContent='';heure.textContent='0:00';vague.haut=1;vague.but=.13;vague.vitesse=.12;flotte.classList.remove('parti');await s.dormir(480);
    const debut=s.temps;s.chaque=()=>{heure.textContent='0:0'+Math.min(9,Math.floor((s.temps-debut)/1000))};
    await s.dicter(dicte,TEXTES[n%3]);await s.dormir(350);s.chaque=null;
    touches.forEach(k=>k.classList.remove('tenue'));flotte.classList.add('parti');
    for(const m of TEXTES[n%3].split(' ')){const i=document.createElement('i');i.textContent=m+' ';ecrit.append(i);
      i.animate([{backgroundSize:'100% 100%'},{backgroundSize:'0% 100%'}],{duration:900,easing:'ease-out'});await s.dormir(28)}
    n++;await s.dormir(n%3?1100:2600)});
  s2.eaux=[vague];
}

/* ---------- Les trois tuiles ---------- */
new Scene('.t1',async s=>{const m=$$('.t1 i');m.forEach(i=>{i.textContent=i.dataset.brut;i.style.opacity=0});await s.dormir(200);
  for(const i of m){i.style.opacity=.62;i.animate([{opacity:0,translate:'0 .6em',scale:1.3},{}],{duration:280,easing:doux});await s.dormir(170)}
  await s.dormir(500);
  for(const i of m){i.style.opacity=1;if(i.textContent!==i.dataset.net){i.textContent=i.dataset.net;i.animate([{scale:1.45,translate:'0 -8px',color:'var(--accent)'},{}],{duration:560,easing:saut})}await s.dormir(70)}
  await s.dormir(2400)});
new Scene('.t2',async s=>{const m=$('.t2 mark'),d=$('.t2 .doigt');m.textContent='garde';m.className='';await s.dormir(700);
  d.style.left=m.offsetLeft+m.offsetWidth/2+'px';d.style.top=m.offsetTop+m.offsetHeight/2+'px';
  d.animate([{opacity:0,scale:2.6,translate:'50px 60px'},{opacity:.55,scale:1,translate:'0 0',offset:.45},{opacity:.55,scale:.75,offset:.6},{opacity:0,scale:2.2}],{duration:950,easing:'ease-out'});await s.dormir(480);
  m.className='choisi';presser(m);await s.dormir(400);m.textContent='';m.className='choisi ecoute';for(let i=0;i<4;i++)m.append(document.createElement('b'));await s.dormir(1200);
  m.className='choisi';m.textContent='gare';m.animate([{scale:.6,rotate:'-6deg'},{}],{duration:480,easing:saut});await s.dormir(2300)});
new Scene('.t3',async s=>{const b=$$('.t3 i');b.forEach(i=>{i.className='';i.style.scale='1 .12'});await s.dormir(200);
  for(const i of b){i.style.scale='1 1';i.animate([{scale:'1 .12'},{scale:'1 1.35',offset:.5},{scale:'1 1'}],{duration:440,easing:doux});await s.dormir(42)}
  await s.dormir(400);
  for(const i of b){i.className='lui';i.animate([{translate:'0 0'},{translate:'0 -16px',offset:.4},{translate:'0 0'}],{duration:480,easing:doux});await s.dormir(38)}
  await s.dormir(1700)});
/* Chaque tuile s'incline sous la souris, avec un reflet. */
if(souris)$$('.trois .dans>div').forEach(e=>{
  e.addEventListener('pointermove',v=>{if(!plein())return;const r=e.getBoundingClientRect(),x=(v.clientX-r.left)/r.width,y=(v.clientY-r.top)/r.height;
    e.style.setProperty('--ry',`${(x-.5)*22}deg`);e.style.setProperty('--rx',`${(.5-y)*18}deg`);e.style.setProperty('--lx',`${x*100}%`);e.style.setProperty('--ly',`${y*100}%`)});
  e.addEventListener('pointerleave',()=>['--ry','--rx'].forEach(k=>e.style.setProperty(k,'0deg')))});

/* ---------- Duo : la couleur de celui qui parle gagne du terrain, et l'invité change de langue ---------- */
const duo=eau('.face canvas',{niveau:.5,depart:.5,couches:1}),telDuo=$('.duo .tel'),noms=$$('.langues li');
const CODES=Object.keys(DUO);let rang=Math.max(0,CODES.indexOf($('.moitie').lang)),voulu=null;
const s4=new Scene('.duo .tel',async s=>{
  const[lui,moi]=$$('.moitie'),q=(m,k)=>$(k,m),code=voulu||CODES[rang++%CODES.length],D=DUO[code];if(voulu){rang=CODES.indexOf(voulu)+1;voulu=null}
  lui.lang=code;q(lui,'small').textContent=D[0];q(lui,'.parler').lastChild.textContent=D[1];q(lui,'small').animate([{translate:'0 1em',opacity:0},{}],{duration:400,easing:doux});
  noms.forEach(li=>li.classList.toggle('la',li.lang===code));
  const jouer=async(qui,autre,niveau,a,b)=>{for(const m of[lui,moi])q(m,'p').textContent='';
    presser(q(qui,'.parler'));qui.classList.add('actif');duo.but=niveau;duo.vitesse=.07;await s.dormir(320);
    await s.dicter(q(qui,'p'),a,.8);qui.classList.remove('actif');await s.dormir(260);
    autre.classList.add('dit');await s.dicter(q(autre,'p'),b,.6);autre.classList.remove('dit');duo.but=.5;await s.dormir(1000)};
  await jouer(moi,lui,.34,moi.dataset.a,D[2]);if(voulu)return;await jouer(lui,moi,.66,D[3],moi.dataset.b)});
s4.eaux=[duo];
noms.forEach(li=>li.onclick=()=>{voulu=li.lang;noms.forEach(x=>x.classList.toggle('la',x===li))});

/* ---------- Bords ondulés ---------- */
const bords=$$('.bord').map(t=>{const e=suivre(t,new Eau(t,{niveau:.58,depart:.58,force:1.5,libre:true,couches:3}));e.repos=12;return e});
/* La souris soulève la vague qu'elle traverse. */
if(souris)addEventListener('pointermove',v=>bords.forEach(e=>{if(!e.visible)return;const r=e.toile.getBoundingClientRect();if(v.clientY<r.top-30||v.clientY>r.bottom+30)return;
  e.x=(v.clientX-r.left)/r.width;e.doigt=Math.min(1,e.doigt+Math.hypot(v.movementX,v.movementY)/110)}),{passive:true});

/* ---------- Couleurs : l'eau monte avec la page, les pastilles flottent, la teinte choisie monte comme une marée ---------- */
const bande=$('.couleurs'),teinte=eau('.couleurs>canvas',{niveau:.08,depart:1,force:1.6,libre:true,couches:3,vie:true});teinte.vitesse=.09;teinte.repos=5;baigner(bande,teinte);
const B=$$('.bacs button');
B.forEach((b,i)=>b.onclick=()=>{const t=T[i],o=T[t[5]];
  const poser=()=>{['--h','--j1','--j2','--n1','--n2'].forEach((n,k)=>html.style.setProperty(n,t[k]));
    ['--J1','--J2','--N1','--N2'].forEach((n,k)=>html.style.setProperty(n,o[k+1]));
    B.forEach(x=>x.setAttribute('aria-pressed',x===b));eaux.forEach(e=>{e.teindre();e.son=1})};
  if(!plein()||!document.startViewTransition)return poser();
  const r=$('i',b).getBoundingClientRect(),x=r.left+r.width/2,W=innerWidth,H=innerHeight,creux=70,pose=[];
  /* Une vague qui monte du bas, en avance sous le doigt. */
  for(let k=0;k<=30;k++){const p=k/30,m=lisse(p),pts=[];
    for(let j=0;j<=48;j++){const X=j/48,v=Math.sin(X*8+p*9)+.5*Math.sin(X*17-p*13),bosse=Math.sin(Math.PI*p)*H*.3*Math.exp(-(((X*W-x)/W*4)**2));
      pts.push(`${(X*W).toFixed(0)}px ${(H+creux*2-m*(H+creux*5)-bosse+v*creux*.6).toFixed(0)}px`)}
    pose.push(`polygon(${pts.join()},${W}px ${H+400}px,0px ${H+400}px)`)}
  document.startViewTransition(poser).ready.then(()=>html.animate({clipPath:pose},{duration:1250,easing:'linear',pseudoElement:'::view-transition-new(root)'})).catch(()=>{})});
matchMedia('(prefers-color-scheme:dark)').addEventListener('change',()=>eaux.forEach(e=>e.teindre()));

/* ---------- Confidentialité : la voix rebondit sur les bords du téléphone sans jamais sortir ---------- */
const coffre=$('.coffre'),boite=$('.coffre canvas');
{const c=boite.getContext('2d'),LETTRES='abcdeéghilmnoprstuv',grains=[];
  const s=new Scene('.coffre',()=>new Promise(()=>{}));
  s.chaque=(t,n)=>{const d=Math.min(devicePixelRatio||1,2),W=boite.clientWidth,H=boite.clientHeight;if(boite.width!==Math.round(W*d)){boite.width=Math.round(W*d);boite.height=Math.round(H*d)}
    const st=getComputedStyle(boite);c.setTransform(d,0,0,d,0,0);c.clearRect(0,0,W,H);c.textAlign='center';c.textBaseline='middle';
    if(grains.length<54&&Math.random()<.5){const a=Math.random()*6.283,v=1.1+Math.random()*1.7;grains.push({x:W/2,y:H/2,vx:Math.cos(a)*v,vy:Math.sin(a)*v,l:LETTRES[Math.floor(Math.random()*LETTRES.length)],e:0,r:0,c:Math.random()<.5,choc:0})}
    for(const g of grains){g.e+=n;g.x+=g.vx*n;g.y+=g.vy*n;g.choc*=.92**n;const m=13;
      if(g.x<m&&g.vx<0||g.x>W-m&&g.vx>0){g.vx*=-1;g.choc=1}if(g.y<m&&g.vy<0||g.y>H-m&&g.vy>0){g.vy*=-1;g.choc=1}
      /* Le son sort en point, puis devient lettre au premier choc. */
      if(g.choc>.98)g.r=1;c.fillStyle=g.c?st.color:st.borderTopColor;c.globalAlpha=borner(g.e/20);
      if(g.r){c.font=`600 ${19+g.choc*12}px Rubik,system-ui,sans-serif`;c.fillText(g.l,g.x,g.y)}else{c.beginPath();c.arc(g.x,g.y,4,0,7);c.fill()}}
    c.globalAlpha=1};
}

/* Les titres des parties flottent, et le défilement les agite. */
const titres=$$('main h2:not(.h3)').map(el=>suivre(el,{el,lettres:decouper(el,true),visible:false}));

/* ---------- Une seule horloge ---------- */
let avant=0,tourne=false,lenteur=16,mesures=0,vieux=scrollY,elan=0;
const image=t=>{if(fixe()){tourne=false;return}const ms=Math.min(50,t-avant||16),n=ms/16.67,H=innerHeight;avant=t;
  /* L'appareil peine : l'eau est dessinée moins finement, mais tout continue de bouger. */
  lenteur+=(ms-lenteur)*.05;if(++mesures>50&&lenteur>25&&finesse>.4){finesse*=.6;mesures=0;eaux.forEach(e=>e.mesurer())}
  const pas=scrollY-vieux;vieux=scrollY;elan=vers(elan,borner(pas,-90,90),.16,n);
  const course=piste.offsetHeight-haut.offsetHeight;zoom=plein()&&course>40?vers(zoom,borner(scrollY/course),.2,n):0;
  /* Le défilement remue l'eau. */
  if(Math.abs(pas)>2)eaux.forEach(e=>e.visible&&e.niveau(Math.min(.8,Math.abs(pas)/70)));
  const b=bande.getBoundingClientRect();teinte.but=borner(1.05-(H-b.top)/(H*.62),.08,1);
  if(b.top<H&&b.bottom>0)B.forEach((x,i)=>{const y=(i+.5)/B.length,v=Math.sin(teinte.temps*3+i*.9)*(plein()?8:3)+teinte.houle*.5*Math.sin(teinte.temps*5+i);x.style.transform=`translateY(${v.toFixed(1)}px) rotate(${(Math.cos(teinte.temps*3+i*.9)*(plein()?5:0)).toFixed(1)}deg)`});
  const calmer=plein()?1:.35;
  rangs.forEach(r=>{if(!r.large)return;r.x=(r.x+(.9*calmer+(plein()?Math.abs(elan)*.55:0))*n*r.sens*(elan<-1?-1:1))%r.large;const x=r.x>0?r.x-r.large:r.x;r.el.style.transform=`translate3d(${x.toFixed(1)}px,0,0) skewX(${plein()?(-elan*.28).toFixed(2):0}deg)`;
    if(!ruban.visible)return;const W=innerWidth,A=plein()?W*.012+8+Math.min(26,Math.abs(elan)*.7):4;
    for(const o of r.lettres){const X=x+o.x;if(X<-140||X>W+140)continue;const f=X/W*7-t/620+r.i*.5;o.l.style.transform=`translateY(${(Math.sin(f)*A).toFixed(1)}px) rotate(${(Math.cos(f)*A*400/W).toFixed(1)}deg)`}});
  titres.forEach(h=>h.visible&&h.lettres.forEach((l,i)=>l.style.transform=plein()?`translateY(${(Math.sin(t/330-i*.45)*(1.3+Math.min(13,Math.abs(elan)*.4))).toFixed(1)}px)`:''));
  if(pc){const r=pc.parentNode.getBoundingClientRect(),p=plein()?1-entre(1-(r.top-H*.12)/(H*.8),0,1):0;
    pc.style.setProperty('--p',p.toFixed(3));pc.style.transform=p>.002?`perspective(1200px) translateY(${p*110}px) rotateX(${p*46}deg) rotateZ(${p*-9}deg) scale(${1-p*.22})`:''}
  {const r=telDuo.parentNode.getBoundingClientRect(),p=plein()?1-entre(1-(r.top+r.height/2-H*.5)/(H*.85),0,1):0;telDuo.style.transform=p>.002?`perspective(1200px) rotateX(${p*38}deg) rotateZ(${p*180}deg) scale(${1-p*.3})`:''}
  {const r=coffre.getBoundingClientRect(),p=plein()?borner((r.top+r.height/2-H/2)/H,-1,1):0;coffre.style.transform=plein()?`perspective(900px) rotateY(${(Math.sin(t/1400)*13).toFixed(2)}deg) translateY(${(p*60).toFixed(1)}px)`:''}
  scenes.forEach(s=>s.visible&&s.avancer(ms));eaux.forEach(e=>e.visible&&e.avancer(ms));requestAnimationFrame(image)};
const demarrer=()=>{if(fixe()||tourne)return;tourne=true;avant=performance.now();scenes.forEach(s=>s.lancer());requestAnimationFrame(image)};

/* ---------- Entrées ---------- */
if(plein()){
  const w=barres.getBoundingClientRect();
  barres.animate([{translate:`${innerWidth/2-w.left-w.width/2}px 0`,scale:1.5,filter:'brightness(0)',opacity:.9},{translate:`${innerWidth/2-w.left-w.width/2}px 0`,scale:1.15,filter:'brightness(0)',opacity:.9,offset:.35},{}],{duration:1500,easing:'cubic-bezier(.6,0,.1,1)'});
  $$('i',barres).forEach((e,i)=>e.animate([{height:'8%'},{height:'70%'},{height:'20%'},{height:'95%'},{height:'35%'},{}],{duration:1500,delay:i*40,fill:'backwards'}));
  titre.forEach((l,i)=>l.animate([{opacity:0,translate:'0 1.1em',rotate:'14deg',scale:.6},{}],{duration:900,delay:650+i*38,easing:saut,fill:'backwards'}));
  tel.animate([{opacity:0,translate:'0 70vh',rotate:'-24deg'},{}],{duration:1500,delay:450,easing:doux,fill:'backwards'});
  $$('.accroche>:not(h1)').forEach((e,i)=>e.animate([{opacity:0,translate:'0 40px'},{}],{duration:900,delay:1050+i*110,easing:doux,fill:'backwards'}));
  setTimeout(()=>{mer.son=1;mer.plouf(mer.w*.7,mer.h*.5,30)},700);
}
const entrees=new IntersectionObserver(l=>l.forEach(e=>{if(!e.isIntersecting)return;entrees.unobserve(e.target);if(!plein()||scrollY<8)return;
  const x=e.target;if(x._mots)x._mots.forEach((m,i)=>m.animate([{opacity:0,translate:'0 1.3em'},{opacity:1,translate:'0 -.42em',offset:.45},{translate:'0 .16em',offset:.75},{}],{duration:1050,delay:i*32,easing:'ease-in-out',fill:'backwards'}));
  else x.animate([{opacity:0,translate:'0 70px',scale:.94},{}],{duration:950,delay:(x.dataset.rang||0)*110,easing:doux,fill:'backwards'})}),{threshold:.05});
titres.forEach(h=>{h.el._mots=h.lettres;entrees.observe(h.el)});
$$('main .lead,.trois .dans>div,.langues,.prive p,dl>div,main .magasins').forEach(e=>entrees.observe(e));
$$('.trois .dans>div').forEach((e,i)=>e.dataset.rang=i);

/* ---------- Ta voix : le micro ne sert qu'à mesurer un volume, ici même ---------- */
const V=$('#voix');
if(navigator.mediaDevices?.getUserMedia){V.hidden=false;let flux=null,ctx=null;
  const couper=()=>{flux?.getTracks().forEach(p=>p.stop());ctx?.close();flux=ctx=micro=null;V.setAttribute('aria-pressed','false')};
  V.onclick=async()=>{if(flux)return couper();
    try{flux=await navigator.mediaDevices.getUserMedia({audio:true})}catch{V.animate([{translate:'0'},{translate:'-7px'},{translate:'7px'},{translate:'0'}],{duration:260,iterations:2});return}
    ctx=new AudioContext();const a=ctx.createAnalyser(),d=new Float32Array(a.fftSize=1024);ctx.createMediaStreamSource(flux).connect(a);
    micro=()=>{a.getFloatTimeDomainData(d);let s=0;for(const x of d)s+=x*x;return borner(Math.sqrt(s/d.length)*7-.04)};
    V.setAttribute('aria-pressed','true');if(fixe())regler('plein')};
  document.addEventListener('visibilitychange',()=>{if(document.hidden&&flux)couper()})}

/* ---------- Langue et mouvement ---------- */
const L=$('#langue');
L.onchange=()=>{garder('langue',L.value);location.href='../'+L.value+'/'};
$$('.toutes a').forEach(a=>a.onclick=()=>garder('langue',a.hreflang));
addEventListener('pageshow',()=>{L.value=html.lang});
const P=$('#pause'),montrer=()=>{html.classList.remove('plein','leger','arret');html.classList.add(niveau);const mot=plein()?P.dataset.arreter:P.dataset.lancer;P.setAttribute('aria-label',mot);P.title=mot;$('span',P).textContent=plein()?'':mot};
const regler=n=>{niveau=n;garder('mouvement',n);montrer();demarrer()};
P.hidden=false;montrer();P.onclick=()=>regler(plein()?'arret':'plein');
demarrer();
}
