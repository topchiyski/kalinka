package fixtures;

/** Shows a failure by printing its stack trace. */
class PrintsAStackTrace {

    void show(RuntimeException failure) {
        failure.printStackTrace();
    }
}
