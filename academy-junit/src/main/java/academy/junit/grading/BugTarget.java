package academy.junit.grading;

import java.util.List;

/**
 * The one seam between the grading engine and the system under test (TEST-CONDITION-ARCHITECTURE-09).
 * It lists the planted bugs, resets the data and selects a bug; a new kind of target is a new class behind this
 * interface, and the grading logic does not change.
 */
interface BugTarget {

    /** The planted bugs of an item, in catalog order; empty when the item has none. */
    List<PlantedBug> bugsOf(String item);

    /** Restores the seed data (FUNCTIONAL-REQUIREMENT-15). */
    void reset();

    /** Makes every request of this JVM select the bug, which must come from {@link #bugsOf}. */
    void select(PlantedBug bug);

    /** Back to the bug-free Shelf. */
    void clearSelection();
}
