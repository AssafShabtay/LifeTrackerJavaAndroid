package com.trace.ui.journal;

import android.app.Dialog;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.trace.R;
import com.trace.TraceApp;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.*;
import com.trace.memory.engine.JournalDates;
import java.util.ArrayList;

public final class MemoryEditor extends DialogFragment {
    public static final class SaveState extends ViewModel {
        boolean saving;
        final MutableLiveData<String> result=new MutableLiveData<>();
        long id;
    }
    private Bundle draft;
    private EditText title,body,place;
    private Button start,end,association;
    private TextView message;
    private SaveState saving;
    private String mode;
    static void show(JournalFragment parent,Bundle args) {
        MemoryEditor editor=new MemoryEditor();editor.setArguments(args);editor.show(parent.getChildFragmentManager(),"memory-editor");
    }
    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        draft=new Bundle(state!=null?state:requireArguments());mode=draft.getString("mode","entry");
        saving=new ViewModelProvider(this).get(SaveState.class);
        View form=LayoutInflater.from(requireContext()).inflate(R.layout.journal_form,null);
        title=form.findViewById(R.id.jf_title);body=form.findViewById(R.id.jf_body);place=form.findViewById(R.id.jf_place);
        start=form.findViewById(R.id.jf_start);end=form.findViewById(R.id.jf_end);association=form.findViewById(R.id.jf_association);
        message=form.findViewById(R.id.jf_message);
        title.setText(draft.getString("title"));body.setText(draft.getString("body"));place.setText(draft.getString("destination"));
        boolean trip="trip".equals(mode),chapter="Chapter".equals(mode),collection="Collection".equals(mode);
        title.setHint(isItem()?"Title for a new experience (optional)":"Title");
        if(mode.equals("attachments")) body.setHint("Caption (optional)");
        if(trip) place.setVisibility(View.VISIBLE);
        if(chapter||collection) body.setVisibility(View.GONE);
        if(collection) start.setVisibility(View.GONE);
        if(collection||mode.equals("note")||mode.equals("milestone")) end.setVisibility(View.GONE);
        association.setVisibility(isItem()?View.VISIBLE:View.GONE);
        start.setOnClickListener(v->pickTime(true));end.setOnClickListener(v->pickTime(false));
        association.setOnClickListener(v->chooseOwner());update();
        String heading=switch(mode){case "edit"->"Edit experience";case "note"->"Write a memory";case "milestone"->"Personal milestone";case "attachments"->"Keep these memories";case "trip"->"Travel journal";case "Chapter"->"Life chapter";case "Collection"->"Memory collection";default->"Create an experience";};
        return new MaterialAlertDialogBuilder(requireContext()).setTitle(heading).setView(form)
                .setPositiveButton("Save",null).setNegativeButton("Cancel",null).create();
    }
    private boolean isItem() {return "note".equals(mode)||"attachments".equals(mode);}
    private void pickTime(boolean first) {
        String key=first?"start":"end";
        JournalForms.date(requireContext(),draft.getLong(key),true,value->{
            draft.putLong(key,value);
            if(first && (draft.getLong("end")<value || end.getVisibility()==View.GONE)) draft.putLong("end",value);
            if(first && isItem()&&!draft.getBoolean("fixedOwner")) {
                JournalFragment host=(JournalFragment)requireParentFragment();
                host.work(()->host.repo().suggest(value,null,null),id->{draft.putLong("owner",id);draft.remove("ownerName");update();});
            }
            update();
        });
    }
    private void update() {
        long a=draft.getLong("start"),b=draft.getLong("end");
        start.setText("From  ·  "+JournalDates.date(a)+"  "+JournalDates.clock(a));
        end.setText("Until  ·  "+JournalDates.date(b)+"  "+JournalDates.clock(b));
        association.setText(draft.getLong("owner")==0?"Save as a separate experience":"Add to  ·  "+draft.getString("ownerName","suggested experience"));
        if(isItem()) title.setVisibility(draft.getLong("owner")==0?View.VISIBLE:View.GONE);
    }
    private void chooseOwner() {
        JournalFragment host=(JournalFragment)requireParentFragment();long at=draft.getLong("start");
        host.work(()->host.repo().near(at,0),list->{list.add(0,new JournalQueries.Choice(0,"Separate experience"));
            host.choose("Save with",list,c->{draft.putLong("owner",c.id);draft.putString("ownerName",c.title);draft.putBoolean("fixedOwner",true);update();});});
    }
    @Override public void onStart() {
        super.onStart();
        AlertDialog d=(AlertDialog)requireDialog();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!saving.saving);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->save());
        saving.result.observe(this,result->{
            if(result==null)return;
            if(result.isEmpty()) {
                Bundle event=new Bundle();event.putLong("id",saving.id);event.putString("mode",mode);
                getParentFragmentManager().setFragmentResult("saved",event);dismissAllowingStateLoss();
            } else {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);setCancelable(true);
                message.setText(result);message.setVisibility(View.VISIBLE);saving.result.setValue(null);
            }
        });
    }
    private void fields() {draft.putString("title",title.getText().toString().trim());draft.putString("body",body.getText().toString().trim());draft.putString("destination",place.getText().toString().trim());}
    @Override public void onSaveInstanceState(@NonNull Bundle out) {super.onSaveInstanceState(out);fields();out.putAll(draft);}
    private void save() {
        if(saving.saving)return;
        fields();Bundle input=new Bundle(draft);
        saving.saving=true;setCancelable(false);((AlertDialog)requireDialog()).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        TraceApp app=(TraceApp)requireContext().getApplicationContext();SaveState result=saving;
        app.getBackgroundTaskExecutor().execute(()->{
            try {
                ActivityDatabase db=ActivityDatabase.getDatabase(app);
                result.id=db.runInTransaction(()->persist(db,input));
                result.result.postValue("");
            } catch(RuntimeException e) {
                result.saving=false;
                result.result.postValue(e instanceof IllegalArgumentException?e.getMessage():"Couldn’t save this memory. Try again.");
            }
        });
    }
    private static long persist(ActivityDatabase db,Bundle input) {
        MemoryRepository repo=new MemoryRepository(db);
        String mode=input.getString("mode","entry"),title=input.getString("title",""),body=input.getString("body","");
        long id=input.getLong("id"),a=input.getLong("start"),b=input.getLong("end"),owner=input.getLong("owner");
        if(mode.equals("Chapter")||mode.equals("Collection")) return new DiscoveryRepository(db).saveGroup(id,mode,title,JournalDates.day(a),JournalDates.next(b)-1);
        if(mode.equals("trip")) return new TravelRepository(db).saveTrip(id,title,body,input.getString("destination"),a,b);
        if(mode.equals("note")||mode.equals("attachments")) {
            if(mode.equals("note")&&body.isEmpty()) throw new IllegalArgumentException("Write a note to save.");
            ArrayList<String> uris=input.getStringArrayList("uris"),kinds=input.getStringArrayList("kinds");
            long[] times=input.getLongArray("times");
            if(owner==0) {
                String name=title.isEmpty()?(body.isEmpty()?("voice".equals(input.getString("kind"))?"Voice memory":"Photographic memory"):body.split("\n",2)[0]):title;
                if(name.length()>100) name=name.substring(0,100);
                owner=repo.save(0,name,null,"Memory",a,b);
            }
            if(!body.isEmpty()) repo.addItem(owner,"note",body,null,a,false);
            if(uris!=null) for(int i=0;i<uris.size();i++) repo.addItem(owner,kinds.get(i),null,uris.get(i),times[i],false);
            return owner;
        }
        return repo.save(id,title,body,mode.equals("milestone")?"Milestone":input.getString("category","Memory"),a,b);
    }
}
