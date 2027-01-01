package fixtures;

/** Rounds prices with static methods only, yet anyone can extend it or make one. */
class PriceRounding {

    static long rounded(double price) {
        return Math.round(price);
    }
}
