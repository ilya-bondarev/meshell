package com.mesystem.shell;

import android.content.Context;
import android.graphics.drawable.InsetDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Same geometry, touch targets and focus treatment for the two independent chat transports. */
final class Composer extends LinearLayout {
    final IconView send;
    private final LinearLayout field;
    private int look=-1;
    private final TextView editor;
    private int placeholder,hintWidth=-1;
    // A placeholder must never grow the empty editor. Keep typed text multiline, including on a narrow screen.
    void hint(int id) {
        int width=editor.getWidth()-editor.getCompoundPaddingLeft()-editor.getCompoundPaddingRight();
        if(width==hintWidth && id==placeholder) return;
        placeholder=id; hintWidth=width;
        CharSequence label=width>0?TextUtils.ellipsize(Language.text(id),editor.getPaint(),width,TextUtils.TruncateAt.END):"";
        if(!TextUtils.equals(label,editor.getHint())) editor.setHint(label);
    }
    static EditText editor(Context c) {
        EditText input=new EditText(c);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI); Ui.cursor(input);
        return input;
    }
    Composer(TextView input,IconView leading,IconView stop,Runnable submit) {
        super(input.getContext()); Context c=getContext(); Ui.pad(this,12,6,12,8);
        field=Ui.row(c); field.setGravity(Gravity.BOTTOM); Ui.pad(field,4,4,4,4);
        addView(field,new LayoutParams(0,-2,1));
        if(leading!=null) { leading.color(Ui.MUTED); leading.glyphSize(21); field.addView(leading,Ui.size(c,48,48)); }
        input.setTextColor(Ui.INK); input.setHintTextColor(Ui.FAINT); input.setTextSize(16);
        editor=input; placeholder=R.string.message;
        input.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> { if(r-l!=or-ol) hint(placeholder); });
        input.setMinLines(1); input.setMaxLines(6);
        input.setGravity(Gravity.CENTER_VERTICAL); input.setMinHeight(Ui.dp(c,48)); input.setSaveEnabled(false);
        input.setBackground(null); Ui.pad(input,leading==null?14:2,12,6,12);
        input.setOnFocusChangeListener((v,focused) -> surface(field,focused)); surface(field,false);
        field.addView(input,new LayoutParams(0,-2,1));
        if(stop!=null) field.addView(stop,Ui.size(c,48,48));
        send=new IconView(c,IconView.SEND,Language.text(R.string.send_message),v -> submit.run()); send.glyphSize(19);
        field.addView(send,Ui.size(c,48,48)); ready(false);
    }
    void addMic(IconView mic) {
        Context c=getContext(); mic.color(Ui.BG);
        mic.setBackground(new InsetDrawable(Ui.ripple(c,Ui.shape(c,Ui.ACCENT,22,0),22),Ui.dp(c,4)));
        field.addView(mic,Ui.size(c,48,48));
    }
    private void surface(LinearLayout field,boolean focused) {
        field.setBackground(Ui.shape(getContext(),Ui.PANEL,26,focused?Ui.ACCENT:Themes.current.orbit?Ui.HERO_EDGE:Ui.wash(Ui.MUTED,50)));
    }
    void ready(boolean enabled) {
        int style=enabled?1:0; if(look==style) return; look=style;
        send.setEnabled(enabled); send.color(enabled?Ui.BG:Ui.FAINT); Context c=getContext();
        send.setBackground(new InsetDrawable(Ui.ripple(c,Ui.shape(c,enabled?Ui.ACCENT:Ui.PANEL3,22,0),22),Ui.dp(c,4)));
    }
}
