package academy.junit.archfixture;

/** Breaks TEST-CONDITION-ARCHITECTURE-17: loads a class by its name, and no exception line allows it. Never run. */
public class LoadsAClassByName {

    Class<?> theShelf() throws ClassNotFoundException {
        return Class.forName("academy.shelf.Shelf");
    }
}
