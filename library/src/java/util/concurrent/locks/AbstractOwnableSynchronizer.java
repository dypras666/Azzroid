package java.util.concurrent.locks;

public abstract class AbstractOwnableSynchronizer implements java.io.Serializable {
    private transient Thread owner;
    protected AbstractOwnableSynchronizer() { }
    protected final void setExclusiveOwnerThread(Thread t) { owner = t; }
    protected final Thread getExclusiveOwnerThread() { return owner; }
}
