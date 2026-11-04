package com.mesystem.shell;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import services.mathematics.MathRules;

/** Lifecycle and navigation wiring for the independent landscape paper screen. */
public final class MathPaperActivity extends Activity {
    private MathModule mathematics;
    private FormulaView formula;
    private TextView label;
    private Button previous,next;
    @Override protected void attachBaseContext(Context base) {
        Context localized=Language.wrap(base); super.attachBaseContext(localized); Language.initialize(localized.getResources());
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.WHITE));
        // Stable layout alone reserves the hidden status bar and exposes the app's dark theme.
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        getWindow().setNavigationBarColor(Color.WHITE); getWindow().setStatusBarColor(Color.WHITE);
        mathematics=((MeShellApp)getApplication()).modules().mathematics;
        LinearLayout root=Ui.column(this); root.setBackgroundColor(Color.WHITE);
        formula=new FormulaView(this,true); root.addView(formula,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=Ui.row(this); controls.setGravity(Gravity.CENTER_VERTICAL); Ui.pad(controls,12,0,12,4);
        controls.addView(button(Language.text(R.string.close),this::finish),Ui.size(this,-2,48));
        previous=button("←",() -> { mathematics.previous(); refresh(); }); previous.setContentDescription(Language.text(R.string.math_previous)); controls.addView(previous,Ui.size(this,56,48));
        label=Ui.text(this,"",13,Color.DKGRAY); label.setMaxLines(2); controls.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(button("A−",() -> formula.textSize(formula.textSize()-4)),Ui.size(this,56,48));
        controls.addView(button("A+",() -> formula.textSize(formula.textSize()+4)),Ui.size(this,56,48));
        next=button(Language.text(R.string.math_next)+" →",() -> { mathematics.next(); refresh(); }); controls.addView(next,Ui.size(this,-2,48));
        root.addView(controls); setContentView(root);
        if(state!=null) formula.textSize(state.getInt("font",52)); refresh();
    }
    private Button button(String title,Runnable action) {
        Button button=Ui.button(this,title,false,v -> action.run()); button.setTextColor(Color.BLACK); button.setTextSize(14);
        button.setBackground(Ui.ripple(this,Ui.shape(this,Color.WHITE,10,0xffdddddd),10)); return button;
    }
    private void refresh() {
        MathRules.Sheet sheet=mathematics.sheet();
        if(sheet==null) { formula.display(Language.text(R.string.math_empty)); previous.setEnabled(false); next.setEnabled(false); return; }
        formula.display(sheet.current().statement);
        label.setText((sheet.position+1)+" / "+sheet.tasks.size()+"   "+sheet.current().title);
        previous.setEnabled(sheet.hasPrevious()); next.setEnabled(sheet.hasNext());
    }
    @Override protected void onSaveInstanceState(Bundle state) { state.putInt("font",formula.textSize()); super.onSaveInstanceState(state); }
}
