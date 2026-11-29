package com.trace.memory.engine;

import com.trace.memory.data.JournalQueries;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Translate a query to archive filters. Search providers can supply the same filters later. */
public final class MemorySearch {
    private MemorySearch(){}
    public static void apply(JournalQueries.Filter filter,String query,long now){
        String value=query.trim();
        if(value.equalsIgnoreCase("today")||value.equalsIgnoreCase("yesterday")){
            filter.from=JournalDates.shift(JournalDates.day(now),Calendar.DATE,value.equalsIgnoreCase("today")?0:-1);
            filter.until=JournalDates.next(filter.from);return;
        }
        String[] patterns={"yyyy-MM-dd","MMMM d, yyyy","d MMMM yyyy","yyyy-MM","MMMM yyyy","yyyy"};
        for(int i=0;i<patterns.length;i++){
            SimpleDateFormat fmt=new SimpleDateFormat(patterns[i],Locale.getDefault());fmt.setLenient(false);
            ParsePosition pos=new ParsePosition(0);Date date=fmt.parse(value,pos);
            if(date==null||pos.getIndex()!=value.length()||(i==5&&!value.matches("[0-9]{4}")))continue;
            filter.from=JournalDates.day(date.getTime());
            filter.until=JournalDates.shift(filter.from,i<3?Calendar.DATE:i<5?Calendar.MONTH:Calendar.YEAR,1);
            return;
        }
        filter.text=value;
    }
}
