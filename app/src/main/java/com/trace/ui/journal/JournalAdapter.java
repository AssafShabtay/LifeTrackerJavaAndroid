package com.trace.ui.journal;

import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.trace.R;
import java.util.Collections;
import java.util.List;

final class JournalAdapter extends RecyclerView.Adapter<JournalAdapter.Holder> {
    interface Listener { void click(JournalRow row); }
    private final Listener listener;
    private final JournalImages images=new JournalImages();
    private List<JournalRow> rows=Collections.emptyList();
    JournalAdapter(Listener listener) {
        this.listener=listener;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }
    void loading() {
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT);
        rows=Collections.singletonList(JournalRow.text(null,"Opening your journal…"));
        notifyDataSetChanged();
    }
    void submit(List<JournalRow> next) {
        rows=next;
        notifyDataSetChanged();
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }
    void clearImages() {images.clear();}
    void close() {images.close();}
    @Override public int getItemCount() {return rows.size();}
    @Override public int getItemViewType(int position) {return rows.get(position).type.ordinal();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int type) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(JournalRow.Type.values()[type].layout,parent,false));
    }
    @Override public void onBindViewHolder(@NonNull Holder h,int position) {
        JournalRow r=rows.get(position);
        label(h.title,r.title); label(h.body,r.body); label(h.meta,r.meta);
        images.show(h.photo,r.image);
        if(h.map!=null) {
            h.map.bind(r.points,p->listener.click(JournalRow.link(p.name,null,p.place>0?"place":"experience",p.place>0?p.place:p.experience)));
            h.itemView.findViewById(R.id.jr_zoom_in).setOnClickListener(v->h.map.step(1.6f));
            h.itemView.findViewById(R.id.jr_zoom_out).setOnClickListener(v->h.map.step(0.625f));
        }
        h.itemView.setOnClickListener(r.command==null?null:v->listener.click(r));
        h.itemView.setClickable(r.command!=null);
        androidx.core.view.ViewCompat.setAccessibilityHeading(h.itemView,r.type==JournalRow.Type.HEADING||r.type==JournalRow.Type.SECTION);
    }
    private static void label(TextView v,String value) {
        if(v!=null) {v.setVisibility(value==null||value.isEmpty()?View.GONE:View.VISIBLE);v.setText(value);}
    }
    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title,body,meta;
        final ImageView photo;
        final JournalAtlasView map;
        Holder(View v) {
            super(v);map=v.findViewById(R.id.jr_map);
            title=v.findViewById(R.id.jr_title);body=v.findViewById(R.id.jr_body);
            meta=v.findViewById(R.id.jr_meta);photo=v.findViewById(R.id.jr_photo);
        }
    }
}
