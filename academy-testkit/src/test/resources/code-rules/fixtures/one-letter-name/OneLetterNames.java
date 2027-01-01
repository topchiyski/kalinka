package fixtures;

import java.util.List;

/** Sums prices with a one-letter name in each place a name is declared. */
class OneLetterNames<T> {

    private int s;

    int sum(List<Integer> p) {
        for (int i = 0; i < p.size(); i++) {
            s += p.get(i);
        }
        p.forEach(x -> s += x);
        try {
            return Math.addExact(s, 0);
        } catch (ArithmeticException e) {
            return 0;
        }
    }

    void u() {
        Object _ = s;
    }
}
