package fr.parlance.clavier;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Accueil et Apparence : l'eau du thème monte dans la carte à l'ouverture, puis plus rien ne bouge. */
final class Onde extends Drawable {
    private final Paint fond=new Paint(Paint.ANTI_ALIAS_FLAG),maree=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path contour=new Path(),surface=new Path();
    private final RectF carte=new RectF();
    private final float rayon,houle,creux;
    private final int moi,moi2;
    private float progression=1f;

    Onde(Ui u) {
        rayon=u.dp(24);
        houle=u.dp(7);
        creux=u.dp(13);
        fond.setColor(u.paper);
        moi=u.moi;
        moi2=u.moi2;
    }

    void animer(View v) {
        if(!ValueAnimator.areAnimatorsEnabled()) return;
        ValueAnimator entree=ValueAnimator.ofFloat(0,1);
        entree.setDuration(900);
        entree.setInterpolator(new DecelerateInterpolator(2f));
        entree.addUpdateListener(a->{
            progression=(float)a.getAnimatedValue();
            invalidateSelf();
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View vue) {
                vue.postOnAnimation(()->{if(vue.isAttachedToWindow()) entree.start();});
            }
            @Override public void onViewDetachedFromWindow(View vue) {
                entree.cancel();
                vue.removeOnAttachStateChangeListener(this);
            }
        });
    }

    @Override protected void onBoundsChange(Rect zone) {
        carte.set(zone);
        contour.rewind();
        contour.addRoundRect(carte,rayon,rayon,Path.Direction.CW);
        maree.setShader(new LinearGradient(zone.left,zone.top,zone.right,zone.bottom,moi,moi2,Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        float w=carte.width(),h=carte.height();
        if(w<=0 || h<=0) return;
        int save=c.save();
        c.clipPath(contour);
        c.drawRect(carte,fond);
        float haut=creux+(h-creux)*(1-progression)*.55f;
        for(int passe=0;passe<2;passe++) {
            // D'abord la vague de derrière, plus haute et plus pâle.
            float y=passe==0 ? haut-houle*.75f : haut;
            surface.rewind();
            surface.moveTo(0,y);
            for(int i=1;i<=48;i++) {
                float x=i/48f;
                surface.lineTo(x*w,y+houle*Vague.ecart(passe==0 ? 1-x : x,.35+progression*.9+(passe==0 ? 2.1 : 0),.6f));
            }
            surface.lineTo(w,h);
            surface.lineTo(0,h);
            surface.close();
            int alpha=maree.getAlpha();
            if(passe==0) maree.setAlpha(Math.round(alpha*.42f));
            c.drawPath(surface,maree);
            maree.setAlpha(alpha);
        }
        c.restoreToCount(save);
    }
    @Override public void setAlpha(int a) {fond.setAlpha(a);maree.setAlpha(a);}
    @Override public void setColorFilter(ColorFilter f) {fond.setColorFilter(f);maree.setColorFilter(f);}
    @Override public int getOpacity() {return PixelFormat.TRANSLUCENT;}
}
