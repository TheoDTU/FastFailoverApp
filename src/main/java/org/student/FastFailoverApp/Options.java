package org.student.FastFailoverApp;

public final class Options {
    //sets the amount of redundant paths to calculate and install ontop of the reactive paths created by ONOS default behavior.

    public static final String REDUNDANT_PATH_COUNT = "RedundantPathCount";
    public static final int DEFAULT_REDUNDANT_PATH_COUNT = 2;
    //Interval with which the service checks the number of redudant paths and verifies their validity (ms)

    public static final String PATH_CHECK_INTERVAL = "PathCheckInterval";
    public static final int DEFAULT_PATH_CHECK_INTERVAL = 10*1000;


    //number of observations the average is calculated over
    public static final String BACKUP_PATH_LIFETIME = "BackupPathLifetime";
    public static final int DEFAULT_BACKUP_PATH_LIFETIME = 10*1000;




    private Options() {
    }

}
