package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.InsetDrawable;
import android.widget.Button;

/** Platform alert behavior with an opaque, legible surface from the active palette. */
final class ThemeDialog extends AlertDialog.Builder {
    ThemeDialog(Context c) { super(c); }
    @Override public AlertDialog create() {
        AlertDialog d=super.create(); Context c=getContext();
        d.getWindow().setBackgroundDrawable(new InsetDrawable(Ui.shape(c,Themes.current.panel,22,Ui.BORDER),Ui.dp(c,14)));
        d.create();
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}) {
            Button b=d.getButton(which); if(b!=null) { b.setAllCaps(false); b.setTextColor(Ui.ACCENT); }
        }
        return d;
    }
}
