package org.student.FastFailoverApp;

import java.io.PrintWriter;
import java.io.StringWriter;

public class TopUpdateReceiver implements Task{

    private boolean run = true;
    private final NetworkSurvivabilityTask networkSurvivabilityTask;

    public TopUpdateReceiver(NetworkSurvivabilityTask networkSurvivabilityTask) {
        this.networkSurvivabilityTask = networkSurvivabilityTask;
    }

    @Override
    public void shutdown() {
        run = false;
    }

    @Override
    public void run() {
        while(run){
            dowork();
            try{
                sleep();
            } catch (InterruptedException e){
                stackTraceLogger(e);
                break;
            }

        }
    }

    private void dowork() {


    }


    private void sleep() throws InterruptedException {
        Thread.sleep(this.networkSurvivabilityTask.PathCheckInterval);
    }


    private void stackTraceLogger(InterruptedException e) {
        StringWriter stack = new StringWriter();
        PrintWriter print = new PrintWriter(stack);
        e.printStackTrace(print);
        networkSurvivabilityTask.log.error("something went wrong in the topology update handler, here is the stacktrace: {}", stack.toString());
    }
}
