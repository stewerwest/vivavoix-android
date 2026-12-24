package fr.parlance.clavier;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig;
import java.io.File;
import java.util.Arrays;

/** Une instance par langue, utilisée par le travailleur de transcription.
 * Le répertoire privé doit avoir été vérifié avant de charger le moteur. */
final class Murmure implements AutoCloseable {
    private static final int HZ=16000;
    private OfflineRecognizer moteur;

    Murmure(File directory,String language) {
        if(directory==null || !directory.isDirectory())
            throw new IllegalArgumentException("Pack vocal absent");
        if(language==null || !Arrays.asList(PackVocal.LANGUES).contains(language))
            throw new IllegalArgumentException("Langue non prise en charge");
        String[] chemins=new String[PackVocal.FICHIERS.length];
        for(int i=0;i<chemins.length;i++) {
            File fichier=new File(directory,PackVocal.FICHIERS[i]);
            if(!fichier.isFile() || !fichier.canRead() || fichier.length()!=PackVocal.TAILLES[i])
                throw new IllegalArgumentException("Pack vocal incomplet");
            chemins[i]=fichier.getAbsolutePath();
        }
        OfflineWhisperModelConfig whisper=new OfflineWhisperModelConfig();
        whisper.setEncoder(chemins[0]);
        whisper.setDecoder(chemins[1]);
        whisper.setLanguage(language);
        whisper.setTask("transcribe");
        whisper.setTailPaddings(-1);
        OfflineRecognizerConfig config=new OfflineRecognizerConfig();
        config.setFeatConfig(new FeatureConfig(HZ,80,0f));
        config.setDecodingMethod("greedy_search");
        OfflineModelConfig modele=config.getModelConfig();
        modele.setWhisper(whisper);
        modele.setTokens(chemins[2]);
        modele.setProvider("cpu");
        modele.setNumThreads(3);
        moteur=new OfflineRecognizer(null,config);
    }

    synchronized String texte(float[] pcm) {
        if(moteur==null) throw new IllegalStateException("Moteur fermé");
        if(pcm==null || pcm.length<HZ/10) return "";
        if(pcm.length>30*HZ) throw new IllegalArgumentException("Segment trop long");
        float pic=0f;
        for(float valeur:pcm) {
            if(!Float.isFinite(valeur)) return "";
            pic=Math.max(pic,Math.abs(valeur));
        }
        if(pic<0.0001f) return "";
        OfflineStream flux=moteur.createStream();
        try {
            if(flux.getPtr()==0) throw new IllegalStateException("Session de transcription indisponible");
            flux.acceptWaveform(pcm,HZ);
            moteur.decode(flux);
            return moteur.getResult(flux).getText().trim();
        } finally {
            flux.release();
        }
    }

    @Override public synchronized void close() {
        if(moteur!=null) {
            moteur.release();
            moteur=null;
        }
    }
}
