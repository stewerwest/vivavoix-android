package fr.parlance.clavier;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** L'APK direct traduit uniquement les textes confiés par l'utilisateur. */
public final class Reponses extends Ecran {
    static final String TITRE="Lire un message";
    static final String CONFIDENTIALITE="Choisis le texte à traduire avec Partager, la sélection de texte ou Coller. Vivavoix ne lit pas tes notifications et ne conserve aucun historique de traduction.";
    private static final String EXEMPLE="Hello, can we meet tomorrow morning at the station?";
    private TextView etat,essai;
    private int revision;
    private boolean pret;

    static void decrire(Context c,TextView detail,Ui u) {
        detail.setText("Sélection ou partage de texte");
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        navigation(TITRE);
        if(Build.VERSION.SDK_INT<29) {
            u.add(page,u.text("La traduction de texte demande Android 10 ou une version plus récente. La traduction vocale vers l’anglais reste disponible sur le clavier.",15,u.muted,false),18);
            return;
        }
        LinearLayout conseils=carte(16,16);
        u.add(conseils,u.text("Depuis une conversation",18,u.ink,true),0);
        u.add(conseils,u.text("Sélectionne le message, puis touche « Partager » et « Traduire avec Vivavoix ». Si le menu propose déjà « Traduire avec Vivavoix », touche-le directement.",15,u.muted,false),9);
        u.add(conseils,u.text("Si l’appli propose seulement « Copier », copie le message et touche l’icône de traduction à côté des émojis sur le clavier.",15,u.muted,false),10);
        LinearLayout exemple=carte(14,16);
        u.add(exemple,u.text("Essayer de l’anglais au français",17,u.ink,true),0);
        u.add(exemple,u.text(EXEMPLE,16,u.muted,false),9);
        etat=u.text("",14,u.muted,false);
        u.add(exemple,etat,12);
        essai=u.button("",0xff3459da,0xffffffff,v->{
            if(!pret) {
                ouvrir(GestionLangues.class);
                return;
            }
            startActivity(new Intent(this,Traduire.class).setAction(Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT,EXEMPLE));
        });
        u.add(exemple,essai,12);
        u.add(page,u.text("Seul le texte que tu choisis est traduit, sur ton appareil. Vivavoix n’a pas accès à tes notifications.",14,u.muted,false),16);
    }

    @Override protected void onResume() {
        super.onResume();
        if(essai==null) return;
        int demande=++revision;
        etat.setText("Vérification des langues…");
        essai.setEnabled(false);
        essai.setText("Patiente un instant");
        Pont.appeler(this,Pont.LISTE,"","","",donnees->{
            if(isDestroyed() || isFinishing() || demande!=revision) return;
            java.util.List<String> packs=donnees.getStringArrayList("installed");
            pret=packs!=null && packs.contains("fr");
            String erreur=donnees.getString("error");
            etat.setText(erreur!=null ? erreur : pret ? "Pack français prêt pour la traduction hors ligne." :
                    "Pour lire les réponses anglaises, télécharge une fois le pack de texte français de 74 Mo.");
            essai.setText(pret?"Traduire cet exemple":"Gérer les langues");
            essai.setEnabled(true);
        });
    }
}
