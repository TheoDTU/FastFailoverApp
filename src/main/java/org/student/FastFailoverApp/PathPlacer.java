package org.student.FastFailoverApp;

import org.onosproject.net.DeviceId;
import org.onosproject.net.HostId;
import org.onosproject.net.flow.FlowRule;
import org.onosproject.net.flow.FlowRuleOperation;
import org.onosproject.net.flow.FlowRuleOperations;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

public class PathPlacer implements Task{

    private boolean run = true;
    private final NetworkSurvivabilityTask networkSurvivabilityTask;

    @Override
    public void shutdown() {
        run = false;
    }

    public PathPlacer(NetworkSurvivabilityTask networkSurvivabilityTask) {
        this.networkSurvivabilityTask = networkSurvivabilityTask;
    }

    @Override
    public void run() {
        while(run){
            dowork();
            this.networkSurvivabilityTask.log.info("flows placed in network");
            try{
                sleep();
            } catch (InterruptedException e){
                stackTraceLogger(e);
                break;
            }

        }
    }

    private void dowork() {

        for(Map.Entry<DeviceId, List<FlowRule>> entry : this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.entrySet()){
            for(FlowRule flow: entry.getValue()){
                this.networkSurvivabilityTask.flowruleService.applyFlowRules(flow);
                this.networkSurvivabilityTask.log.info("applied flowrule to device");
            }

        }

    }


    private void sleep() throws InterruptedException {
        Thread.sleep(this.networkSurvivabilityTask.PathCheckInterval);
    }


    private void stackTraceLogger(InterruptedException e) {
        StringWriter stack = new StringWriter();
        PrintWriter print = new PrintWriter(stack);
        e.printStackTrace(print);
        networkSurvivabilityTask.log.error("something went wrong in the pathPusher, here is the stacktrace: {}", stack.toString());
    }
}
