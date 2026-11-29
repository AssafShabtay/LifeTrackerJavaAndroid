package com.trace.memory;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.MainActivity;
import com.trace.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class JournalNavigationTest {
    private static void awaitText(String value) throws InterruptedException {
        long deadline=android.os.SystemClock.elapsedRealtime()+8000;
        while(true) {
            try {onView(withText(value)).check(matches(isDisplayed()));return;}
            catch(androidx.test.espresso.NoMatchingViewException e) {
                if(android.os.SystemClock.elapsedRealtime()>=deadline) throw e;
                Thread.sleep(100);
            }
        }
    }
    @Test public void captureNoteAndRestoreItsPage() throws Exception {
        String name="Journal test "+java.util.UUID.randomUUID();
        try(ActivityScenario<MainActivity> activity=ActivityScenario.launch(MainActivity.class)) {
            awaitText("Today, so far.");
            onView(withText("＋  Add memory")).perform(click());
            onView(withText("Write a note")).perform(click());
            awaitText("Write a memory");
            onView(withId(R.id.jf_title)).perform(replaceText(name),closeSoftKeyboard());
            onView(withId(R.id.jf_body)).perform(replaceText("An instrumented memory"),closeSoftKeyboard());
            onView(withText("Save")).perform(click());
            awaitText(name);
            activity.recreate();
            awaitText(name);
            onView(withId(R.id.journal_timeline)).perform(click());
            awaitText("Full Day");
            onView(withId(R.id.journal_today)).perform(click());
            awaitText(name);
            onView(withId(R.id.journal_explore)).perform(click());
            awaitText("Search your memories");onView(withText("Search your memories")).perform(click());
            onView(withId(R.id.jf_title)).perform(replaceText(name),closeSoftKeyboard());onView(withText("Apply")).perform(click());
            awaitText("Search the archive.");
            onView(withId(R.id.journal_you)).perform(click());awaitText("Archive name");
        } finally {
            com.trace.data.db.ActivityDatabase db=com.trace.data.db.ActivityDatabase.getDatabase(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext());
            db.runInTransaction(()->new com.trace.memory.data.JournalSql(db).execute("DELETE FROM experiences WHERE source='manual' AND title=?",name));
        }
    }

    @Test public void createsATravelJournalFromExplore() throws Exception {
        String name="Travel test "+java.util.UUID.randomUUID();
        try(ActivityScenario<MainActivity> activity=ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.journal_explore)).perform(click());awaitText("Trips");
            onView(withText("Trips")).perform(click());awaitText("＋  Create a trip");
            onView(withText("＋  Create a trip")).perform(click());
            onView(withId(R.id.jf_title)).perform(replaceText(name),closeSoftKeyboard());
            onView(withId(R.id.jf_place)).perform(replaceText("A destination from the test"),closeSoftKeyboard());
            onView(withText("Save")).perform(click());awaitText(name);
            activity.recreate();awaitText(name);
        } finally {
            com.trace.data.db.ActivityDatabase db=com.trace.data.db.ActivityDatabase.getDatabase(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext());
            db.runInTransaction(()->new com.trace.memory.data.JournalSql(db).execute("DELETE FROM trips WHERE title=?",name));
        }
    }
}
