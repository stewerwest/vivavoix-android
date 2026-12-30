{const T=[[25, "#ff9a6b", "#ff6f7d", "#ae3541", "#7a295e", 4], [75, "#ffd65c", "#ffa94a", "#856000", "#8f4308", 4], [155, "#a5df77", "#4fc894", "#3c7431", "#0f6153", 4], [200, "#6fe3cf", "#3fbbdc", "#0f7272", "#17527f", 0], [255, "#8cc4ff", "#7f9dff", "#2563b8", "#3b3f9f", 0], [300, "#c3a6ff", "#ff9fc4", "#6742b8", "#93316f", 2], [350, "#ffa6cf", "#e592f2", "#a82f6d", "#6b2f91", 4], [260, "#cfd8e3", "#a9b8ca", "#4b5a6d", "#343f50", 0]],R=document.documentElement.style;
const L=document.getElementById('langue');
const garder=c=>{try{localStorage.setItem('langue',c)}catch{}};
L.onchange=()=>{garder(L.value);location.href='../'+L.value+'/'};
document.querySelectorAll('.toutes a').forEach(a=>a.onclick=()=>garder(a.hreflang));
addEventListener('pageshow',()=>{L.value=document.documentElement.lang});
const B=[...document.querySelectorAll('.bacs button')];
B.forEach((b,i)=>b.onclick=()=>{const t=T[i],o=T[t[5]];
['--h','--j1','--j2','--n1','--n2'].forEach((n,k)=>R.setProperty(n,t[k]));
['--J1','--J2','--N1','--N2'].forEach((n,k)=>R.setProperty(n,o[k+1]));
B.forEach(x=>x.setAttribute('aria-pressed',x===b))})}
