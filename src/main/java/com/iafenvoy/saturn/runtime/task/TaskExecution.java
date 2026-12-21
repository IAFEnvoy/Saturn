package com.iafenvoy.saturn.runtime.task;

/** A single scheduled execution. Its owner drives all callbacks on the server thread. */
@FunctionalInterface
public interface TaskExecution {
    Step tick(long gameTime);

    default boolean valid() {
        return true;
    }

    /** An execution that is not ready does not preempt another execution. This query must not spend resources. */
    default boolean ready() {
        return true;
    }

    default boolean interruptible() {
        return true;
    }

    default void started(boolean resuming) {
    }

    default void paused() {
    }

    default void stopped(End reason) {
    }

    enum Step {
        RUNNING, COMPLETE, FAILED
    }

    enum End {
        COMPLETE, CANCELLED, INTERRUPTED, INVALID, TIMED_OUT, FAILED
    }
}
