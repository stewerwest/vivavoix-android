#!/usr/bin/env python3
"""Construit le site de Vivavoix : une page par langue, à la racine de cette branche.

    python outils/construire.py

Textes : outils/textes/*.txt (une langue = « == code|Nom », puis 29 lignes, dans l'ordre de CLES).
Windows, bouton pause et voix : outils/textes/windows.csv et mouvement.csv.
Liens des magasins : outils/liens.json. Vide = « Bientôt » ; rempli = vrai bouton.
"""
import json, re
from hashlib import sha256
from html import escape as e
from pathlib import Path

ICI = Path(__file__).resolve().parent
SITE = ICI.parent
URL = "https://stewerwest.github.io/vivavoix-android/"
DEPOT = "https://github.com/stewerwest/vivavoix-android"
CLES = ("titre h1 intro bientot etat francais dictee_t dictee corriger_t corriger duo_t duo exemple vocal_t vocal "
        "couleurs_t couleurs prive_t prive duo_langues infos android code confidentialite aide probleme "
        "page traduite langue").split()
DROITE = {"ar", "he", "fa", "ur", "ug"}
# Les langues de l'invité dans Duo (Duo.java) et le mot de son bouton (Mots.java).
PARLER = {"en": "Speak", "bg": "Говори", "cs": "Mluvit", "da": "Tal", "de": "Sprechen", "el": "Μιλήστε", "es": "Hablar",
          "et": "Räägi", "fi": "Puhu", "hr": "Govori", "hu": "Beszéd", "it": "Parla", "lt": "Kalbėti", "lv": "Runāt",
          "nl": "Spreken", "pl": "Mów", "pt": "Falar", "ro": "Vorbește", "ru": "Говорить", "sk": "Hovoriť",
          "sl": "Govori", "sv": "Prata", "uk": "Говорити"}
# Themes.java : nom, teinte, eau de jour, eau de nuit, rang de l'autre couleur dans Duo.
THEMES = [("Corail", 25, "#ff9a6b", "#ff6f7d", "#ae3541", "#7a295e", 4), ("Soleil", 75, "#ffd65c", "#ffa94a", "#856000", "#8f4308", 4),
          ("Algue", 155, "#a5df77", "#4fc894", "#3c7431", "#0f6153", 4), ("Lagon", 200, "#6fe3cf", "#3fbbdc", "#0f7272", "#17527f", 0),
          ("Océan", 255, "#8cc4ff", "#7f9dff", "#2563b8", "#3b3f9f", 0), ("Crépuscule", 300, "#c3a6ff", "#ff9fc4", "#6742b8", "#93316f", 2),
          ("Bruyère", 350, "#ffa6cf", "#e592f2", "#a82f6d", "#6b2f91", 4), ("Galet", 260, "#cfd8e3", "#a9b8ca", "#4b5a6d", "#343f50", 0)]
# Dans Duo, ce que l'invité répond.
REPONSES = {"en": "Of course, follow me.", "bg": "Разбира се, последвайте ме.", "cs": "Jistě, pojďte za mnou.", "da": "Selvfølgelig, følg med mig.",
            "de": "Natürlich, folgen Sie mir.", "el": "Βεβαίως, ακολουθήστε με.", "es": "Por supuesto, síganme.", "et": "Muidugi, tulge minuga.",
            "fi": "Totta kai, seuratkaa minua.", "hr": "Naravno, pođite za mnom.", "hu": "Természetesen, kövessenek.", "it": "Certo, seguitemi.",
            "lt": "Žinoma, eikite paskui mane.", "lv": "Protams, nāciet man līdzi.", "nl": "Natuurlijk, volgt u mij.", "pl": "Oczywiście, proszę za mną.",
            "pt": "Claro, sigam-me.", "ro": "Desigur, urmați-mă.", "ru": "Конечно, пройдёмте за мной.", "sk": "Samozrejme, poďte za mnou.",
            "sl": "Seveda, sledite mi.", "sv": "Självklart, följ med mig.", "uk": "Звичайно, ходімо за мною."}
RUBAN = "fr en es ar de ja pt ru hi it ko pl tr zh-Hans uk nl el he vi sv ro th cs bn fi id hu da ta ca".split()
UNICODES = {
    "latin": "U+20-7E,U+A0-FF,U+131,U+152-153,U+2BC,U+2C6,U+2DA,U+2DC,U+300-301,U+303-304,U+308,U+2013-2014,U+2018-201A,U+201C-201E,U+2022,U+2026,U+2039-203A,U+20AC,U+2212",
    "latin-ext": "U+100-130,U+132-151,U+154-161,U+164-17F,U+192,U+1FC-1FF,U+218-21B,U+237,U+2C7,U+2DD,U+1E80-1E85,U+1E9E,U+1EF2-1EF3",
    "cyrillic": "U+400-45F,U+490-491,U+2116", "cyrillic-ext": "U+492-49D,U+4A0-4A5,U+4AE-4AF,U+4D8-4D9",
    "arabic": "U+60C,U+61B,U+61F,U+621-63A,U+640-656,U+660-671,U+67E,U+686,U+698,U+6A9,U+6AF,U+6CC,U+6F0-6F9",
    "hebrew": "U+5B0-5BC,U+5BE,U+5C1-5C2,U+5D0-5EA"}
TRACES = {"micro": "M9,5a3,3 0,0 1,6 0v7a3,3 0,0 1,-6 0z M5,11v1a7,7 0,0 0,14 0v-1 M12,19V22", "valider": "M5,12.5L10,17.5L19,7",
          "effacer": "M8,5H20Q22,5 22,7V17Q22,19 20,19H8L2,12Z M11,9L17,15 M17,9L11,15", "entree": "M21,5V14H3 M8,9L3,14L8,19",
          "fermer": "M6,6L18,18 M18,6L6,18"}
FENETRES = '<svg class="w" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 3h8.4v8.4H3zM12.6 3H21v8.4h-8.4zM3 12.6h8.4V21H3zM12.6 12.6H21V21h-8.4z"/></svg>'
ICONE = ('<svg viewBox="3 3 66 66" aria-hidden="true"><path fill="#FF7354" d="M21,3H51Q69,3 69,21V51Q69,69 51,69H21Q3,69 3,51V21Q3,3 21,3Z"/>'
         '<path fill="none" stroke="#2B0A04" stroke-linecap="round" stroke-width="5.6" d="M18,32V40"/>'
         + "".join(f'<path fill="none" stroke="#2B0A04" stroke-linecap="round" stroke-width="5.6" d="{d}"/>' for d in ("M27,23V49", "M36,16V56", "M45,26V46", "M54,32V40")) + "</svg>")


# Change avec le style ou le script : le navigateur ne garde pas une ancienne version.
VERSION = sha256((ICI / "site.css").read_bytes() + (ICI / "site.js").read_bytes()).hexdigest()[:8]


def trace(nom):
    return f'<svg class="t" viewBox="0 0 24 24" aria-hidden="true"><path d="{TRACES[nom]}"/></svg>'


def lire():
    langues = {}
    for fichier in sorted((ICI / "textes").glob("*.txt")):
        for bloc in re.split(r"^== ", fichier.read_text("utf-8"), flags=re.M)[1:]:
            tete, *lignes = bloc.strip("\n").split("\n")
            code, nom = tete.split("|")
            assert len(lignes) == len(CLES) and all(l.strip() for l in lignes), f"{code} : {len(lignes)} lignes"
            assert code not in langues, code
            langues[code] = dict(zip(CLES, lignes), nom=nom)
    for ligne in (ICI / "textes" / "windows.csv").read_text("utf-8").splitlines():
        code, windows, arreter = ligne.split("|")
        langues[code] |= {"windows": windows, "arreter": arreter}
    for ligne in (ICI / "textes" / "mouvement.csv").read_text("utf-8").splitlines():
        code, lancer, voix = ligne.split("|")
        langues[code] |= {"lancer": lancer, "voix": voix}
    assert all("windows" in t and "voix" in t for t in langues.values())
    return langues


def liste(langues, prefixe, ici=None):
    return '<ul class="toutes">' + "".join(
        f'<li><a href="{prefixe}{c}/" lang="{c}" hreflang="{c}"{" aria-current=page" if c == ici else ""}>{t["nom"]}</a></li>'
        for c, t in langues.items()) + "</ul>"


def tete(titre, desc, code, prefixe, langues, adresse):
    return f"""<!DOCTYPE html>
<html lang="{code}"{' dir="rtl"' if code in DROITE else ''}>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>{e(titre)}</title>
<meta name="description" content="{e(desc)}">
<link rel="canonical" href="{adresse}">
<link rel="alternate" hreflang="x-default" href="{URL}">
{"".join(f'<link rel="alternate" hreflang="{c}" href="{URL}{c}/">' for c in langues)}
<meta property="og:type" content="website"><meta property="og:site_name" content="Vivavoix">
<meta property="og:title" content="{e(titre)}"><meta property="og:description" content="{e(desc)}">
<meta property="og:url" content="{adresse}"><meta property="og:image" content="{URL}partage.png">
<meta property="og:image:width" content="1200"><meta property="og:image:height" content="630">
<meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="{prefixe}icone.svg" type="image/svg+xml"><link rel="apple-touch-icon" href="{prefixe}icone.png">
<link rel="stylesheet" href="{prefixe}site.css?{VERSION}">
"""


def page(code, langues, liens):
    brut = langues[code]
    t = {k: e(v) for k, v in brut.items()}
    autre = code if code in PARLER else "en"
    doc = 'hreflang="fr"'
    boutons = "".join(
        f'<a href="{e(liens[cle])}">{FENETRES if cle == "microsoft_store" else ""}{nom}</a>' if liens[cle] else f'<span>{nom} <small>{t["bientot"]}</small></span>'
        for cle, nom in (("microsoft_store", "Microsoft Store"), ("google_play", "Google Play"), ("app_store", "App Store"))
        if liens[cle] or cle != "microsoft_store")
    brutes = "tu peux venir demain oui vers midi".split()
    ponctue = " ".join(f'<i data-brut="{x}" data-net="{y}">{y}</i>' for x, y in zip(brutes, ("Tu", "peux", "venir", "demain ?", "Oui,", "vers", "midi.")))
    onde = "".join(f'<i{" class=lui" if n > 13 else ""} style="height:{h}px"></i>' for n, h in enumerate((10, 22, 38, 54, 30, 46, 62, 40, 24, 48, 58, 34, 18, 10, 12, 28, 50, 36, 60, 44, 26, 52, 64, 38, 20, 42, 24, 10)))
    bacs = "".join(
        f'<button type="button" lang="fr" aria-pressed="{"true" if i == 0 else "false"}" style="--a:{x[2]};--b:{x[3]};--c:{x[4]};--d:{x[5]}"><i></i>{x[0]}</button>'
        for i, x in enumerate(THEMES))
    options = "".join(f'<option value="{c}"{" selected" if c == code else ""}>{x["nom"]}</option>' for c, x in langues.items())
    duo = " ".join(f'<li lang="{c}">{langues[c]["nom"]}</li>' for c in langues if c in PARLER)
    etat = "" if any(liens.values()) else f'<p class="etat">{t["etat"]}</p>'
    windows = f'<div><dt>Windows</dt><dd>Windows 10, Windows 11<br><a href="{e(liens["microsoft_store"])}">Microsoft Store</a></dd></div>\n' if liens["microsoft_store"] else ""
    pc = "" if not liens["microsoft_store"] else f"""<section class="bande"><div class="dans windows"><div><h2>Windows</h2><p class="lead">{t['windows']}</p><div class="magasins"><a href="{e(liens['microsoft_store'])}">{FENETRES}Microsoft Store</a></div></div>
<div class="pc" lang="fr" aria-hidden="true"><div class="fenetre"><div class="barre"><span>Nouveau message</span><i></i><i></i><i></i></div><p class="a">À : Julien</p><p class="corps"><span class="ecrit">Salut Julien, la réunion de demain est déplacée à quinze heures. </span><u></u></p></div>
<div class="flotte"><canvas></canvas><div class="tete"><span>Je t’entends <small>relâche pour écrire</small></span><span class="heure">0:02</span>{trace('fermer')}</div><p class="dicte">Le client a demandé une page de plus.</p></div>
<div class="clavier"><kbd>Ctrl</kbd><kbd>{FENETRES}</kbd></div></div></div></section>
"""
    # La phrase d'accueil dans trente langues, celle de la page en tête ; chaque rang est doublé pour boucler.
    phrases = [code] + [c for c in RUBAN if c != code]
    ruban = "".join("<div>" + "".join(f'<span lang="{c}" dir="auto">{e(langues[c]["h1"])}</span>' for c in phrases[k::3]) * 2 + "</div>" for k in range(3))
    traduite = "" if code == "fr" else f'<p><a href="{DEPOT}/issues">{t["traduite"]}</a></p>'
    return tete("Vivavoix – " + brut["titre"], brut["intro"], code, "../", langues, f"{URL}{code}/") + f"""</head>
<body>
<div class="piste"><header class="haut">
<canvas aria-hidden="true"></canvas>
<nav><a class="marque" href="./">{ICONE}Vivavoix</a><div><button id="pause" type="button" hidden data-arreter="{t['arreter']}" data-lancer="{t['lancer']}"><svg class="t" viewBox="0 0 24 24" aria-hidden="true"><path class="p1" d="M9 6v12M15 6v12"/><path class="p2" d="M9 6l9 6-9 6z"/></svg><span></span></button><select id="langue" aria-label="{t['langue']}">{options}</select></div></nav>
<div class="dans">
<div class="accroche"><h1>{t['h1']}</h1><p class="lead">{t['intro']}</p><div class="magasins">{boutons}</div><button id="voix" type="button" hidden aria-pressed="false"><b><i></i><i></i><i></i><i></i></b>{t['voix']}</button>{etat}</div>
<div class="scene"><div class="barres" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></div>
<div class="tel" lang="fr" aria-hidden="true"><div class="ecran"><div class="fil"><p>Tu arrives quand&nbsp;?</p><p class="m">Je pars du travail.</p><p>Super, on mange chez Léa.</p></div>
<div class="panneau"><canvas></canvas><div class="tete"><span>Je t’écoute</span>{trace('fermer')}</div><p class="dicte">Parfait, j’apporte le dessert et les boissons.</p><div class="touches"><span>{trace('effacer')}</span><b class="parle"><em>{trace('micro')}Parler</em><em>{trace('valider')}Terminé</em></b><span>{trace('entree')}</span></div></div></div></div></div>
</div>
</header></div>
<main>
<div class="ruban" aria-hidden="true"><canvas class="bord rive"></canvas>{ruban}<canvas class="bord"></canvas></div>
{pc}<section class="trois bande"><canvas class="bord rive" aria-hidden="true"></canvas><canvas class="bord" aria-hidden="true"></canvas><div class="dans">
<div><div class="vue t1" lang="fr" aria-hidden="true"><span>{ponctue}</span></div><h2 class="h3">{t['dictee_t']}</h2><p>{t['dictee']}</p></div>
<div><div class="vue t2" lang="fr" aria-hidden="true"><span>Rendez-vous à la <mark class="choisi">gare</mark> du Nord.</span><i class="doigt"></i></div><h2 class="h3">{t['corriger_t']}</h2><p>{t['corriger']}</p></div>
<div><div class="vue onde t3" aria-hidden="true">{onde}</div><h2 class="h3">{t['vocal_t']}</h2><p>{t['vocal']}</p></div>
</div></section>
<section class="bande"><div class="dans duo">
<div class="tel" aria-hidden="true"><div class="ecran face"><canvas></canvas><div class="moitie" lang="{autre}" data-a="{e(langues[autre]['exemple'])}" data-b="{e(REPONSES[autre])}"><small>{langues[autre]['nom']}</small><p>{e(langues[autre]['exemple'])}</p><div class="parler"><s><i></i><i></i><i></i></s>{trace('micro')}{PARLER[autre]}</div></div>
<div class="moitie" lang="fr" data-a="{langues['fr']['exemple']}" data-b="Bien sûr, suivez-moi."><small>Français</small><p>{langues['fr']['exemple']}</p><div class="parler"><s><i></i><i></i><i></i></s>{trace('micro')}Parler</div></div></div></div>
<div><h2>{t['duo_t']}</h2><p class="lead">{t['duo']}</p><div class="langues"><h3>{t['duo_langues']}</h3><ul>{duo}</ul></div></div>
</div></section>
<section class="couleurs bande"><canvas aria-hidden="true"></canvas><canvas class="bord" aria-hidden="true"></canvas><div class="dans"><h2>{t['couleurs_t']}</h2><p class="lead">{t['couleurs']}</p><div class="bacs">{bacs}</div></div></section>
<section class="prive bande"><canvas class="bord" aria-hidden="true"></canvas><div class="dans"><div><h2>{t['prive_t']}</h2><p>{t['prive']}</p></div><div class="coffre" aria-hidden="true"><canvas></canvas><i></i><i></i><i></i><i></i><b>{ICONE}</b></div></div></section>
<section class="bande"><div class="dans infos"><div><h2>{t['infos']}</h2><p class="lead">{t['francais']}</p></div>
<dl>{windows}<div><dt>Android</dt><dd>{'' if liens['google_play'] else t['bientot'] + '<br>'}{t['android']}<br><a {doc} href="{DEPOT}/blob/main/CONFIDENTIALITE.md">{t['confidentialite']}</a><a {doc} href="{DEPOT}/issues">{t['probleme']}</a></dd></div>
<div><dt>iPhone</dt><dd>{'' if liens['app_store'] else t['bientot'] + '<br>'}<a {doc} href="{DEPOT}/blob/main/iphone/CONFIDENTIALITE.md">{t['confidentialite']}</a><a {doc} href="{DEPOT}/blob/main/iphone/ASSISTANCE.md">{t['aide']}</a></dd></div>
<div><dt>GitHub</dt><dd><a {doc} href="{DEPOT}">{t['code']}</a> <a href="{DEPOT}/blob/main/LICENSE" hreflang="en">GPL 3.0</a></dd></div></dl>
</div></section>
</main>
<footer><canvas class="bord rive" aria-hidden="true"></canvas><div class="dans">{liste(langues, '../', code)}<p>{t['page']}</p>{traduite}</div></footer>
<script src="../site.js?{VERSION}"></script>
</body>
</html>
"""


def choix(langues, prefixe):
    fr = langues["fr"]
    codes = json.dumps(list(langues))
    # Le choix déjà fait d'abord, sinon la première langue du navigateur que le site connaît, sinon l'anglais.
    script = ("""<script>{const dispo=%s,base=%s,vu=(()=>{try{return localStorage.getItem('langue')}catch{}})();
const trouve=l=>{l=l.toLowerCase();if(l.startsWith('zh'))return /hant|tw|hk|mo/.test(l)?'zh-Hant':'zh-Hans';
const c=l.split('-')[0];return {no:'nb',nn:'nb',iw:'he',in:'id',fil:'tl'}[c]||dispo.find(d=>d===c)};
const but=dispo.includes(vu)?vu:(navigator.languages||[navigator.language]).map(trouve).find(Boolean)||'en';
location.replace(base+but+'/')}</script>""" % (codes, json.dumps(prefixe)))
    return tete("Vivavoix – " + fr["titre"], fr["intro"], "fr", prefixe, langues, URL) + script + f"""
</head>
<body><main class="choix"><h1 class="marque">{ICONE}Vivavoix</h1>{liste(langues, prefixe)}</main></body>
</html>
"""


def construire():
    langues, liens = lire(), json.loads((ICI / "liens.json").read_text("utf-8"))
    assert all(not l or l.startswith("https://") for l in liens.values()), "liens.json : adresse en https attendue"
    for code in langues:
        (SITE / code).mkdir(exist_ok=True)
        (SITE / code / "index.html").write_text(page(code, langues, liens), "utf-8")
    (SITE / "index.html").write_text(choix(langues, "./"), "utf-8")
    # GitHub sert cette page pour toute adresse inconnue, à n'importe quelle profondeur.
    (SITE / "404.html").write_text(choix(langues, "/vivavoix-android/").replace("<title>", '<meta name="robots" content="noindex"><title>'), "utf-8")
    polices = "".join(f"@font-face{{font-family:Rubik;font-weight:300 900;font-display:swap;src:url(polices/rubik-{n}-wght-normal.woff2) format('woff2');unicode-range:{u}}}\n" for n, u in UNICODES.items())
    (SITE / "site.css").write_text(polices + (ICI / "site.css").read_text("utf-8"), "utf-8")
    duo = json.dumps({c: [langues[c]["nom"], PARLER[c], langues[c]["exemple"], REPONSES[c]] for c in langues if c in PARLER}, ensure_ascii=False)
    themes = json.dumps([[*x[1:6], x[6]] for x in THEMES])
    (SITE / "site.js").write_text((ICI / "site.js").read_text("utf-8").replace("__THEMES__", themes).replace("__DUO__", duo), "utf-8")
    (SITE / "icone.svg").write_text(ICONE.replace("<svg ", '<svg xmlns="http://www.w3.org/2000/svg" ').replace(' aria-hidden="true"', ""), "utf-8")
    (SITE / "sitemap.xml").write_text('<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">'
        + "".join(f"<url><loc>{URL}{c}/</loc></url>" for c in langues) + "</urlset>\n", "utf-8")
    (SITE / ".nojekyll").touch()
    print(len(langues), "langues")


if __name__ == "__main__":
    construire()
