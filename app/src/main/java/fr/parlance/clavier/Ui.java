package fr.parlance.clavier;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;

final class Ui {
    final Context ctx;
    final boolean dark;
    final int surface, paper, ink, muted, accent, tint, board, key, control, live, success;
    /** Couleurs du thème choisi, communes avec Windows. */
    final Couleurs teintes;
    final int moi, moi2, lui, lui2, bouton, boutonTexte, creux, doux, trait, barre;
    static final int ALL = -1, AUTO = -2;

    Ui(Context context) { this(context,(context.getResources().getConfiguration().uiMode &
            Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES); }
    Ui(Context context,boolean night) {
        ctx = context;
        dark = night;
        teintes = new Couleurs(Habillage.theme(context),night);
        surface = teintes.fond;
        paper = teintes.carte;
        ink = teintes.encre;
        muted = teintes.gris;
        accent = teintes.accent;
        tint = teintes.pastel;
        board = teintes.plateau;
        key = teintes.touche;
        control = teintes.commande;
        live = teintes.alerte;
        success = teintes.succes;
        moi = teintes.moi;
        moi2 = teintes.moi2;
        lui = teintes.lui;
        lui2 = teintes.lui2;
        bouton = teintes.bouton;
        boutonTexte = teintes.boutonTexte;
        creux = teintes.creux;
        doux = teintes.encreDouce();
        trait = teintes.trait;
        barre = teintes.barre;
    }

    int dp(float v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }
    LinearLayout stack(boolean vertical) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    GradientDrawable bg(int color, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(r));
        return d;
    }

    RippleDrawable press(int color, float r) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x40ffffff : 0x2421130f),
                bg(color, r), bg(0xffffffff, r));
    }

    void add(LinearLayout l, View v, int width, int height, float weight, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height, weight);
        p.topMargin = dp(top);
        l.addView(v, p);
    }
    void add(LinearLayout l, View v, int top) { add(l, v, ALL, AUTO, 0, top); }

    TextView text(String s, float size, int color, boolean medium) {
        TextView v = new TextView(ctx);
        v.setText(s);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(2), 1f);
        return v;
    }
    /** Retour tactile visuel sans recalcul de disposition. */
    void pression(View v,float cible) {
        if(!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        android.animation.StateListAnimator etats=new android.animation.StateListAnimator();
        etats.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},taille(v,cible,75));
        etats.addState(new int[0],taille(v,1f,155));
        v.setStateListAnimator(etats);
    }

    private android.animation.ObjectAnimator taille(View v,float facteur,long duree) {
        return android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,facteur),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,facteur)).setDuration(duree);
    }

    void apparition(View v,int retard) {
        if(!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View vue) {
                vue.removeOnAttachStateChangeListener(this);
                vue.setTranslationY(dp(9));
                vue.setAlpha(.35f);
                vue.animate().alpha(1f).translationY(0).setStartDelay(retard).setDuration(235)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }
            @Override public void onViewDetachedFromWindow(View vue) { }
        });
    }

    /** Bouton principal : l'encre, à plat, bien arrondi. */
    android.graphics.drawable.Drawable primaire() {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x3021130f : 0x45ffffff), bg(bouton, 26), bg(0xffffffff, 26));
    }

    void pictogramme(TextView b,int id,int color) {
        android.graphics.drawable.Drawable d=ctx.getDrawable(id).mutate();
        d.setTint(color);
        d.setBounds(0,0,dp(21),dp(21));
        b.setCompoundDrawablesRelative(d,null,null,null);
        b.setCompoundDrawablePadding(dp(8));
    }

    TextView button(String s, int color, int fg, View.OnClickListener action) {
        TextView b = new Button(ctx);
        b.setStateListAnimator(null);
        pression(b,.971f);
        b.setAllCaps(false);
        b.setLetterSpacing(0);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        boolean principal=color==bouton && fg==boutonTexte;
        b.setBackground(principal ? primaire() : press(color,color==0?13:25));
        b.setMinHeight(dp(50));
        int horizontal=dp(principal?16:10);
        b.setPadding(horizontal,dp(10),horizontal,dp(10));
        b.setOnClickListener(action);
        return b;
    }
}
