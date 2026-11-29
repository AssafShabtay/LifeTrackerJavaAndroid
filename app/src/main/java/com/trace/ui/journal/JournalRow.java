package com.trace.ui.journal;

import com.trace.R;

final class JournalRow {
    enum Type {
        HEADING(R.layout.journal_heading), SECTION(R.layout.journal_section), TEXT(R.layout.journal_text),
        EMPTY(R.layout.journal_empty), ACTION(R.layout.journal_action), LINK(R.layout.journal_link),
        CARD(R.layout.journal_card_row), COVER(R.layout.journal_cover), MAP(R.layout.journal_map);
        final int layout;
        Type(int layout) {this.layout=layout;}
    }
    final Type type;
    final String title, body, meta, command, image;
    java.util.List<com.trace.memory.data.AtlasRepository.Point> points;
    static JournalRow map(java.util.List<com.trace.memory.data.AtlasRepository.Point> points) {
        JournalRow row=new JournalRow(Type.MAP,null,null,null,null,0,null);
        row.points=points;return row;
    }
    long cursorTime;
    static JournalRow nextEntries(long time, long id) {
        JournalRow row = link("Next page", null, "entryNext", id);
        row.cursorTime = time;
        return row;
    }
    final long id;
    JournalRow(Type type,String title,String body,String meta,String command,long id,String image) {
        this.type=type; this.title=title; this.body=body; this.meta=meta; this.command=command; this.id=id; this.image=image;
    }
    static JournalRow heading(String label,String title,String body) {return new JournalRow(Type.HEADING,title,body,label,null,0,null);}
    static JournalRow section(String title) {return new JournalRow(Type.SECTION,title,null,null,null,0,null);}
    static JournalRow text(String title,String body) {return new JournalRow(Type.TEXT,title,body,null,null,0,null);}
    static JournalRow empty(String title,String body) {return new JournalRow(Type.EMPTY,title,body,null,null,0,null);}
    static JournalRow action(String text,String cmd) {return new JournalRow(Type.ACTION,text,null,null,cmd,0,null);}
    static JournalRow link(String text,String body,String cmd,long id) {return new JournalRow(Type.LINK,text,body,null,cmd,id,null);}
    static JournalRow cover(String uri) {return new JournalRow(Type.COVER,null,null,null,"viewCover",0,uri);}
}
