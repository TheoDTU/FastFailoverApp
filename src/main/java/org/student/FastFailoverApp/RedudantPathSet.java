package org.student.FastFailoverApp;

import org.onosproject.net.*;


import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;


public class RedudantPathSet {

    protected HostId SRCHostID;
    protected List<HostId> destinationHosts;
    protected ConcurrentHashMap<DeviceId, List<Path>> DSTRedundantPathSets = new ConcurrentHashMap<>();
    private final NetworkSurvivabilityTask networkSurvivabilityTask;

    public RedudantPathSet(NetworkSurvivabilityTask networkSurvivabilityTask) {
        this.networkSurvivabilityTask = networkSurvivabilityTask;
    }

    public void setSRCHostID(HostId id){
        this.SRCHostID = id;
    }
    public HostId getSrcHostID(){
        return this.SRCHostID;
    }

    public void setDestinationHosts(List<HostId> destinationHostList){
        this.destinationHosts = destinationHostList;
    }

    public List<HostId> getDestinationHosts(){
        return this.destinationHosts;
    }


    protected boolean isknownDeviceDST(HostId ID){
        for(HostId x: destinationHosts){
            if(x.equals(ID)){
                return true;
            }
        }
        return false;
    }

    protected void createRedundantPathSets(){
        Host sourceHost= this.networkSurvivabilityTask.hostService.getHost(SRCHostID);
        for(HostId DSTHost:destinationHosts){
            List<Path> pathList = new ArrayList<>();

            Host destinationHost= this.networkSurvivabilityTask.hostService.getHost(DSTHost);
            Set<DisjointPath> paths = networkSurvivabilityTask.pathService.getDisjointPaths(sourceHost.location().deviceId(), destinationHost.location().deviceId());

            Set<DisjointPath> pathArray = paths.stream().limit(Math.min(paths.size(),this.networkSurvivabilityTask.RedundantPathCount)).collect(Collectors.toSet());

            for(DisjointPath pathset : pathArray){
                pathList.add(pathset.primary());
            }
            for(DisjointPath pathset : pathArray){
                pathList.add(pathset.backup());
            }

            DSTRedundantPathSets.put(destinationHost.location().deviceId(),pathList);
        }


    }

}

