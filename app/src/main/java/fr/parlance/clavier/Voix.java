package fr.parlance.clavier;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Capture, speech recognition and keyboard rendering never wait on each other on the UI thread. */
final class Voix {
    private static final int RATE=16000;
    private static final int BLOC=RATE/10, TRANCHE=RATE/50;
    private static final short[] END=new short[0];
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService microphone=Executors.newSingleThreadExecutor();
    private final Direct engine;
    private final Context app;
    private Job job;

    interface Listener {
        void live();
        void volume(float level);
        void words(String words,boolean end,int pauseMs,int nuance,boolean fiable);
        void done(String problem);
    }

    private static java.lang.ref.WeakReference<Voix> clavier=new java.lang.ref.WeakReference<>(null);
    Voix(Context c) {
        app=c.getApplicationContext();
        engine=new Direct(app.getAssets(),Puissance.grandModele(app));
        clavier=new java.lang.ref.WeakReference<>(this);
    }
    static void libererSiInactif() {
        Voix courant=clavier.get();
        if(courant!=null) courant.unload();
    }

    void start(boolean accurate,boolean progressif,boolean adapt,Profil profil,boolean english,String source,java.io.File pack,Listener callback) {
        cancel();
        job=new Job(accurate,callback);
        job.progressif=progressif;
        job.adapt=adapt;
        job.profil=profil;
        job.english=english;
        job.source=source;
        job.pack=pack;
        job.capture=microphone.submit(job::record);
        worker.execute(job);
    }
    void stop() { if(job!=null) job.stopping=true; }
    void cancel() {
        if(job!=null) { job.stopping=true; job.cancelled=true; job=null; }
    }
    void unload() {
        if(job==null && !worker.isShutdown()) worker.execute(engine::unload);
    }
    void destroy() { cancel(); microphone.shutdown(); worker.execute(engine::release); worker.shutdown(); }

    private final class Job implements Runnable {
        final Listener callback;
        volatile boolean stopping,cancelled;
        final boolean accurate;
        boolean adapt,english,progressif;
        String source;
        java.io.File pack;
        Profil profil;
        Direct.Session stream;
        int total;
        volatile boolean captureDone;
        volatile RuntimeException captureError;
        Future<?> capture;
        // Trente secondes de son en attente : la relecture d'une longue phrase peut en prendre douze sur un
        // petit téléphone, pendant que la personne continue de parler (`Direct.improved`).
        final ArrayBlockingQueue<short[]> pending=new ArrayBlockingQueue<>(300);
        final ArrayBlockingQueue<short[]> recycle=new ArrayBlockingQueue<>(8);
        final float[] conversion=new float[BLOC];
        final java.util.concurrent.atomic.AtomicBoolean signal=new java.util.concurrent.atomic.AtomicBoolean();
        volatile float amplitude;
        final Runnable meter=this::showVolume;
        private void showVolume() {
            signal.set(false);
            if(job==this && !cancelled && !stopping) callback.volume(amplitude);
        }
        Job(boolean improved,Listener l) { accurate=improved; callback=l; }
        void post(Runnable fn) { main.post(() -> { if(job==this && !cancelled) fn.run(); }); }

        @Override public void run() {
            String issue=null;
            try {
                if(cancelled) return;
                try {android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT+2);}
                catch(SecurityException ignored) {}
                stream=engine.new Session(accurate,english,source,pack,()->cancelled,(text,end) -> {
                    int pause=stream.pauseMs(),ton=stream.nuance();
                    boolean fiable=stream.fiable();
                    post(() -> callback.words(text,end,pause,ton,fiable));
                });
                stream.progressif(progressif);
                stream.adapt(adapt);
                stream.profil(profil);
                if(cancelled) return;
                while(!cancelled && (!captureDone || !pending.isEmpty())) {
                    short[] pcm=pending.poll(150,TimeUnit.MILLISECONDS);
                    if(pcm==null) continue;
                    if(pcm==END) break;
                    float[] x=pcm.length==BLOC ? conversion : new float[pcm.length];
                    for(int i=0;i<pcm.length;i++) x[i]=pcm[i]/32768f;
                    if(pcm.length==BLOC) recycle.offer(pcm);
                    total+=x.length;
                    stream.audio(x,!stopping && pending.size()<=2);
                    if(total>=RATE*180 || stream.silent()) { stopping=true; break; }
                }
                if(captureError!=null) throw captureError;
                if(!cancelled) {
                    stream.finish();
                    if(english && stream.fallback()) issue="Traduction incomplète. Vérifie le message avant de réessayer.";
                    else if(!"fr".equals(source) && stream.fallback()) issue="Transcription incomplète. Vérifie la langue de parole et réessaie.";
                    else if(!stream.heard()) issue="Aucune parole reconnue. Vérifie le micro et réessaie.";
                    else if(stream.fallback()) issue="Relecture incomplète. Vérifie le texte avant l’envoi.";
                }
            } catch(SecurityException ex) {
                issue="Autorise le micro dans les paramètres de Vivavoix.";
            } catch(LinkageError | OutOfMemoryError ex) {
                issue="Le modèle n’a pas pu démarrer. Ferme les autres applications et réessaie.";
            } catch(Exception ex) {
                issue=stream==null ? "Chargement du modèle impossible." :
                        "Micro indisponible. Vérifie son accès et les appels en cours.";
            } finally {
                stopping=true;
                if(capture!=null) {
                    try { capture.get(500,TimeUnit.MILLISECONDS); }
                    catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
                    catch(java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ignored) {}
                }
                pending.clear();
                recycle.clear();
                java.util.Arrays.fill(conversion,0f);
                main.removeCallbacks(meter);
                if(stream!=null) stream.close();
                final String message=issue;
                post(() -> { job=null; callback.done(message); });
            }
        }

        private void record() {
            try {
                try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO); }
                catch(SecurityException ignored) { /* Retain the normal priority. */ }
                captureMic();
            }
            catch(RuntimeException e) { captureError=e; }
            finally {
                captureDone=true;
                // Wake a waiting decoder immediately after the final PCM block.
                // If full, the loop will drain all blocks and see captureDone.
                pending.offer(END);
            }
        }

        private void captureMic() {
            if(stopping) return;
            if(app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("Micro non autorisé");
            int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0) throw new IllegalStateException();
            AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*4,RATE*4));
            try {
                if(stopping) return;
                if(mic.getState()!=AudioRecord.STATE_INITIALIZED) throw new IllegalStateException();
                mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
                post(callback::live);
                // The mic and the meter react in 20 ms slices. The recognizer
                // still gets 100 ms batches, including any last partial batch.
                while(!stopping) {
                    short[] pcm=recycle.poll();
                    if(pcm==null) pcm=new short[BLOC];
                    int filled=0;
                    while(!stopping && filled<BLOC) {
                        int n=mic.read(pcm,filled,Math.min(TRANCHE,BLOC-filled),AudioRecord.READ_BLOCKING);
                        if(n<=0) throw new IllegalStateException();
                        measure(pcm,filled,n);
                        filled+=n;
                    }
                    if(filled>0 && !pending.offer(filled==BLOC ? pcm : java.util.Arrays.copyOf(pcm,filled)))
                        throw new IllegalStateException();
                }
            } finally {
                try { if(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING) mic.stop(); }
                finally { mic.release(); }
            }
        }

        private void measure(short[] pcm,int offset,int n) {
            float sum=0;
            for(int i=offset;i<offset+n;i++) {float x=pcm[i]/32768f;sum+=x*x;}
            amplitude=Math.min(1f,(float)Math.sqrt(sum/n)*15);
            // At most one outstanding visual update even if Android is busy.
            if(signal.compareAndSet(false,true)) main.post(meter);
        }
    }
}
