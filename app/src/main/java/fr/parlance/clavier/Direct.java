package fr.parlance.clavier;

import android.content.res.AssetManager;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** One instance per IME. All public calls run on the audio processing thread.
 * The review executor owns the offline model. The first pass is never shown. */
final class Direct {
    private static final int RATE=16000;
    private final AssetManager assets;
    private final ExecutorService review=Executors.newSingleThreadExecutor();
    private OnlineRecognizer online;
    private OfflineRecognizer precise;
    private Accord accord;
    private Future<?> loading;
    private String requested,loaded;
    private Murmure whisper;

    interface Emit { void result(String text,boolean complete); }

    /** Faux sur un appareil qui a peu de mémoire : Canary relit alors le français. */
    private final boolean grand;
    Direct(AssetManager source,boolean grandModele) { assets=source; grand=grandModele; }

    void warm() {
        if(online!=null) return;
        OnlineRecognizerConfig cfg=new OnlineRecognizerConfig();
        cfg.setFeatConfig(new FeatureConfig(RATE,80,0f));
        OnlineModelConfig model=cfg.getModelConfig();
        OnlineTransducerModelConfig paths=new OnlineTransducerModelConfig();
        paths.setEncoder("fr/encoder.onnx");
        paths.setDecoder("fr/decoder.onnx");
        paths.setJoiner("fr/joiner.onnx");
        model.setTransducer(paths);
        model.setTokens("fr/tokens.txt");
        model.setNumThreads(1);
        model.setProvider("cpu");
        model.setModelType("zipformer");
        cfg.setDecodingMethod("modified_beam_search");
        cfg.setMaxActivePaths(4);
        // Use the same real speech boundaries for both passes.
        cfg.setEnableEndpoint(false);
        online=new OnlineRecognizer(assets,cfg);
    }

    /** Langues de Parakeet-TDT-0.6B v3. Il reconnaît seul la langue parlée. */
    static final java.util.List<String> PARAKEET=java.util.Arrays.asList("bg","cs","da","de","el","en","es","et",
            "fi","fr","hr","hu","it","lt","lv","mt","nl","pl","pt","ro","ru","sk","sl","sv","uk");

    static boolean parakeetLivre(AssetManager a) {
        try { a.open("parakeet/tokens.txt").close(); return true; }
        catch(java.io.IOException e) { return false; }
    }

    private void prepareReview(String language,boolean english,java.io.File pack) {
        // Duo : les langues hors fr/en/es/de passaient par Whisper tiny (pack téléchargé).
        // Banc PC (banc-francais/resultats-langues.md) : it 23,3 % → 2,3 %, pt 15,8 % → 1,1 %,
        // nl 42,2 % → 8,3 % d'erreurs de mots avec Parakeet.
        final boolean viaParakeet=!english && pack!=null && PARAKEET.contains(language) && parakeet();
        // Un seul modèle Parakeet pour toutes ses langues : changer d'italien à polonais ne le recharge pas.
        String key=viaParakeet ? "parakeet" : (pack!=null ? "whisper-" : "")+language+(english ? "-en" : "");
        if(loading!=null && key.equals(requested)) return;
        requested=key;
        loading=review.submit(() -> {
            if((precise!=null || whisper!=null) && key.equals(loaded)) return;
            if(precise!=null) {precise.release();precise=null;}
            if(whisper!=null) {whisper.close();whisper=null;}
            accord=null;
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT); }
            catch(SecurityException ignored) { /* Default priority also works. */ }
            if(pack!=null && !viaParakeet) {
                whisper=new Murmure(pack,language);
                loaded=key;
                return;
            }
            OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
            cfg.setFeatConfig(new FeatureConfig(RATE,80,0f));
            OfflineModelConfig m=cfg.getModelConfig();
            if(viaParakeet || (!english && "fr".equals(language) && grand && parakeet())) {
                // Duo : Parakeet-TDT-0.6B v3 relit le français. Banc PC (banc-francais) :
                // 5,5 % d'erreurs de mots contre 7,7 % pour Canary-180M, 4,8 % contre 10,1 % en débit rapide.
                // Sur un appareil de moins de 6 Go, Canary garde la relecture (voir Puissance).
                OfflineTransducerModelConfig t=new OfflineTransducerModelConfig();
                t.setEncoder("parakeet/encoder.int8.onnx");
                t.setDecoder("parakeet/decoder.int8.onnx");
                t.setJoiner("parakeet/joiner.int8.onnx");
                m.setTransducer(t);
                m.setModelType("nemo_transducer");
                m.setTokens("parakeet/tokens.txt");
                gain=true;
            } else {
                gain=false;
                m.setCanary(new OfflineCanaryModelConfig("canary/encoder.int8.onnx",
                        "canary/decoder.int8.onnx",language,english ? "en" : language,true));
                m.setTokens("canary/tokens.txt");
            }
            m.setNumThreads(4);
            m.setProvider("cpu");
            cfg.setDecodingMethod("greedy_search");
            precise=new OfflineRecognizer(assets,cfg);
            loaded=key;
            if(key.equals("fr")) try { accord=new Accord(assets.open("mots.txt")); }
            catch(java.io.IOException ignored) { accord=null; }
        });
    }

    private Boolean parakeet;
    private volatile boolean gain;
    /** Le modèle Parakeet est livré dans l'APK Duo ; sans lui, Canary reste utilisé. */
    private synchronized boolean parakeet() {
        if(parakeet==null) parakeet=parakeetLivre(assets);
        return parakeet;
    }

    private String transcribe(float[] clip) {
        if(whisper!=null) return whisper.texte(clip).trim();
        if(precise==null) throw new IllegalStateException("Canary indisponible");
        OfflineStream s=precise.createStream();
        try {
            if(s.getPtr()==0) throw new IllegalStateException("Session de correction indisponible");
            s.acceptWaveform(gain ? Gain.normaliser(clip) : clip,RATE);
            precise.decode(s);
            return precise.getResult(s).getText().trim();
        } finally { s.release(); }
    }

    void unload() {
        if(online!=null) {online.release();online=null;}
        loading=null;
        if(!review.isShutdown()) review.execute(() -> {
            accord=null;
            if(precise!=null) {precise.release(); precise=null;}
            if(whisper!=null) {whisper.close();whisper=null;}
        });
    }

    void release() { unload(); review.shutdown(); }

    // Called only by the explicit voice setup, on its own worker. Replicate
    // the keyboard's preview, then score four readings of exactly the same take.
    Profil.Mesure calibrer(String reference,float[] audio,BooleanSupplier cancel,
            java.util.function.IntConsumer progress) throws Exception {
        if(cancel.getAsBoolean()) throw new CancellationException();
        try(Echantillon e=Echantillon.extraire(audio)) {
            if(e==null) return null;
            warm();
            prepareReview("fr",false,null);
            OnlineStream stream=online.createStream("");
            final String draft;
            try {
                if(stream.getPtr()==0) throw new IllegalStateException("flux");
                stream.acceptWaveform(new float[2560],RATE);
                stream.acceptWaveform(e.son,RATE);
                while(online.isReady(stream)) {
                    if(cancel.getAsBoolean()) throw new CancellationException();
                    online.decode(stream);
                }
                draft=online.getResult(stream).getText().trim();
            } finally {stream.release();}
            if(draft.isEmpty() || cancel.getAsBoolean()) return null;
            int densite=Cadence.densite(draft,e.son);
            int mots=Comparaison.mots(reference);
            int[] errors=new int[Profil.ESSAIS.length];
            // The caller waits for the task to finish before wiping the source.
            // A cancellation only stops new passes, never an in-flight native call.
            loading.get();
            return review.submit(()->{
                for(int i=0;i<errors.length;i++) {
                    if(cancel.getAsBoolean()) throw new CancellationException();
                    progress.accept(i+1);
                    float[] clip=Cadence.allonger(e.son,Profil.ESSAIS[i]);
                    try {
                        String text=transcribe(clip);
                        if(accord!=null && !text.isEmpty()) text=accord.corrige(text,draft);
                        errors[i]=Comparaison.erreurs(reference,text);
                    } finally {if(clip!=e.son) Arrays.fill(clip,0);}
                }
                return new Profil.Mesure(densite,mots,e.rythme(mots),errors);
            }).get();
        }
    }

    final class Session implements AutoCloseable {
        private final Emit emit;
        private final BooleanSupplier cancelled;
        private final Vad vad;
        private final Acoustique levels=new Acoustique();
        private final boolean requireReview;
        private final boolean french;
        private boolean started;
        private int silencePrecedent,pauseMs,tonPrecedent,nuance;
        private boolean adapt=true;
        private Profil profil=Profil.DEFAUT;
        void profil(Profil choix) {profil=choix;}
        void adapt(boolean v) {adapt=v;}
        private Future<String> early;
        private int inputSamples,earlyEnd;
        private boolean interrupted;
        private boolean refine;
        private OnlineStream preview;
        private final float[] buffer=new float[20*RATE];
        private static final int LEAD=7680;
        private int size,quiet;
        private String draft="";
        private boolean draftDirty;
        private boolean heard;
        private boolean failedReview;
        private boolean provisoire;
        boolean fiable() {return !failedReview && !provisoire;}
        private final Fil validation=new Fil();
        private boolean progressif;
        private int prochaine=RATE*17/10;
        private Future<String> controle;
        private String temoin="";
        private boolean apercuVide;
        private final boolean comparerFrancais;
        void progressif(boolean actif) {progressif=actif;}
        Session(boolean accurate,BooleanSupplier cancel,Emit emit) {
            this(accurate,false,cancel,emit);
        }
        Session(boolean accurate,boolean translate,BooleanSupplier cancel,Emit emit) {
            this(accurate,translate,"fr",null,cancel,emit);
        }
        Session(boolean accurate,boolean translate,String source,java.io.File pack,BooleanSupplier cancel,Emit emit) {
            french="fr".equals(source);
            requireReview=translate || !french;
            comparerFrancais=french && !translate;
            this.emit=emit;
            this.cancelled=cancel;
            this.refine=accurate || requireReview;
            if(refine) prepareReview(source,translate,pack);
            // Start the two independent loads together on a cold microphone tap.
            if(french) warm();
            VadModelConfig config=new VadModelConfig();
            config.setSampleRate(RATE);
            config.setNumThreads(1);
            config.setSileroVadModelConfig(new SileroVadModelConfig(
                    "silero_vad.onnx",0.38f,0.78f,0.12f,512,12f));
            vad=new Vad(assets,config);
        }

        boolean silent() { return quiet>=12*RATE; }
        boolean heard() { return heard; }
        boolean fallback() { return failedReview; }
        int pauseMs() {return pauseMs;}
        int nuance() {return nuance;}

        void audio(float[] x) { audio(x,true); }

        void audio(float[] x,boolean tempsReel) {
            if(cancelled.getAsBoolean()) return;
            // Keep a short lead-in while waiting for voice. The detector is fed
            // in small blocks so the beginning of the first word is preserved.
            if(size+x.length>buffer.length) boundary();
            System.arraycopy(x,0,buffer,size,x.length);
            size+=x.length;
            quiet+=x.length;
            inputSamples+=x.length;
            if(refine && levels.append(x) && early!=null) interrupted=true;
            vad.acceptWaveform(x);
            if(interrupted && (inputSamples-earlyEnd>RATE*8/10 || size>=12*RATE))
                discardEarly();
            boolean speaking=vad.isSpeechDetected();
            if(speaking) quiet=0;
            if(!started && speaking) {
                started=true;
                // Account for detector look-ahead even when the last segment
                // is closed by the stop button rather than a VAD endpoint.
                pauseMs=heard ? (silencePrecedent+Math.max(0,inputSamples-4096))/16 : 0;
                nuance=tonPrecedent;
                if(french) {
                    preview=online.createStream("");
                    if(preview.getPtr()==0) throw new IllegalStateException("flux");
                    float[] first=new float[size+2560];
                    System.arraycopy(buffer,0,first,2560,size);
                    preview.acceptWaveform(first,RATE);
                }
            } else if(preview!=null) preview.acceptWaveform(x,RATE);
            else if(!started && size>LEAD) {
                System.arraycopy(buffer,size-LEAD,buffer,0,LEAD);
                size=LEAD;
            }
            if(!vad.empty() || size>=19*RATE) {
                boundary();
            } else if(started) {
                if(refine && early==null && levels.anticipate(size)) {
                    earlyEnd=inputSamples;
                    early=submitReview();
                }
                // Once a draft exists, yield the quiet tail to Canary.
                // The online stream still receives every block on a restart.
                if(preview!=null && (early==null || interrupted || draft.isEmpty())) readPreview();
                if(progressif && refine && tempsReel && early==null) avancer();
            }
        }

        // Une seule relecture intermédiaire à la fois sur le même moteur.
        // On ne la bloque jamais au détriment de la capture. L'analyse finale
        // conserve le segment et le contexte entiers, même en débit rapide.
        private void avancer() {
            if(controle!=null) {
                if(!controle.isDone()) return;
                try {
                    String relu=controle.get();
                    if(!relu.isEmpty() && !cancelled.getAsBoolean()) {
                        // Pendant la relecture, le brouillon a continué d'avancer :
                        // il couvre maintenant tout le passage relu, au lieu d'être
                        // en retard sur lui. Même règle d'accord, témoin plus récent.
                        String preuve=temoin;
                        if(comparerFrancais) {
                            collectDraft();
                            if(!draft.isEmpty()) preuve=draft;
                        }
                        if(comparerFrancais && accord!=null) relu=accord.corrige(relu,preuve);
                        // Le premier moteur n'a encore rien entendu : peut-être un bruit, ne rien montrer.
                        String stable=comparerFrancais && preuve.isEmpty() ? "" : french && !comparerFrancais
                                ? validation.confirmerAnglais(relu,temoin)
                                : validation.confirmer(relu,preuve);
                        if(!stable.isEmpty()) emit.result(stable,false);
                    }
                } catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
                  catch(ExecutionException | CancellationException ex) { validation.reset(); }
                controle=null;
                // Laisser souffler les appareils qui peinent à relire en temps réel.
                prochaine=Math.max(prochaine,size+RATE/2);
            }
            if(size<prochaine || size>10*RATE || cancelled.getAsBoolean() ||
                    loading==null || !loading.isDone()) return;
            controle=submitReview();
            temoin=french?draft:"";
            prochaine=size+Math.max(RATE*15/10,Math.min(3*RATE,size*5/8));
        }

        private void arreterControles() {
            if(controle!=null) {controle.cancel(false);controle=null;}
            prochaine=RATE*17/10;
            validation.reset();
            temoin="";
        }

        private void readPreview() {
            if(!online.isReady(preview)) return;
            while(!cancelled.getAsBoolean() && online.isReady(preview)) online.decode(preview);
            draftDirty=true;
        }

        // Fetching a result allocates a JNI object, word array and timestamps.
        // Collect only when a review needs cadence or lexical agreement.
        private void collectDraft() {
            if(!draftDirty || preview==null || cancelled.getAsBoolean()) return;
            draftDirty=false;
            String words=online.getResult(preview).getText().trim();
            if(!words.isEmpty()) draft=words;
        }

        /** Pousse les derniers sons jusqu'au premier moteur : un mot bref n'y arrive qu'à la fin. */
        private void viderApercu() {
            if(preview==null || apercuVide || cancelled.getAsBoolean()) return;
            apercuVide=true;
            preview.acceptWaveform(new float[RATE],RATE);
            preview.inputFinished();
            while(!cancelled.getAsBoolean() && online.isReady(preview)) online.decode(preview);
            draftDirty=true;
            collectDraft();
        }

        private Future<String> submitReview() {return submitReview(false);}

        private Future<String> submitReview(boolean seconde) {
            collectDraft();
            final float[] clip=Acoustique.reviewClip(buffer,size);
            final String sample=draft;
            final boolean adjust=adapt;
            final Profil reglage=profil;
            return review.submit(() -> {
                if(cancelled.getAsBoolean()) return "";
                int pct=adjust ? reglage.facteur(Cadence.densite(sample,clip)) : 100;
                float[] lent=Cadence.allonger(clip,pct);
                float[] entree=seconde?Arrays.copyOf(lent,lent.length+RATE*24/100):lent;
                try {return transcribe(entree);}
                finally {
                    if(entree!=lent) Arrays.fill(entree,0);
                    if(lent!=clip) Arrays.fill(lent,0);
                    Arrays.fill(clip,0);
                }
            });
        }

        private void discardEarly() {
            if(early!=null) { early.cancel(false); early=null; }
            interrupted=false;
        }

        private boolean confirmedEnd() {
            // A click can invalidate a quiet tail without being speech. Only
            // reuse it if the full VAD segment, plus a margin, is in the clip.
            if(vad.empty() || size>=12*RATE) return false;
            SpeechSegment segment=vad.front();
            return segment.getStart()+segment.getSamples().length+640<=earlyEnd;
        }

        private String improved() {
            // Never retain an old field's text or block another session if cancelled.
            if(interrupted && !confirmedEnd()) discardEarly();
            Future<String> pass=early!=null ? early : submitReview();
            early=null;
            // A foreign model can be loading from cold while the first clip is
            // recorded. It has no second recognizer to fall back to.
            long deadline=SystemClock.elapsedRealtime()+(requireReview
                    ? Math.max(10000,size*750L/RATE) : grand ? Math.max(3000,size*280L/RATE)
                    // Petit appareil, donc plus lent : passé ce délai, il ne resterait que le brouillon,
                    // sans ponctuation et moins juste. Mieux vaut quelques secondes de plus.
                    : Math.max(7000,size*600L/RATE));
            try {
                while(!cancelled.getAsBoolean() && SystemClock.elapsedRealtime()<deadline) {
                    try {
                        // Silence can yield an empty result. Only this segment
                        // then uses the live draft, without disabling the next review.
                        String text=pass.get(60,TimeUnit.MILLISECONDS);
                        collectDraft();
                        if(requireReview || text.isEmpty()) return text;
                        if(draft.isEmpty()) {
                            viderApercu();
                            if(cancelled.getAsBoolean()) return "";
                            if(draft.isEmpty()) return Preuve.sansTemoin(text);
                        }
                        text=Preuve.reponse(text,draft);
                        if(!cancelled.getAsBoolean()) {
                            // Mesuré avec Parakeet seulement (gain) : Canary garde son comportement.
                            if(gain && Accord.decroche(text,draft))
                                text=Accord.plusProche(text,Preuve.reponse(relire(deadline),draft),draft);
                            else if(size<=RATE*7 && Accord.revoirDebut(text,draft))
                                text=Accord.arbitrer(text,draft,relire(deadline));
                        }
                        return accord==null ? text : accord.corrige(text,draft);
                    } catch(TimeoutException stillWorking) { /* allow cancellation */ }
                }
            } catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
              catch(ExecutionException ex) { loading=null; }
            finally { if(!pass.isDone()) pass.cancel(false); }
            if(!cancelled.getAsBoolean()) { failedReview=true; refine=false; }
            return "";
        }

        /** Seconde lecture, avec une marge de silence. Vide si le délai initial ne la permet pas. */
        private String relire(long limite) {
            if(limite-SystemClock.elapsedRealtime()<400) return "";
            Future<String> essai=submitReview(true);
            try {
                while(!cancelled.getAsBoolean() && SystemClock.elapsedRealtime()<limite) {
                    try {return essai.get(60,TimeUnit.MILLISECONDS);}
                    catch(TimeoutException enCours) { /* garder le délai initial */ }
                }
            } catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
              catch(ExecutionException | CancellationException ignore) { /* conserver le passage relu */ }
            finally { if(!essai.isDone()) essai.cancel(false); }
            return "";
        }

        private void boundary() {
            arreterControles();
            if(started && !cancelled.getAsBoolean()) {
                String result="";
                if(refine) result=improved();
                if(result.isEmpty() && requireReview) failedReview=true;
                if(result.isEmpty() && !requireReview && !cancelled.getAsBoolean()) {
                    viderApercu();
                    result=draft;
                    // Un simple bruit ne donne aucun mot : il ne rend pas la suite provisoire.
                    if(refine && !result.isEmpty()) provisoire=true;
                }
                if(!result.isEmpty() && !cancelled.getAsBoolean()) {
                    if(!vad.empty()) {
                        SpeechSegment speech=vad.front();
                        int start=(int)Math.max(0,Math.min(inputSamples,speech.getStart()));
                        if(heard) pauseMs=(silencePrecedent+start)/16;
                        silencePrecedent=Math.max(0,inputSamples-start-speech.getSamples().length);
                    } else silencePrecedent=0;
                    tonPrecedent=Intonation.nuance(buffer,size);
                    emit.result(result,true);
                    heard=true;
                }
            }
            if(preview!=null) {preview.release();preview=null;}
            apercuVide=false;
            discardEarly();
            levels.reset();
            inputSamples=0;
            started=false;
            size=0;
            draft="";
            draftDirty=false;
            vad.reset();
        }

        void finish() {
            progressif=false;
            if(!cancelled.getAsBoolean()) {
                if(!started && size>0) audio(new float[2048]);
                if(started) boundary();
            }
        }

        @Override public void close() {
            arreterControles();
            discardEarly();
            if(preview!=null) {preview.release();preview=null;}
            Arrays.fill(buffer,0);
            vad.release();
        }
    }
}
