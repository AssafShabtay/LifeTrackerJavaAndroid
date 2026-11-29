package com.trace.memory;

import com.trace.memory.engine.EpisodeGrouper;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EpisodeGrouperTest {
    private EpisodeGrouper.Observation visit(long minute,long duration,double latitude) {
        EpisodeGrouper.Observation o=new EpisodeGrouper.Observation();o.start=minute*60000;o.end=(minute+duration)*60000;
        o.lat=latitude;o.lng=2.0;o.id=minute;return o;
    }
    @Test public void groupsArrivalWalkAndVisitUsingEvidence() {
        EpisodeGrouper.Observation walk=visit(10,8,1);walk.moving=true;walk.activity="Walking";
        EpisodeGrouper.Observation place=visit(19,45,1.001);place.name="Museum";
        List<EpisodeGrouper.Episode> episodes=EpisodeGrouper.group(Arrays.asList(place,walk),new EpisodeGrouper.Rules());
        assertEquals(1,episodes.size());assertEquals("Museum",episodes.get(0).title);assertEquals(2,episodes.get(0).records.size());
    }
    @Test public void separatesDistantVisitsAndSkipsTransientFixes() {
        List<EpisodeGrouper.Episode> episodes=EpisodeGrouper.group(Arrays.asList(visit(1,10,1),visit(15,10,2),visit(200,1,3)),new EpisodeGrouper.Rules());
        assertEquals(2,episodes.size());
    }
    @Test public void missingCoordinatesDoNotIdentifyAPlace() {
        EpisodeGrouper.Observation a=visit(1,10,1),b=visit(12,15,1);a.lat=null;b.lat=null;
        assertEquals(2,EpisodeGrouper.group(Arrays.asList(a,b),new EpisodeGrouper.Rules()).size());
    }
}
