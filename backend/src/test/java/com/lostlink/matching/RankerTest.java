package com.lostlink.matching;

import static com.lostlink.item.Reports.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RankerTest {
    private final Ranker ranker = new Ranker(new RankingPolicy(.4,.25,.15,.1,.1,5,7,.48,10,50));

    private Item item(Kind kind, String brand, Instant time) {
        return new Item(UUID.randomUUID(),false,kind,"ACTIVE","Bag","Bags","","description",brand,
                "","","","Plaza",0,0,time,Instant.EPOCH,0,List.of(),null);
    }

    @Test
    void normalizesAvailableWeightsAndIgnoresAbsentAttributes() {
        var lost = item(Kind.LOST,"Acme",null);
        var found = item(Kind.FOUND,"",null);
        var result = ranker.compare(lost,found,null,.8,null);
        assertEquals((.25*.8+.1)/.35,result.score(),1e-9);
        assertNull(result.components().image());
        assertEquals(0,result.weights().image());
        assertEquals(1,result.components().attributes());
        assertEquals(1,result.weights().text()+result.weights().attributes(),1e-9);
    }

    @Test
    void comparesInEitherDirectionAndPenalizesInvertedDates() {
        var lost = item(Kind.LOST,"A-CME",Instant.EPOCH);
        var found = item(Kind.FOUND,"acme",Instant.EPOCH.plusSeconds(86400));
        var earlier = item(Kind.FOUND,"acme",Instant.EPOCH.minusSeconds(86400));
        var good = ranker.compare(lost,found,1.00001,.9,1.0);
        assertEquals(good,ranker.compare(found,lost,1.00001,.9,1.0));
        assertEquals(1,good.components().attributes());
        assertEquals(1,good.components().image());
        assertTrue(good.score() > ranker.compare(lost,earlier,1.0,.9,1.0).score());
        assertTrue(good.score() > ranker.compare(lost,found,-.5,.1,100.0).score());
        assertThrows(IllegalArgumentException.class, () -> ranker.compare(found,earlier,.5,.5,null));
    }
}
