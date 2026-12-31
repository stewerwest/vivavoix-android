"""Tests sans appareil : hauteur de voix, texte, couleurs, gain, dictée. Il faut JAVA_HOME et ANDROID_HOME."""
import os
import subprocess
import sys
from pathlib import Path

RACINE = Path(__file__).resolve().parents[1]
SRC = RACINE / 'app/src/main/java/fr/parlance/clavier'
SORTIE = RACINE / 'out-tests'
CLASSES = 'Timbre Texte Signaux Gain Vague Themes Couleurs Scene Mots MaVoix SaisieVocale Preuve Tirets Fil Comparaison Francais Accord Corrections Suivi Choix Suggestions Suite'.split()
TESTS = 'TimbreTest TexteTest MareeTest GainTest SaisieVocaleTest PreuveTest TiretsTest FilDirectTest FilTest TemoinTardifTest MemoireTest DecrocheTest ChoixTest'.split()

java = Path(os.environ['JAVA_HOME']) / 'bin'
android = Path(os.environ['ANDROID_HOME']) / 'platforms/android-36/android.jar'
SORTIE.mkdir(exist_ok=True)
sources = [str(SRC / f'{c}.java') for c in CLASSES] + [str(RACINE / f'tests/{t}.java') for t in TESTS]
subprocess.run([str(java / 'javac'), '--release', '8', '-Xlint:-options', '-cp', str(android), '-encoding', 'UTF-8', '-d', str(SORTIE), *sources], check=True)
for t in TESTS:
    if subprocess.run([str(java / 'java'), '-Dfile.encoding=UTF-8', '-cp', f'{SORTIE}{os.pathsep}{android}', f'fr.parlance.clavier.{t}'], cwd=RACINE).returncode:
        sys.exit(f'Échec de {t}')
print('Tests réussis.')
