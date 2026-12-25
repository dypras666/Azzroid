package javax.xml.validation;

/** A grammar that documents can be checked against. */
public abstract class Schema {
    protected Schema() {}
    public abstract Validator newValidator();
    public abstract ValidatorHandler newValidatorHandler();
}
