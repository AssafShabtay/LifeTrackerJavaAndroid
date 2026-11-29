package com.trace.ui.journal;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.trace.R;
import java.util.Calendar;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

final class JournalForms {
    static void date(Context c,long time,boolean clock,LongConsumer done) {
        Calendar cal=Calendar.getInstance();cal.setTimeInMillis(time);
        new DatePickerDialog(c,(v,y,m,d)->{
            cal.set(y,m,d);
            if(!clock) {done.accept(cal.getTimeInMillis());return;}
            new TimePickerDialog(c,(w,h,n)->{cal.set(Calendar.HOUR_OF_DAY,h);cal.set(Calendar.MINUTE,n);
                cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);done.accept(cal.getTimeInMillis());
            },cal.get(Calendar.HOUR_OF_DAY),cal.get(Calendar.MINUTE),android.text.format.DateFormat.is24HourFormat(c)).show();
        },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show();
    }
    static void input(Context c,String heading,String hint,String initial,Consumer<String> done) {
        View form=LayoutInflater.from(c).inflate(R.layout.journal_form,null);
        for(int id:new int[]{R.id.jf_body,R.id.jf_place,R.id.jf_start,R.id.jf_end,R.id.jf_association}) form.findViewById(id).setVisibility(View.GONE);
        EditText field=form.findViewById(R.id.jf_title);field.setHint(hint);field.setText(initial);field.selectAll();
        new MaterialAlertDialogBuilder(c).setTitle(heading).setView(form).setNegativeButton("Cancel",null)
                .setPositiveButton("Apply",(dialog,which)->done.accept(field.getText().toString().trim())).show();
    }
    private JournalForms() {}
}
