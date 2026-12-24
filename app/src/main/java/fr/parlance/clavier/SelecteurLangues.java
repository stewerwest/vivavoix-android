package fr.parlance.clavier;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.InsetDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;
import java.util.function.Consumer;
import static fr.parlance.clavier.Ui.ALL;

/** Le choix change dès le geste. Seul le fond de la langue glisse. */
final class SelecteurLangues extends LinearLayout {
    private final Ui u;
    private final Clavier ime;
    private final Consumer<Boolean> ouvrir;
    private final Runnable actualiserMicro;
    private final TextView origine,destination;
    private final Piste piste;
    private String source,cible,nomSource,nomCible;
    private boolean traduction;

    SelecteurLangues(Ui ui,Clavier clavier,Consumer<Boolean> ouvrir,Runnable actualiserMicro) {
        super(clavier);
        u=ui;
        ime=clavier;
        this.ouvrir=ouvrir;
        this.actualiserMicro=actualiserMicro;
        setOrientation(HORIZONTAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackground(new InsetDrawable(u.bg(u.dark?u.teintes.pastille:u.paper,21),
                u.dp(2),u.dp(5),u.dp(2),u.dp(5)));
        setPadding(u.dp(4),0,u.dp(1),0);
        piste=new Piste();
        origine=segment(false);
        destination=segment(true);
        u.add(this,piste,0,ALL,2.4f,0);
        ImageView plus=new ImageView(clavier);
        plus.setContentDescription("Choisir la langue parlée ou la langue de traduction");
        // Rotate the glyph only, so the hit area never overlaps the last language.
        android.graphics.drawable.RotateDrawable fleche=new android.graphics.drawable.RotateDrawable();
        fleche.setDrawable(ime.getDrawable(R.drawable.i_chevron));
        fleche.setFromDegrees(90f);
        fleche.setToDegrees(90f);
        plus.setImageDrawable(fleche);
        plus.setColorFilter(u.muted);
        plus.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        plus.setPadding(u.dp(5),u.dp(6),u.dp(5),u.dp(6));
        plus.setBackground(u.press(0,20));
        plus.setFocusable(true);
        plus.setOnClickListener(v->ouvrir.accept(false));
        u.add(this,plus,0,ALL,1f,0);
    }

    private TextView segment(boolean sortie) {
        TextView t=u.text("",13,u.ink,true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,TypedValue.COMPLEX_UNIT_DIP);
        t.setBackground(u.press(0,20));
        t.setFocusable(true);
        t.setOnClickListener(v->{
            if(cible==null) ouvrir.accept(true);
            else basculer(sortie && !traduction);
        });
        t.setOnLongClickListener(v->{ouvrir.accept(!sortie);return true;});
        u.add(piste,t,0,ALL,1,0);
        return t;
    }

    void charger() {
        source=ime.source();
        String sortie=ime.sortie();
        cible=Langues.raccourci(ime,source,sortie);
        nomSource=Langues.nom(source);
        nomCible=Langues.nom(cible);
        traduction=!source.equals(sortie);
        destination.setVisibility(cible==null?GONE:VISIBLE);
        origine.setText(source.toUpperCase(Locale.ROOT));
        afficher(false);
    }

    boolean traduit() {return traduction;}

    String microLabel() {
        return traduction ? "Parler en "+nomSource+" et écrire en "+nomCible : "Transcrire en "+nomSource;
    }

    private void basculer(boolean actif) {
        if(!ime.langueModifiable() || actif==traduction || cible==null) return;
        Langues.memoriser(ime,source,actif?cible:source);
        traduction=actif;
        if(ime.opt("vibrate",true)) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        afficher(true);
        actualiserMicro.run();
    }

    private void afficher(boolean animer) {
        origine.setSelected(!traduction);
        origine.setTextColor(traduction?u.ink:u.boutonTexte);
        origine.setContentDescription(traduction ? "Désactiver la traduction et écrire en "+nomSource :
                "Transcription en "+nomSource+". Appui long pour changer la langue parlée.");
        if(cible!=null) {
            destination.setSelected(traduction);
            destination.setTextColor(traduction?u.boutonTexte:u.ink);
            destination.setText(cible.toUpperCase(Locale.ROOT)+(traduction?" ×":""));
            destination.setContentDescription(traduction ?
                    "Traduction en "+nomCible+" activée. Toucher pour désactiver." :
                    "Activer la traduction en "+nomCible);
        }
        piste.positionner(traduction,animer);
    }

    /** Les deux boutons restent accessibles indépendamment au toucher et à TalkBack. */
    private final class Piste extends LinearLayout {
        private final Paint fond=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int seuil=Math.max(u.dp(12),ViewConfiguration.get(ime).getScaledTouchSlop());
        private final int bord=u.dp(8);
        private final ValueAnimator glissement=ValueAnimator.ofFloat(0,1);
        private float debutX,debutY,position;
        private boolean glisse;

        Piste() {
            super(SelecteurLangues.this.ime);
            setOrientation(HORIZONTAL);
            setWillNotDraw(false);
            glissement.setDuration(145);
            glissement.setInterpolator(new DecelerateInterpolator());
            glissement.addUpdateListener(a->{
                position=(Float)a.getAnimatedValue();
                invalidate();
            });
        }

        void positionner(boolean active,boolean animer) {
            glissement.cancel();
            float fin=active?1f:0f;
            if(animer && ValueAnimator.areAnimatorsEnabled() && isAttachedToWindow()) {
                glissement.setFloatValues(position,fin);
                glissement.start();
            } else {
                position=fin;
                invalidate();
            }
        }

        @Override protected void onDetachedFromWindow() {
            glissement.cancel();
            position=traduction?1:0;
            glisse=false;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float largeur=cible==null?getWidth():getWidth()*.5f;
            float x=largeur*position;
            fond.setColor(u.bouton);
            c.drawRoundRect(x,bord,x+largeur,getHeight()-bord,getHeight(),getHeight(),fond);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                debutX=e.getX();debutY=e.getY();glisse=false;
            } else if(e.getActionMasked()==MotionEvent.ACTION_MOVE && cible!=null) {
                float dx=Math.abs(e.getX()-debutX);
                glisse=dx>seuil && dx>Math.abs(e.getY()-debutY);
            }
            return glisse;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if(!glisse) return super.onTouchEvent(e);
            if(e.getActionMasked()==MotionEvent.ACTION_UP) {
                float dx=e.getX()-debutX;
                if(Math.abs(dx)>seuil && e.getY()>=0 && e.getY()<getHeight()) basculer(dx>0);
                glisse=false;
            } else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL) glisse=false;
            return true;
        }
    }
}
