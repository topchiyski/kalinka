package academy.junit.fixtures;

import academy.junit.Lesson;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * 25 small lesson tests for PERFORMANCE-05 (ListenerOverheadIT): the same tests run with and without the
 * listener. Each does a little work so the baseline is not zero.
 */
@TestMethodOrder(MethodOrderer.MethodName.class)
public class OverheadLessons {

    static long work(int seed) {
        long hash = seed;
        for (int step = 0; step < 1_000; step++) {
            hash = hash * 31 + step;
        }
        return hash;
    }

    @Test @Lesson("rest-assured/01-first-request/example-1") void t01() { work(1); }
    @Test @Lesson("rest-assured/01-first-request/bad-and-good-example-1") void t02() { work(2); }
    @Test @Lesson("rest-assured/01-first-request/exercise-1") void t03() { work(3); }
    @Test @Lesson("rest-assured/01-first-request/solution-1") void t04() { work(4); }
    @Test @Lesson("rest-assured/02-response-bodies/example-1") void t05() { work(5); }
    @Test @Lesson("rest-assured/02-response-bodies/example-2") void t06() { work(6); }
    @Test @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1") void t07() { work(7); }
    @Test @Lesson("rest-assured/02-response-bodies/exercise-1") void t08() { work(8); }
    @Test @Lesson("rest-assured/02-response-bodies/solution-1") void t09() { work(9); }
    @Test @Lesson("rest-assured/03-collections-and-pagination/example-1") void t10() { work(10); }
    @Test @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1") void t11() { work(11); }
    @Test @Lesson("rest-assured/03-collections-and-pagination/exercise-1") void t12() { work(12); }
    @Test @Lesson("rest-assured/03-collections-and-pagination/solution-1") void t13() { work(13); }
    @Test @Lesson("rest-assured/04-creating-resources/example-1") void t14() { work(14); }
    @Test @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1") void t15() { work(15); }
    @Test @Lesson("rest-assured/04-creating-resources/exercise-1") void t16() { work(16); }
    @Test @Lesson("rest-assured/04-creating-resources/solution-1") void t17() { work(17); }
    @Test @Lesson("rest-assured/05-negative-and-boundary-tests/example-1") void t18() { work(18); }
    @Test @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1") void t19() { work(19); }
    @Test @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1") void t20() { work(20); }
    @Test @Lesson("rest-assured/05-negative-and-boundary-tests/solution-1") void t21() { work(21); }
    @Test @Lesson("rest-assured/06-updates-deletes-and-isolation/example-1") void t22() { work(22); }
    @Test @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1") void t23() { work(23); }
    @Test @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1") void t24() { work(24); }
    @Test @Lesson("rest-assured/06-updates-deletes-and-isolation/solution-1") void t25() { work(25); }
}
