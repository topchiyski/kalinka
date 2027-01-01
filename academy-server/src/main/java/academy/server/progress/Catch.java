package academy.server.progress;

/** Planted bugs caught out of those run: a count, never a percentage, so nothing is divided by zero. */
public record Catch(int caught, int total) {

    static final Catch NONE = new Catch(0, 0);

    public Catch {
        if (caught < 0 || total < caught) {
            throw new IllegalArgumentException("caught must be from 0 to total, was " + caught + " of " + total);
        }
    }

    Catch plus(Catch other) {
        return new Catch(caught + other.caught, total + other.total);
    }
}
