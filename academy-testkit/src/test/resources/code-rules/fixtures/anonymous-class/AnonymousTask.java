package fixtures;

/** Returns a task written as an anonymous class. */
class AnonymousTask {

    Runnable task() {
        return new Runnable() {
            @Override
            public void run() {
                Thread.onSpinWait();
            }
        };
    }
}
