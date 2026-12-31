# Vivavoix pour Android

Un clavier qui écrit ce que tu dis, en français, dans toutes tes applications. Hors ligne, gratuit, sans compte ni publicité.

*A free, offline, French-first voice keyboard for Android, with an offline two-person interpreter. Licensed under GPL-3.0-or-later.*

![La dictée dans les huit couleurs](docs/dictee-huit-couleurs.png)

- **Dictée** : le texte s'affiche pendant que tu parles, puis il est relu et ponctué.
- **Me proposer de parler** : en option, un grand bouton Parler s'ouvre à la place des touches dès que tu arrives dans un texte.
- **Corriger vite** : touche un mot, glisse sur plusieurs ou prends la phrase, puis redis ou tape. Vivavoix demande si c'est bien écrit, retient le mot si tu veux, et la dictée reprend.
- **Prédictions** sur leur propre ligne ; les options tiennent derrière un seul bouton.
- **Duo** : le téléphone posé entre deux personnes, chacune parle sa langue, Duo traduit et le dit à voix haute.
- **Vocal traduit** : un message enregistré en français, envoyé dans une autre langue.
- **Huit couleurs**, en clair ou en sombre.

Ta voix et tes textes ne quittent pas ton téléphone : [confidentialité](CONFIDENTIALITE.md).

État : version 1.7.1, en essai. Pas encore sur Google Play.

## Compiler

Il faut Python 3.12 ou plus récent, un JDK 17 ou plus récent, le SDK Android 36 (`ANDROID_HOME`) et environ 5 Go libres.

```sh
python outils/preparer.py          # télécharge bibliothèques et modèles (1,4 Go) et vérifie leur empreinte
./gradlew :app:assembleRelease     # l'APK, dans app/build/outputs/apk/release
```

Les modèles ne sont pas dans ce dépôt : `outils/preparer.py` les prend chez leurs auteurs, à une version précise, et refuse tout fichier différent.

La version pour Google Play range les modèles dans deux packs livrés avec l'appli :

```sh
./gradlew -Pmagasin :app:bundleRelease
```

Sans réglage, l'appli est signée avec la clé de test d'Android. Pour utiliser la tienne, donne `VIVAVOIX_CLE` (fichier PKCS12), `VIVAVOIX_ALIAS` et `VIVAVOIX_MOT_DE_PASSE` en variables d'environnement. Ne mets jamais une clé dans le dépôt.

## Vérifier

```sh
python tests/verifier.py                                 # texte, couleurs, voix, dictée
./gradlew -Pmagasin :app:testReleaseUnitTest             # dessine les écrans dans app/out-tests/photos
```

## Licences

Le code de Vivavoix est sous **GPL 3.0 ou ultérieure** ([LICENSE](LICENSE)). Copyright (C) 2026 les auteurs de Vivavoix. Il est fourni sans aucune garantie.

Ce que l'appli embarque garde sa propre licence. Le détail est dans [Vivavoix-Android.txt](app/src/main/assets/licences-duo/Vivavoix-Android.txt), [NOTICES.txt](app/src/main/assets/licences/NOTICES.txt) et, dans l'appli, sous Confidentialité › Licences.

| Élément | Licence | Source |
|---|---|---|
| Knit translate-native 0.1.0 | GPL 3.0 ou ultérieure | [code, étiquette v0.1.0](https://github.com/getknit/knit-translate-native/tree/v0.1.0) |
| slimt | GPL 2.0 ou ultérieure | [code](https://github.com/jerinphilip/slimt) |
| sherpa-onnx 2.0.1 | Apache 2.0 | [code](https://github.com/k2-fsa/sherpa-onnx/tree/v2.0.1) |
| Parakeet-TDT-0.6B v3, Canary-180M-flash (NVIDIA) | CC BY 4.0 | [Parakeet](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3), [Canary](https://huggingface.co/nvidia/canary-180m-flash) |
| Zipformer français (Shaojie Li) | Apache 2.0 | [modèle](https://huggingface.co/shaojieli/sherpa-onnx-streaming-zipformer-fr-2023-04-14) |
| Supertonic 3 (Supertone) | BigScience Open RAIL-M, avec des règles d'utilisation | [modèle](https://huggingface.co/Supertone/supertonic-3) |
| Pocket TTS (Kyutai) | CC BY 4.0 | [modèle](https://huggingface.co/kyutai/pocket-tts) |
| Whisper tiny (OpenAI), Silero VAD | MIT | [Whisper](https://github.com/openai/whisper), [Silero](https://github.com/snakers4/silero-vad) |
| Suggestions de mots (`mots.txt`), d'après Lexique 4.10 | CC BY-SA 4.0 | [lexique.org](https://www.lexique.org/) |

La voix de Vivavoix ne doit pas servir à se faire passer pour quelqu'un, à tromper ou à nuire : les règles complètes sont dans la [licence de Supertonic](app/src/main/assets/licences-duo/OpenRAIL-M-Supertonic-3.txt).
