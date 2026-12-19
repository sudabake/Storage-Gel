package io.github.sudabake.storagegel;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GroupCountTest {
    @Test void warnsStrictlyAfterTwentyStacks() {
        for(int limit:new int[]{1,16,64,99}) {
            assertEquals(0,StackCounts.stacks(0,limit));
            assertEquals(20,StackCounts.stacks(20L*limit,limit));
            assertEquals(21,StackCounts.stacks(20L*limit+1,limit));
        }
    }
    @Test void noOverflowNearLongMax() {
        assertEquals(Long.MAX_VALUE,StackCounts.stacks(Long.MAX_VALUE,1));
        assertEquals(1L<<57,StackCounts.stacks(Long.MAX_VALUE,64));
    }
}
