"""Télécharge les bibliothèques et les modèles de Vivavoix chez leurs auteurs, et vérifie leur empreinte.

python outils/preparer.py              télécharge ce qui manque
python outils/preparer.py --controle   vérifie seulement ce qui est en place
"""
import hashlib
import shutil
import sys
import tarfile
import urllib.request
from pathlib import Path

RACINE = Path(__file__).resolve().parents[1]
CACHE = RACINE / 'telechargements'
HF = 'https://huggingface.co/{}/resolve/{}/{}'
K2 = 'https://github.com/k2-fsa/sherpa-onnx/releases/download/'
ZIPFORMER = 'shaojieli/sherpa-onnx-streaming-zipformer-fr-2023-04-14', '3db9565d9633758d6b87b9a7b3dc09ebfb6b2c73'
CANARY = 'csukuangfj/sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8', '9077164e0d3dd1d5353743e89ceaa1d3a770838c'
PARAKEET = 'csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8', '47ae16ffe8296c615b38407145d645adf5f9e8c0'
WHISPER = 'csukuangfj/sherpa-onnx-whisper-tiny', '65176e2deb88badc814a94058666cadccc29b61c'
ECOUTE, PAROLE = 'play/ecoute/src/main/assets/', 'play/parole/src/main/assets/'
MOYEN = '-epoch-29-avg-9-with-averaged-model.int8.onnx'

# destination : (adresse, empreinte SHA-256)
FICHIERS = {
    'app/libs/sherpa-onnx-2.0.1.aar': (
        K2 + 'v2.0.1/sherpa-onnx-2.0.1.aar',
        'a8d09d1d32f3eb8520482c6d3d43fae674681c5b050385967c70a3c2c9bf0ee7'),
    'app/libs/translate-native-0.1.0.aar': (
        'https://repo1.maven.org/maven2/app/getknit/translate-native/0.1.0/translate-native-0.1.0.aar',
        '58f60e56a2f7f4a2765728702964c98b6154c37f19acb4fca6077bc0be3759ca'),
    'app/src/main/assets/silero_vad.onnx': (
        K2 + 'asr-models/silero_vad.onnx',
        '9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6'),
    PAROLE + 'fr/encoder.onnx': (
        HF.format(*ZIPFORMER, 'encoder' + MOYEN),
        '47a94a7fdc8dff63d708be4ea0535747640224467f91e238311f1ddbdd09327e'),
    PAROLE + 'fr/decoder.onnx': (
        HF.format(*ZIPFORMER, 'decoder' + MOYEN),
        'e72b2b9ed36355bd0dd43433f7dd258e7226ab54c9ef42b28c73ebb785805623'),
    PAROLE + 'fr/joiner.onnx': (
        HF.format(*ZIPFORMER, 'joiner' + MOYEN),
        'fc2f3bb851a15a532c6f2422d53eecd1ca949f12b0897e07a852021c30481711'),
    PAROLE + 'fr/tokens.txt': (
        HF.format(*ZIPFORMER, 'tokens.txt'),
        '37fb3f2a7bcb85e5fff3f1f66be04e6fbb05077a22f56d177fe85704e945fb31'),
    PAROLE + 'canary/encoder.int8.onnx': (
        HF.format(*CANARY, 'encoder.int8.onnx'),
        '7a75b4e2a5857a6dcc0819503bbe3fad66943db4a3ccf21d3f27c633667d303f'),
    PAROLE + 'canary/decoder.int8.onnx': (
        HF.format(*CANARY, 'decoder.int8.onnx'),
        'e41a2ab9c0c2fe81a1e8ade5a45fb02a74bc4db7d1f91b89a54a25e2cf79cba2'),
    PAROLE + 'canary/tokens.txt': (
        HF.format(*CANARY, 'tokens.txt'),
        '2dae6fc7815f9640645e0c765522b278ee0cef49b482d91f6913e334628d3e77'),
    ECOUTE + 'parakeet/encoder.int8.onnx': (
        HF.format(*PARAKEET, 'encoder.int8.onnx'),
        '269c3819b33395c9a85b68afa6378d76cb52ccb2f38cb9e657285c23e0a1ebe8'),
    ECOUTE + 'parakeet/decoder.int8.onnx': (
        HF.format(*PARAKEET, 'decoder.int8.onnx'),
        '0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5'),
    ECOUTE + 'parakeet/joiner.int8.onnx': (
        HF.format(*PARAKEET, 'joiner.int8.onnx'),
        'cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98'),
    ECOUTE + 'parakeet/tokens.txt': (
        HF.format(*PARAKEET, 'tokens.txt'),
        'd58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d'),
    PAROLE + 'duo/whisper/tiny-encoder.int8.onnx': (
        HF.format(*WHISPER, 'tiny-encoder.int8.onnx'),
        'd24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434'),
    PAROLE + 'duo/whisper/tiny-decoder.int8.onnx': (
        HF.format(*WHISPER, 'tiny-decoder.int8.onnx'),
        'd2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925'),
}
# archive : (adresse, empreinte, dossier de destination, {fichier : empreinte})
ARCHIVES = {
    'sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2': (
        K2 + 'tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2',
        '82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427',
        PAROLE + 'duo/supertonic/', {
            'duration_predictor.int8.onnx': 'c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db',
            'text_encoder.int8.onnx': 'c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff',
            'tts.json': '42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09',
            'unicode_indexer.bin': '8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30',
            'vector_estimator.int8.onnx': '20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd',
            'vocoder.int8.onnx': 'e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152',
            'voice.bin': '67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8',
        }),
    'sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2': (
        K2 + 'tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2',
        'f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293',
        PAROLE + 'duo/pocket/', {
            'decoder.int8.onnx': '12b0857402d31aead94df19d6783b4350d1f740e811f3a3202c70ad89ae11eea',
            'encoder.onnx': 'e8f2f6d301ffb96e398b138a7dc6d3038622d236044636b73d920bab85890260',
            'lm_flow.int8.onnx': '8d627d235c44a597da908e1085ebe241cbbe358964c502c5a5063d18851a5529',
            'lm_main.int8.onnx': 'bfc0c7e7e3d72864fa3bb2ee499f62f21ddc1474b885f5f3ca570f8be73e787e',
            'text_conditioner.onnx': '0b84e837d7bfaf2c896627b03e3f080320309f37f4fc7df7698c644f7ba5e6b1',
            'token_scores.json': '5be2f278caf9b9800741f0fd82bff677f4943ec764c356f907213434b622d958',
            'vocab.json': '6fb646346cf931016f70c4921aab0900ce7a304b893cb02135c74e294abfea01',
        }),
}


def empreinte(f):
    with open(f, 'rb') as s:
        return hashlib.file_digest(s, 'sha256').hexdigest()


def bon(f, attendue):
    return f.is_file() and empreinte(f) == attendue


def prendre(adresse, but, attendue):
    but.parent.mkdir(parents=True, exist_ok=True)
    partiel = but.with_name(but.name + '.partiel')
    demande = urllib.request.Request(adresse, headers={'User-Agent': 'vivavoix-preparer'})
    with urllib.request.urlopen(demande, timeout=60) as r, open(partiel, 'wb') as s:
        shutil.copyfileobj(r, s, 1 << 20)
    if empreinte(partiel) != attendue:
        partiel.unlink()
        sys.exit(f'Empreinte incorrecte : {adresse}')
    partiel.replace(but)
    print('reçu    ', but.relative_to(RACINE), flush=True)


def main():
    controle = '--controle' in sys.argv
    manque = []
    for nom, (adresse, attendue) in FICHIERS.items():
        but = RACINE / nom
        if not bon(but, attendue):
            manque.append(nom) if controle else prendre(adresse, but, attendue)
    for nom, (adresse, attendue, dossier, contenu) in ARCHIVES.items():
        absents = {f: e for f, e in contenu.items() if not bon(RACINE / dossier / f, e)}
        if controle:
            manque += [dossier + f for f in absents]
            continue
        if not absents:
            continue
        archive = CACHE / nom
        if not bon(archive, attendue):
            prendre(adresse, archive, attendue)
        with tarfile.open(archive) as t:
            for m in t:
                f = m.name.rsplit('/', 1)[-1]
                if m.isfile() and f in absents:
                    but = RACINE / dossier / f
                    but.parent.mkdir(parents=True, exist_ok=True)
                    with t.extractfile(m) as r, open(but, 'wb') as s:
                        shutil.copyfileobj(r, s, 1 << 20)
        for f, e in absents.items():
            if not bon(RACINE / dossier / f, e):
                sys.exit(f'Fichier absent ou différent dans {nom} : {f}')
        print('extrait ', dossier, flush=True)
    if manque:
        sys.exit('Absent ou différent :\n' + '\n'.join(manque))
    print('Tout est en place.')


if __name__ == '__main__':
    main()
