package academy.server.ide;

/** How a launch went within the wait. */
enum LaunchOutcome {

    /** The program ended with exit code 0: the IDE that already ran opened the file. */
    OPENED,
    /** The program still runs when the wait ends: an IDE starting cold. The server never stops it. */
    STARTING,
    /** The program ended with another exit code. */
    EXIT_CODE,
    /** The program could not be started. */
    LAUNCH_ERROR
}
