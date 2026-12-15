package com.veyra.nova;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;

/** A single themed, rounded sheet for all in-app dialogs. System permission prompts stay native. */
public final class VeyraDialog {
    public static final class Builder {
        private final Activity host;
        private CharSequence title="",message="";
        private CharSequence[] items;
        private int selected=-1;
        private boolean singleChoice;
        private DialogInterface.OnClickListener choice,positive,negative,neutral;
        private CharSequence positiveText,negativeText,neutralText;
        private View custom;
        public Builder(Activity a){host=a;}
        public Builder setTitle(CharSequence s){title=s;return this;}
        public Builder setMessage(CharSequence s){message=s;return this;}
        public Builder setView(View v){custom=v;return this;}
        public Builder setItems(CharSequence[] a,DialogInterface.OnClickListener cb){items=a;choice=cb;return this;}
        public Builder setSingleChoiceItems(CharSequence[] a,int index,DialogInterface.OnClickListener cb){items=a;selected=index;singleChoice=true;choice=cb;return this;}
        public Builder setPositiveButton(CharSequence s,DialogInterface.OnClickListener cb){positiveText=s;positive=cb;return this;}
        public Builder setNegativeButton(CharSequence s,DialogInterface.OnClickListener cb){negativeText=s;negative=cb;return this;}
        public Builder setNeutralButton(CharSequence s,DialogInterface.OnClickListener cb){neutralText=s;neutral=cb;return this;}
        public Dialog show(){
            Dialog d=new Dialog(host);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Style s=new Style(host);
            LinearLayout panel=s.vertical();panel.setPadding(s.dp(20),s.dp(12),s.dp(20),s.dp(16));
            // Dialog surface is opaque to keep text readable over bright video.
            panel.setBackground(s.solid(s.dark?0xFF1B2330:0xFFF9FBFF,26));
            View handle=new View(host);handle.setBackground(s.solid(s.sub,3));
            LinearLayout.LayoutParams grip=new LinearLayout.LayoutParams(s.dp(34),s.dp(4));grip.gravity=Gravity.CENTER;grip.bottomMargin=s.dp(15);panel.addView(handle,grip);
            if(title!=null&&title.length()>0){TextView heading=s.text(title.toString(),21,true);heading.setMaxLines(2);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);panel.addView(heading,s.wide(12));}
            ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
            LinearLayout content=s.vertical();scroll.addView(content);
            if(message!=null&&message.length()>0)content.addView(s.muted(message.toString(),15),s.wide(12));
            if(items!=null)for(int i=0;i<items.length;i++){
                final int index=i;
                TextView row=s.text((singleChoice?(i==selected?"✓    ":"      "):"")+items[i],15,i==selected);
                row.setMinHeight(s.dp(52));row.setPadding(s.dp(14),s.dp(10),s.dp(14),s.dp(10));
                row.setBackground(s.touch(s.solid(i==selected?s.raised:s.card,14)));
                if(i==selected)row.setTextColor(s.accent);
                row.setOnClickListener(v->{if(!singleChoice)d.dismiss();if(choice!=null)choice.onClick(d,index);});
                content.addView(row,s.wide(6));
            }
            if(custom!=null){if(custom instanceof EditText)s.applyFont((EditText)custom,15,false);content.addView(custom,new LinearLayout.LayoutParams(-1,-2));}
            // Weight caps the scroll area on short or landscape displays; the title and actions remain visible.
            panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            if(neutralText!=null||negativeText!=null||positiveText!=null){
                LinearLayout buttons=s.horizontal();buttons.setPadding(0,s.dp(10),0,0);
                add(buttons,s,d,neutralText,neutral,DialogInterface.BUTTON_NEUTRAL,false);
                add(buttons,s,d,negativeText,negative,DialogInterface.BUTTON_NEGATIVE,false);
                add(buttons,s,d,positiveText,positive,DialogInterface.BUTTON_POSITIVE,true);
                panel.addView(buttons);
            }
            d.setContentView(panel);d.setCanceledOnTouchOutside(true);
            // Apply the host's brightness before the dialog obtains focus, avoiding a bright flash.
            Window initialWindow=d.getWindow();if(initialWindow!=null){WindowManager.LayoutParams a=initialWindow.getAttributes();a.screenBrightness=host.getWindow().getAttributes().screenBrightness;initialWindow.setAttributes(a);}
            d.show();
            Window w=d.getWindow();if(w!=null){
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams lp=w.getAttributes();lp.dimAmount=.46f;lp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;
                int width=host.getResources().getDisplayMetrics().widthPixels;
                int height=host.getResources().getDisplayMetrics().heightPixels;
                int count=items==null?0:items.length;
                int estimated=s.dp(110+count*58+(message!=null&&message.length()>0?100:0)+(custom!=null?(custom instanceof LinearLayout?280:100):0)+(positiveText!=null||negativeText!=null||neutralText!=null?65:0));
                lp.width=Math.min(width-s.dp(24),s.dp(560));lp.height=Math.min((int)(height*.80f),Math.max(s.dp(180),estimated));lp.y=s.dp(14);w.setAttributes(lp);
            }
            s.appear(panel);return d;
        }
        private void add(LinearLayout row,Style s,Dialog d,CharSequence label,DialogInterface.OnClickListener cb,int which,boolean primary){
            if(label==null)return;TextView v=primary?s.primary(label.toString()):s.action(label.toString());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=s.dp(4);lp.rightMargin=s.dp(4);row.addView(v,lp);
            v.setOnClickListener(view->{d.dismiss();if(cb!=null)cb.onClick(d,which);});
        }
    }
}
