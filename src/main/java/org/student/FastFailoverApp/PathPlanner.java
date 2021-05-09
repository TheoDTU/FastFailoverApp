package org.student.FastFailoverApp;

import org.onlab.packet.IpAddress;
import org.onlab.packet.MacAddress;
import org.onosproject.net.*;
import org.onosproject.net.flow.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PathPlanner implements Task {

    private boolean run = true;
    private final NetworkSurvivabilityTask networkSurvivabilityTask;

    public PathPlanner(NetworkSurvivabilityTask networkSurvivabilityTask) {
        this.networkSurvivabilityTask = networkSurvivabilityTask;
    }

    @Override
    public void shutdown() {
        run = false;
    }

    @Override
    public void run() {
        while (run) {
            dowork();
            try {
                sleep();
            } catch (InterruptedException e) {
                stackTraceLogger(e);
            }

        }
    }

    private void dowork() {
        this.networkSurvivabilityTask.log.info("doing work");
        this.networkSurvivabilityTask.srcToDSTbyHostID = new ConcurrentHashMap<>();
        this.networkSurvivabilityTask.flowRuleToInstallByDeviceId= new ConcurrentHashMap<>();
        this.buildRedundantPathSets();
        this.buildFlowRuleByDevice();
        this.networkSurvivabilityTask.log.info("work done, going to sleep");

    }


    private void buildFlowRuleByDevice() {
        this.networkSurvivabilityTask.log.info("computing flows to place in network");
        for (Map.Entry<HostId, RedudantPathSet> entry : networkSurvivabilityTask.srcToDSTbyHostID.entrySet()) {
            ConcurrentHashMap<DeviceId, List<Path>> paths = entry.getValue().DSTRedundantPathSets;
            List<HostId> destinations = entry.getValue().getDestinationHosts();


            for (HostId dst : destinations) {

                ConcurrentHashMap<DeviceId, TrafficTreatment> policyPerDevice = new ConcurrentHashMap<>();
                Host host = networkSurvivabilityTask.hostService.getHost(dst);
                MacAddress dstMac = dst.mac();
                List<IpAddress> dstIPs = new ArrayList<>(host.ipAddresses());
                List<TrafficSelector> tempselectors = getTrafficSelectors(dstMac, dstIPs);

                List<Path> pathSet = paths.get(this.networkSurvivabilityTask.hostService.getHost(dst).location().deviceId());
                for (Path path : pathSet) {
                    List<Link> links = path.links();
                    int priority = (pathSet.size() - pathSet.indexOf(path))*1000;
                    for (Link link : links) {
                        PortNumber output = link.src().port();
                        DeviceId deviceIdForTreatment = link.src().deviceId();
                        TrafficTreatment policy = DefaultTrafficTreatment.builder().setOutput(output).build();
                        policyPerDevice.put(deviceIdForTreatment, policy);
                    }

                    for (TrafficSelector selector : tempselectors) {
                        for (Map.Entry<DeviceId, TrafficTreatment> devicePolicy : policyPerDevice.entrySet()) {
                            DeviceId id = devicePolicy.getKey();
                            FlowRule rule = DefaultFlowRule.builder()
                                    .withPriority(priority)
                                    .withSelector(selector)
                                    .withTreatment(policyPerDevice.get(id))
                                    .fromApp(this.networkSurvivabilityTask.applicationId)
                                    .withHardTimeout(this.networkSurvivabilityTask.BackupPathLifetime)
                                    .forDevice(id)
                                    .build();

                            if (!this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.containsKey(id)) {
                                this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.put(id, new ArrayList<>());
                            }
                            this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.get(id).add(rule);

                        }
                    }

                }

            }
        }
        this.networkSurvivabilityTask.log.info("flows to place in network computed");
        for(Map.Entry<DeviceId, List<FlowRule>> entry : this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.entrySet()){
            FlowRuleOperations.Builder op = FlowRuleOperations.builder();
            for(FlowRule flow: entry.getValue()){
                op.add(flow);
            }
            this.networkSurvivabilityTask.flowruleService.apply(op.build());

        }
        this.networkSurvivabilityTask.log.info("flows placed in network");


    }

    private List<TrafficSelector> getTrafficSelectors(MacAddress dstMac, List<IpAddress> dstIPs) {
        List<TrafficSelector> tempselectors = new ArrayList<>();

        for (IpAddress dstIP : dstIPs) {
            TrafficSelector selector = DefaultTrafficSelector.builder().matchEthDst(dstMac).matchIPDst(dstIP.toIpPrefix()).build();
            tempselectors.add(selector);
        }
        return tempselectors;
    }


    private void buildRedundantPathSets() {
        Iterable<Host> hosts = this.networkSurvivabilityTask.hostService.getHosts();

        for (Host srcHost : hosts) {
            RedudantPathSet pathSet = new RedudantPathSet(this.networkSurvivabilityTask);

            List<HostId> destinationHosts = new ArrayList<>();
            for (Host DstHost : hosts) {
                if (!DstHost.equals(srcHost)) {
                    destinationHosts.add(DstHost.id());
                }
            }

            pathSet.setDestinationHosts(destinationHosts);
            pathSet.setSRCHostID(srcHost.id());
            pathSet.createRedundantPathSets();
            networkSurvivabilityTask.srcToDSTbyHostID.put(srcHost.id(), pathSet);

        }
    }


    private void sleep() throws InterruptedException {
        Thread.sleep(this.networkSurvivabilityTask.PathCheckInterval);
    }


    private void stackTraceLogger(InterruptedException e) {
        StringWriter stack = new StringWriter();
        PrintWriter print = new PrintWriter(stack);
        e.printStackTrace(print);
        networkSurvivabilityTask.log.error("something went wrong in the path planner, here is the stacktrace: {}", stack.toString());
    }
}
