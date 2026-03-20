package ie.crepdl;

/**
 * Thrown when a CREPDL schema cannot be parsed or is structurally invalid.
 */
public class CrepdlException extends Exception {

    public CrepdlException(String message) {
        super(message);
    }

    public CrepdlException(String message, Throwable cause) {
        super(message, cause);
    }
}
