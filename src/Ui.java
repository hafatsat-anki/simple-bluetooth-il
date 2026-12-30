package il.simplebt;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;

import android.view.*;
import android.widget.*;

abstract class Ui extends Activity {
    static final int BLUE=0xff135acd, INK=0xff132845, MUTED=0xff536782, WHITE=0xffffffff,
        PALE=0xffe8effa, MINT=0xff8af5cc, RED=0xffa3303e, LIGHT=0xfff2f5fa;
    static final int SEARCH=R.drawable.search;
    static final int TRASH=R.drawable.trash;
    static final int SAVED=R.drawable.saved;
    static final int BT=R.drawable.bt;
    static final int SOUND=R.drawable.sound;
    static final int HEADSET=R.drawable.headset;
    static final int SETTINGS=R.drawable.settings;
    static final int WRAP=-2,FILL=-1;
    int dp(int n){ return Math.round(n*getResources().getDisplayMetrics().density); }
    GradientDrawable bg(int color,int radius) {
        GradientDrawable b=new GradientDrawable();
        b.setColor(color); b.setCornerRadius(dp(radius)); return b;
    }
    void pad(View v,int x,int y){ v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    LinearLayout layout(boolean row) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }
    void add(LinearLayout l,View v,int width,int height,int top,int start,float weight){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width>0?dp(width):width,height>0?dp(height):height,weight);
        p.topMargin=dp(top); p.setMarginStart(dp(start)); l.addView(v,p);
    }
    void line(LinearLayout l,View v,int top){ add(l,v,FILL,WRAP,top,0,0); }
    void expand(LinearLayout l,View v,int gap){ add(l,v,0,WRAP,0,gap,1); }
    TextView text(String title,int size,int color,boolean bold){
        TextView t=new TextView(this);
        t.setText(title); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);
        return t;
    }
    ImageView icon(int path,int color,int size) {
        ImageView i=new ImageView(this);
        i.setImageResource(path); i.setColorFilter(color);
        i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return i;
    }
    LinearLayout button(String label,int path,int fg,int color,Runnable action) {
        LinearLayout v=layout(true);
        v.setGravity(Gravity.CENTER);
        v.setMinimumHeight(dp(48));
        pad(v,5,4);
        if(path!=0) add(v,icon(path,fg,19),19,19,0,0,0);
        if(!label.isEmpty()){
            TextView t=text(label,14,fg,true);
            t.setGravity(Gravity.CENTER);
            add(v,t,WRAP,WRAP,0,path==0?0:6,0);
        }
        v.setContentDescription(label);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x406289c7),bg(color,12),bg(WHITE,12)));
        v.setFocusable(true);
        v.setOnClickListener(x->action.run());
        return v;
    }
}

