package com.trace.ui.journal;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.sqlite.db.SimpleSQLiteQuery;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.trace.R;
import com.trace.MainActivity;
import com.trace.TraceApp;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.*;

public final class JournalFragment extends Fragment {
    private final MemoryCapture capture=new MemoryCapture(this);
    private final TravelActions travel=new TravelActions(this);
    final DiscoveryActions discovery=new DiscoveryActions(this);
    private final ArchiveActions archive=new ArchiveActions(this);
    private ActivityDatabase db;
    private TraceApp app;
    private JournalViewModel model;
    private JournalAdapter adapter;
    private RecyclerView list;
    private final Handler main=new Handler(Looper.getMainLooper());
    Bundle state;
    public JournalFragment() {super(R.layout.journal_page);}
    static Bundle arguments(String page,long id) {Bundle args=new Bundle();args.putString("page",page);args.putLong("id",id);return args;}
    static JournalFragment create(Bundle args) {JournalFragment f=new JournalFragment();f.setArguments(new Bundle(args));return f;}
    ActivityDatabase database() {return db;}
    MemoryRepository repo() {return new MemoryRepository(db);}
    long owner() {return "experience".equals(state.getString("page"))?state.getLong("id"):0;}
    long captureTime() {return state.getLong("day",System.currentTimeMillis());}

    @Override public void onCreate(@Nullable Bundle saved) {
        super.onCreate(saved);state=new Bundle(saved!=null&&saved.containsKey("request")?saved.getBundle("request"):requireArguments());
        archive.restore(saved);capture.restore(saved);app=(TraceApp)requireContext().getApplicationContext();db=ActivityDatabase.getDatabase(app);
    }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle saved) {
        list=view.findViewById(R.id.journal_list);list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter=new JournalAdapter(this::handle);list.setAdapter(adapter);
        boolean nested=getParentFragmentManager().getBackStackEntryCount()>0 || !requireArguments().getString("page","").equals(requireParentFragment().requireArguments().getString("page"));
        View back=view.findViewById(R.id.journal_back);back.setVisibility(nested?View.VISIBLE:View.GONE);
        back.setOnClickListener(v->getParentFragmentManager().popBackStack());
        view.findViewById(R.id.journal_mark).setVisibility(nested?View.GONE:View.VISIBLE);
        if ("today".equals(state.getString("page"))) {
            TextView status=view.findViewById(R.id.journal_status);
            status.setVisibility(View.VISIBLE);
            status.setText(com.trace.memory.engine.CaptureControl.label(app));
            status.setOnClickListener(v->((MainActivity)requireActivity()).showArchive());
            com.trace.memory.engine.CaptureControl.active.observe(getViewLifecycleOwner(),running->status.setText(com.trace.memory.engine.CaptureControl.label(app)));
        }
        model=new ViewModelProvider(this).get(JournalViewModel.class);
        if(model.rows.getValue()==null)adapter.loading();
        model.rows.observe(getViewLifecycleOwner(),adapter::submit);
        model.databaseReady.observe(getViewLifecycleOwner(),ready ->
                db.journalDao().changes(new SimpleSQLiteQuery("SELECT 1")).observe(getViewLifecycleOwner(),value->refresh()));
        if("you".equals(state.getString("page"))) {
            androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWorkLiveData(com.trace.memory.engine.ArchiveWorker.JOB)
                    .observe(getViewLifecycleOwner(),jobs->{
                        if(jobs==null||jobs.isEmpty())return;
                        androidx.work.WorkInfo job=jobs.get(0);
                        if(!job.getState().isFinished())return;
                        android.content.SharedPreferences prefs=app.getSharedPreferences("journal_recovery",0);
                        String key=job.getId().toString();
                        if(key.equals(prefs.getString("lastResult","")))return;
                        prefs.edit().putString("lastResult",key).apply();notice(job.getOutputData().getString("message"));refresh();
                    });
        }
        getChildFragmentManager().setFragmentResultListener("voice",getViewLifecycleOwner(),(key,b)->capture.assets(Collections.singletonList(Uri.parse(b.getString("uri"))),"voice"));
        getChildFragmentManager().setFragmentResultListener("saved",getViewLifecycleOwner(),(key,b)->{
            String mode=b.getString("mode","entry");long id=b.getLong("id");String page=switch(mode){case "trip"->"trip";case "Chapter","Collection"->"group";default->"experience";};
            if(!page.equals(state.getString("page"))||state.getLong("id")!=id)open(page,id);else refresh();
        });
    }
    private final BroadcastReceiver dateChange=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i){refresh();}
    };
    @Override public void onStart(){
        super.onStart();
        IntentFilter dates=new IntentFilter(Intent.ACTION_DATE_CHANGED);
        dates.addAction(Intent.ACTION_TIME_CHANGED);dates.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        androidx.core.content.ContextCompat.registerReceiver(requireContext(),dateChange,dates,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
    }
    @Override public void onStop(){requireContext().unregisterReceiver(dateChange);if(adapter!=null)adapter.clearImages();super.onStop();}
    @Override public void onResume(){super.onResume();refresh();}
    @Override public void onSaveInstanceState(@NonNull Bundle out){out.putBundle("request",state);capture.store(out);archive.save(out);super.onSaveInstanceState(out);}
    @Override public void onDestroyView(){main.removeCallbacksAndMessages(null);list.setAdapter(null);adapter.close();adapter=null;list=null;super.onDestroyView();}

    void refresh(){if(getView()!=null&&model!=null)model.load(state);}
    void changed(){refresh();if(list!=null)list.scrollToPosition(0);}
    void open(String page,long id){open(arguments(page,id));}
    void open(Bundle args){((JournalTab)requireParentFragment()).open(args);}
    void notice(String message){if(isAdded()) Toast.makeText(requireContext(),message,Toast.LENGTH_LONG).show();}
    <T> void work(Callable<T> task,Consumer<T> done) {
        View anchor=getView();app.getBackgroundTaskExecutor().execute(()->{
            try {T result=task.call();main.post(()->{if(anchor!=null && anchor==getView() && isResumed())done.accept(result);});}
            catch(Exception e){android.util.Log.e("TraceJournal","Journal action failed",e);main.post(()->{if(anchor==getView())notice(e instanceof IllegalArgumentException?e.getMessage():"This action couldn’t be completed. Try again.");});}
        });
    }
    void change(Runnable task){work(()->{db.runInTransaction(task);return true;},v->refresh());}
    void options(String title,String[] choices,IntConsumer done){new MaterialAlertDialogBuilder(requireContext()).setTitle(title).setItems(choices,(d,i)->done.accept(i)).setNegativeButton("Cancel",null).show();}
    void choose(String heading,List<JournalQueries.Choice> choices,Consumer<JournalQueries.Choice> done) {
        if(choices.isEmpty()){notice("There are no saved choices yet.");return;}
        String[] labels=new String[choices.size()];for(int i=0;i<labels.length;i++)labels[i]=choices.get(i).title;
        options(heading,labels,i->done.accept(choices.get(i)));
    }
    void confirm(String title,String description,String button,Runnable done){new MaterialAlertDialogBuilder(requireContext()).setTitle(title).setMessage(description).setPositiveButton(button,(d,i)->done.run()).setNegativeButton("Cancel",null).show();}
    void permissionDenied(String perm){confirm("Permission unavailable","You can change this permission in Android settings and continue using the rest of your journal.","Open settings",()->new com.trace.util.PermissionManager(requireActivity()).openAppSettings());}

    void handle(JournalRow row) {
        long id=row.id;String cmd=row.command;
        switch(cmd) {
            case "newTrip","editTrip","confirmTrip","rejectTrip","tripMerge","tripSplit","tripCover","tripAdd" -> travel.handle(cmd);
            case "captureSettings" -> open(cmd,0);
            case "milestone" -> capture.editor("milestone");
            case "profile","appearance","location","motion","sleep","background","permissions","library","homePlace","privatePlaces","export","backup","recover","legacyImport","erase" -> archive.handle(cmd);
            case "reload" -> refresh();
            case "capture" -> capture.menu();
            case "experience","trip","trips","milestones","group","place","world","chapters","collections","forgotten","recap","anniversary" -> {
                if(!cmd.equals(state.getString("page")) || id!=state.getLong("id")) open(cmd,id);
            }
            case "searchInput","worldRange","newChapter","newCollection","groupEdit","groupAdd","groupDelete","recapPeriod","recapDate","placeLabel" -> discovery.handle(cmd);
            case "pageNext","pageBack" -> {state.putInt("offset",Math.max(0,state.getInt("offset")+(cmd.equals("pageNext")?1:-1)*JournalQueries.PAGE_SIZE));changed();}
            case "entryNext","entryBack" -> {
                long[] previous = state.getLongArray("entryPages");
                if (previous == null) previous = new long[0];
                boolean forward = cmd.equals("entryNext");
                long[] trail = Arrays.copyOf(previous, Math.max(0, previous.length + (forward ? 2 : -2)));
                if (forward) {
                    trail[previous.length] = row.cursorTime;
                    trail[previous.length + 1] = row.id;
                }
                state.putLongArray("entryPages",trail);
                changed();
            }
            case "confirm" -> change(()->repo().lock(id));
            case "edit" -> work(()->repo().require(id),e->{Bundle b=new Bundle();b.putString("mode","edit");b.putLong("id",e.id);b.putString("title",e.title);b.putString("body",e.description);b.putString("category",e.category);b.putLong("start",e.startTime);b.putLong("end",e.endTime);MemoryEditor.show(this,b);});
            case "item" -> work(()->db.journalDao().item(id),this::item);
            case "viewCover" -> viewUri(row.image,"image/*");
            case "delete" -> confirm("Delete this experience?","This removes its journal entry, notes, and media links. Original photos and tracking records stay on the device.","Delete",()->work(()->{repo().delete(id);return true;},ok->getParentFragmentManager().popBackStack()));
            case "merge" -> work(()->repo().near(repo().require(id).startTime,id),choices->choose("Merge with",choices,c->confirm("Merge experiences?","Keep this title and combine dates, places, notes, and media with “"+c.title+"”.","Merge",()->change(()->repo().merge(id,c.id)))));
            case "split" -> work(()->repo().require(id),e->JournalForms.date(requireContext(),e.startTime+(e.endTime-e.startTime)/2,true,at->
                    JournalForms.input(requireContext(),"Second experience","Title",e.title,title->work(()->repo().split(id,at,title),newId->open("experience",newId)))));
            case "places" -> options("Associated places",new String[]{"Add a saved place","Detach a place"},i->work(()->repo().places(i==0?0:id),choices->choose("Choose a place",choices,p->change(()->repo().setPlace(id,p.id,i==0)))));
            case "membership" -> work(()->repo().groupChoices(),groups->choose("Choose a collection or chapter",groups,g->change(()->{
                MemoryRepository r=repo();if(r.number("SELECT count(*) FROM group_entries WHERE groupId=? AND experienceId=?",g.id,id)>0) r.execute("DELETE FROM group_entries WHERE groupId=? AND experienceId=?",g.id,id);
                else r.execute("INSERT INTO group_entries(groupId,experienceId) VALUES(?,?)",g.id,id);
                r.lock(id);
            })));
            case "associateTrip" -> work(()->repo().tripChoices(),choices->{choices.add(0,new JournalQueries.Choice(0,"No trip"));choose("Save with a trip",choices,c->change(()->{repo().execute("UPDATE experiences SET tripId=?,tripLocked=1 WHERE id=?",c.id==0?null:c.id,id);repo().lock(id);}));});
        }
    }
    private void item(MemoryItem m) {
        if(m==null)return;
        List<String> choices=new ArrayList<>();if(m.uri!=null)choices.add("Open");if("image".equals(m.kind))choices.add("Use as cover");choices.add("Remove from experience");
        options("Saved memory",choices.toArray(new String[0]),i->{switch(choices.get(i)){
            case "Open" -> viewUri(m.uri,switch(m.kind){case "video"->"video/*";case "voice"->"audio/*";default->"image/*";});
            case "Use as cover" -> change(()->repo().cover(m.experienceId,m.id));
            default -> confirm("Remove this memory?","The note or attachment link will be removed. The original media file stays on the device.","Remove",()->change(()->repo().removeItem(m.id)));
        }});
    }
    private void viewUri(String value,String mime) {
        if(value==null)return;Uri uri=Uri.parse(value);
        work(()->{try(android.os.ParcelFileDescriptor file=app.getContentResolver().openFileDescriptor(uri,"r")){return file!=null;}catch(Exception e){return false;}},ok->{
            if(!ok){notice("This file is unavailable. Choose it again or remove its link.");return;}
            if ("audio/*".equals(mime) || "video/*".equals(mime)) {
                PlaybackDialog.open(this, uri, "audio/*".equals(mime));
                return;
            }
            try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(ActivityNotFoundException e){notice("No app is available to open this media.");}
        });
    }
    void resetPage(){state.putInt("offset",0);state.remove("entryPages");changed();}
}
