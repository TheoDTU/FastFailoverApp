package org.student.FastFailoverApp;


public interface Task extends Runnable {
    /**
     * flag for thread activity
     */
    void shutdown();

}
