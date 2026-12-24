package fr.parlance.clavier;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static fr.parlance.clavier.Ui.ALL;
import static fr.parlance.clavier.Ui.AUTO;

/** Shared layout for settings. Only the current section creates its controls. */
abstract class Ecran extends Activity {
    Ui u;
    LinearLayout page;
    ScrollView scroll;
    android.widget.FrameLayout cadre;
    boolean large;
    private String habit;

    @Override protected void attachBaseContext(android.content.Context c) {super.attachBaseContext(c);Habillage.eclairer(this);}

    @Override public void onCreate(Bundle b) {
        setTheme(Habillage.style(this));
        super.onCreate(b);
        habit=Habillage.signature(this);
        u=new Ui(this);
        getWindow().getDecorView().setSystemUiVisibility(u.dark ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(u.surface);
        scroll.setFillViewport(true);
        page=u.stack(true);
        page.setFocusableInTouchMode(true);
        page.setGravity(Gravity.TOP);
        large=this instanceof Accueil && getResources().getConfiguration().screenWidthDp>=700;
        int maximum=u.dp(large?970:540);
        int p=u.dp(large?26:16);
        page.setPadding(p,u.dp(12),p,u.dp(28));
        scroll.addView(page,ALL,AUTO);
        scroll.addOnLayoutChangeListener((vue,l,t,r,bas,ol,ot,or,ob)->{
            int marge=Math.max(p,(r-l-maximum)/2);
            if(page.getPaddingLeft()!=marge) page.setPadding(marge,u.dp(12),marge,u.dp(28));
        });
        // Les marges vont sur un cadre, pas sur la page défilante : Android ne compte pas la marge du bas
        // d'une ScrollView quand il montre un champ, qui restait alors caché sous le clavier, écran couché.
        cadre=new android.widget.FrameLayout(this);
        cadre.setBackgroundColor(u.surface);
        cadre.addView(scroll,ALL,ALL);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            cadre.setOnApplyWindowInsetsListener((v,in)->{
                android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|
                        WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(a.left,a.top,a.right,a.bottom);
                View focus=getCurrentFocus();
                if(in.isVisible(WindowInsets.Type.ime()) && focus instanceof android.widget.EditText) {
                    // Après la mise en page : avant, la page croit encore avoir toute sa hauteur.
                    v.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            v.getViewTreeObserver().removeOnPreDrawListener(this);
                            focus.requestRectangleOnScreen(new android.graphics.Rect(0,0,
                                    focus.getWidth(),focus.getHeight()+u.dp(12)),false);
                            return true;
                        }
                    });
                }
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(cadre);
    }

    /** La couleur a changé dans « Apparence » : l'écran resté dessous se refait. */
    @Override protected void onRestart() {
        super.onRestart();
        if(!Habillage.signature(this).equals(habit)) recreate();
    }

    android.widget.Switch interrupteur(LinearLayout c,String nom) {
        android.widget.Switch s=new android.widget.Switch(this);
        s.setText(nom);
        s.setTextColor(u.ink);
        s.setTextSize(15);
        s.setMinHeight(u.dp(52));
        s.setSwitchPadding(u.dp(10));
        s.setSwitchMinWidth(u.dp(48));
        s.setSplitTrack(false);
        android.graphics.drawable.GradientDrawable piste=u.bg(0xffffffff,18);
        piste.setSize(u.dp(48),u.dp(27));
        s.setTrackDrawable(piste);
        s.setTrackTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},new int[0]},
                new int[]{u.teintes.allume,u.teintes.eteint}));
        android.graphics.drawable.GradientDrawable curseur=u.bg(0xffffffff,16);
        curseur.setSize(u.dp(21),u.dp(21));
        // Pas d'InsetDrawable : Android rétrécit alors la piste, et le rond blanc se perd sur la carte.
        android.graphics.drawable.LayerDrawable rond=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{curseur});
        rond.setLayerInset(0,u.dp(3),u.dp(3),u.dp(3),u.dp(3));
        s.setThumbDrawable(rond);
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffffffff));
        u.add(c,s,0);
        return s;
    }

    ImageView icone(int res,int color) {
        ImageView v=new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(color);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    void ouvrir(Class<? extends Activity> ecran) {startActivity(new Intent(this,ecran));}

    void navigation(String titre) {
        LinearLayout l=u.stack(false);
        ImageView retour=icone(R.drawable.i_retour,u.ink);
        retour.setBackground(u.press(u.paper,24));
        retour.setPadding(u.dp(11),u.dp(11),u.dp(11),u.dp(11));
        retour.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        retour.setContentDescription("Retour");
        retour.setOnClickListener(v->finish());
        u.pression(retour,.91f);
        u.add(l,retour,u.dp(48),u.dp(48),0,0);
        TextView t=u.text(titre,22,u.ink,true);
        t.setPadding(u.dp(14),0,0,0);
        t.setLetterSpacing(-0.02f);
        u.add(l,t,0,AUTO,1,0);
        u.add(page,l,0);
    }

    LinearLayout carte(int marge,int espace) {
        return carte(page,marge,espace);
    }

    LinearLayout carte(LinearLayout parent,int marge,int espace) {
        LinearLayout c=u.stack(true);
        android.graphics.drawable.GradientDrawable fond=u.bg(u.paper,22);
        fond.setStroke(Math.max(1,u.dp(.6f)),u.dark?0x15ffffff:0x1421130f);
        c.setBackground(fond);
        u.apparition(c,Math.min(95,parent.getChildCount()*22));
        c.setPadding(u.dp(espace),u.dp(espace),u.dp(espace),u.dp(espace));
        u.add(parent,c,marge);
        return c;
    }

    void rubrique(String libelle) {rubrique(page,libelle);}

    void rubrique(LinearLayout parent,String libelle) {
        TextView t=u.text(libelle,16,u.ink,true);
        t.setLetterSpacing(-.015f);
        if(Build.VERSION.SDK_INT>=28) t.setAccessibilityHeading(true);
        t.setPadding(u.dp(5),0,u.dp(5),0);
        u.add(parent,t,19);
    }

    TextView ligne(LinearLayout l,int icone,String titre,String detail,boolean vert,Runnable clic) {
        if(l.getChildCount()>0) {
            View trait=new View(this);
            trait.setBackgroundColor(u.dark?0x16ffffff:0x1421130f);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ALL,1);
            lp.setMarginStart(u.dp(62));
            lp.setMarginEnd(u.dp(14));
            l.addView(trait,lp);
        }
        LinearLayout ligne=u.stack(false);
        ligne.setMinimumHeight(u.dp(64));
        ligne.setPadding(u.dp(13),u.dp(10),u.dp(10),u.dp(10));
        ligne.setFocusable(true);
        u.pression(ligne,.98f);
        ligne.setBackground(u.press(0,18));
        ligne.setOnClickListener(v->clic.run());
        ImageView image=icone(icone,u.accent);
        image.setPadding(u.dp(8),u.dp(8),u.dp(8),u.dp(8));
        image.setBackground(u.bg(u.tint,13));
        u.add(ligne,image,u.dp(38),u.dp(38),0,0);
        LinearLayout textes=u.stack(true);
        textes.setPadding(u.dp(12),0,u.dp(6),0);
        u.add(textes,u.text(titre,16,u.ink,true),0);
        TextView info=u.text(detail,13,u.muted,false);
        u.add(textes,info,3);
        u.add(ligne,textes,0,AUTO,1,0);
        ImageView fleche=icone(R.drawable.i_chevron,u.muted);
        fleche.setAlpha(.75f);
        u.add(ligne,fleche,u.dp(19),u.dp(19),0,0);
        u.add(l,ligne,0);
        return info;
    }
}
