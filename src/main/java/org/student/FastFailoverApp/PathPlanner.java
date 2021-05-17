package org.student.FastFailoverApp;

import org.onlab.packet.IpAddress;
import org.onlab.packet.MacAddress;
import org.onosproject.core.GroupId;
import org.onosproject.net.*;
import org.onosproject.net.flow.*;
import org.onosproject.net.flow.instructions.Instructions;
import org.onosproject.net.group.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import static org.onosproject.net.group.GroupDescription.Type.FAILOVER;

public class PathPlanner implements Task {

    private final NetworkSurvivabilityTask networkSurvivabilityTask;
    private boolean run = true;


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
        this.networkSurvivabilityTask.flowRuleToInstallByDeviceId = new ConcurrentHashMap<>();
        this.networkSurvivabilityTask.groupDescriptions = new ArrayList<>();
        this.networkSurvivabilityTask.log.info("hashmaps reset");
        this.buildRedundantPathSets();
        this.networkSurvivabilityTask.log.info("Redundant Pathsets Built");
        this.buildFlowRuleByDevice();
        this.networkSurvivabilityTask.log.info("Flowrules done");
        this.networkSurvivabilityTask.log.info("going to link the hosts now");
        this.linkhost();
        this.networkSurvivabilityTask.log.info("hosts linked (hopefully)");
        this.networkSurvivabilityTask.log.info("work done, sleeping");

    }

    private void linkhost() {
        Iterable<Host> hosts = this.networkSurvivabilityTask.hostService.getHosts();
        FlowRuleOperations.Builder op = FlowRuleOperations.builder();
        for (Host host : hosts) {

            DeviceId switchId = host.location().deviceId();
            PortNumber port = host.location().port();
            MacAddress macAddress = host.mac();
            List<IpAddress> ipAddresses = new ArrayList<>(host.ipAddresses());
            this.networkSurvivabilityTask.log.info("calculating selector to link host");
            List<TrafficSelector> selectors = new ArrayList<>();
            for (IpAddress iP : ipAddresses) {
                TrafficSelector selector = DefaultTrafficSelector.builder().matchIPDst(iP.toIpPrefix()).build();
                selectors.add(selector);
            }
            TrafficSelector macselector = DefaultTrafficSelector.builder().matchEthDst(macAddress).build();
            selectors.add(macselector);

            this.networkSurvivabilityTask.log.info("calculated selector to link host");

            this.networkSurvivabilityTask.log.info("calculating policy to link host");
            TrafficTreatment policy = DefaultTrafficTreatment.builder().setOutput(port).build();
            this.networkSurvivabilityTask.log.info("calculated policy to link host");
            if (!selectors.isEmpty()) {
                for (TrafficSelector selector : selectors) {

                    this.networkSurvivabilityTask.log.info("calculating flowrules to link host");
                    FlowRule hostLink = DefaultFlowRule.builder()
                            .withSelector(selector)
                            .withTreatment(policy)
                            .withPriority(5000)
                            .makeTemporary((this.networkSurvivabilityTask.BackupPathLifetime) / 1000)
                            .forDevice(switchId)
                            .fromApp(this.networkSurvivabilityTask.applicationId)
                            .build();
                    this.networkSurvivabilityTask.log.info("built flowrule to link host");
                    this.networkSurvivabilityTask.log.info("adding flowrule to batch operation");
                    op.add(hostLink);
                }
            }


            this.networkSurvivabilityTask.log.info("Flowrule Added to batch operation");

        }
        this.networkSurvivabilityTask.flowruleService.apply(op.build());
        this.networkSurvivabilityTask.log.info("Flowrules to link hosts, added");

    }


    private void buildFlowRuleByDevice() {
        this.networkSurvivabilityTask.log.info("computing flows to place in network");
        for (Map.Entry<HostId, RedudantPathSet> entry : networkSurvivabilityTask.srcToDSTbyHostID.entrySet()) {
            ConcurrentHashMap<DeviceId, List<Path>> paths = entry.getValue().DSTRedundantPathSets;

            List<HostId> destinations = entry.getValue().getDestinationHosts();
            Random rand = new Random();

            for (HostId dst : destinations) {

                ConcurrentHashMap<DeviceId, TrafficTreatment> policyPerDevice = new ConcurrentHashMap<>();
                ConcurrentHashMap<DeviceId, List<PortNumber>> portsInUsePerDevice = new ConcurrentHashMap<>();
                Host host = networkSurvivabilityTask.hostService.getHost(dst);
                MacAddress dstMac = dst.mac();
                List<IpAddress> dstIPs = new ArrayList<>(host.ipAddresses());
                this.networkSurvivabilityTask.log.info("Setting up trafficSelector");
                List<TrafficSelector> tempselectors = getTrafficSelectors(dstMac, dstIPs);
                this.networkSurvivabilityTask.log.info("Trafficselector Done");


                List<Path> pathSet = paths.get(this.networkSurvivabilityTask.hostService.getHost(dst).location().deviceId());
                for (Path path : pathSet) {
                    this.networkSurvivabilityTask.log.info("Calculating TrafficTreatment the ports in use for this path");
                    List<Link> links = path.links();
                    for (Link link : links) {
                        PortNumber output = link.src().port();
                        DeviceId deviceIdForPort = link.src().deviceId();
                        if (!portsInUsePerDevice.containsKey(deviceIdForPort)) {
                            this.networkSurvivabilityTask.log.info("unknown deviceId, creating entry for the ports in use in this device");
                            portsInUsePerDevice.put(deviceIdForPort, new ArrayList<>());
                        }
                        portsInUsePerDevice.get(deviceIdForPort).add(output);
                        this.networkSurvivabilityTask.log.info("adding portnumber to list of ports in use in device");

                    }
                }

                for(Map.Entry<DeviceId, List<PortNumber>> Entry : portsInUsePerDevice.entrySet()){

                    int id = rand.nextInt(Integer.MAX_VALUE);
                    byte[] cookietemp = ByteBuffer.allocate(4).putInt(id).array();
                    GroupKey cookie = new DefaultGroupKey(cookietemp);
                    GroupId groupId = new GroupId(id);
                    List<GroupBucket> groupBuckets = new ArrayList<>();
                    for(PortNumber port : Entry.getValue()){
                        TrafficTreatment policy = DefaultTrafficTreatment.builder().setOutput(port).build();
                        GroupBucket bucket = DefaultGroupBucket.createFailoverGroupBucket(policy,port,groupId);
                        groupBuckets.add(bucket);
                    }

                    GroupDescription groupDescription = new DefaultGroupDescription(Entry.getKey(),
                            FAILOVER,
                            new GroupBuckets(groupBuckets),
                            cookie,
                            id,
                            this.networkSurvivabilityTask.applicationId);
                    this.networkSurvivabilityTask.groupDescriptions.add(groupDescription);

                    TrafficTreatment policy = DefaultTrafficTreatment.builder().add(Instructions.createGroup(groupId)).build();
                    policyPerDevice.put(Entry.getKey(), policy);


                }

                for (TrafficSelector selector : tempselectors) {
                    this.networkSurvivabilityTask.log.info("creatingFlowrule for trafficselectors");
                    for (Map.Entry<DeviceId, TrafficTreatment> devicePolicy : policyPerDevice.entrySet()) {
                        DeviceId id = devicePolicy.getKey();
                        FlowRule rule = DefaultFlowRule.builder()
                                .withPriority(1000)
                                .withSelector(selector)
                                .withTreatment(policyPerDevice.get(id))
                                .fromApp(this.networkSurvivabilityTask.applicationId)
                                .makeTemporary((this.networkSurvivabilityTask.BackupPathLifetime) / 1000)
                                .withHardTimeout((this.networkSurvivabilityTask.BackupPathLifetime) / 1000)
                                .forTable(0)
                                .forDevice(id)
                                .build();
                        this.networkSurvivabilityTask.log.info("flowrule calculated");
                        if (!this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.containsKey(id)) {
                            this.networkSurvivabilityTask.log.info("unknown deviceId, initiating new entry in hashmap for device");
                            this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.put(id, new ArrayList<>());
                        }
                        this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.get(id).add(rule);
                        this.networkSurvivabilityTask.log.info("inserting flowrules into hashmap for device");

                    }
                }




                this.networkSurvivabilityTask.log.info("flowrules for destination computed");
            }
        }
        for (GroupDescription group: this.networkSurvivabilityTask.groupDescriptions){
            this.networkSurvivabilityTask.groupService.purgeGroupEntries(group.deviceId());
            this.networkSurvivabilityTask.groupService.addGroup(group);

        }
        this.networkSurvivabilityTask.log.info("flows to place in network computed");
        for (Map.Entry<DeviceId, List<FlowRule>> entry : this.networkSurvivabilityTask.flowRuleToInstallByDeviceId.entrySet()) {
            FlowRuleOperations.Builder op = FlowRuleOperations.builder();
            for (FlowRule flow : entry.getValue()) {
                op.add(flow);
            }
            this.networkSurvivabilityTask.flowruleService.apply(op.build());
            this.networkSurvivabilityTask.log.info("placed flow in device");

        }

        this.networkSurvivabilityTask.log.info("flows placed in network");


    }

    private List<TrafficSelector> getTrafficSelectors(MacAddress dstMac, List<IpAddress> dstIPs) {
        List<TrafficSelector> tempselectors = new ArrayList<>();

        for (IpAddress dstIP : dstIPs) {
            TrafficSelector selector = DefaultTrafficSelector.builder().matchIPDst(dstIP.toIpPrefix()).build();
            tempselectors.add(selector);
        }
        TrafficSelector selector = DefaultTrafficSelector.builder().matchEthDst(dstMac).build();
        tempselectors.add(selector);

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
