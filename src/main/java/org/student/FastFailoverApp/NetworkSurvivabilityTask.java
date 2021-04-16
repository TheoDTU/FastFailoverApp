/*
 * Copyright 2021-present Open Networking Foundation
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.student.FastFailoverApp;

import org.onlab.util.Tools;
import org.onosproject.cfg.ComponentConfigService;
import org.onosproject.core.ApplicationId;
import org.onosproject.core.CoreService;
import org.onosproject.net.device.DeviceService;
import org.onosproject.net.flow.FlowRuleService;
import org.onosproject.net.host.HostService;
import org.onosproject.net.link.LinkService;
import org.onosproject.net.packet.PacketService;
import org.onosproject.net.topology.PathService;
import org.onosproject.net.topology.TopologyService;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Dictionary;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.student.FastFailoverApp.Options.*;

/**
 * Skeletal ONOS application component.
 */
@Component(immediate = true,
           service = {NetworkSurvivabilityService.class},
           property = {
                   REDUNDANT_PATH_COUNT+ "=" + DEFAULT_REDUNDANT_PATH_COUNT,
                   PATH_CHECK_INTERVAL + "=" + DEFAULT_PATH_CHECK_INTERVAL,
                   BACKUP_PATH_LIFETIME + "=" + DEFAULT_BACKUP_PATH_LIFETIME
           })

public class NetworkSurvivabilityTask implements NetworkSurvivabilityService {


    private ApplicationId applicationId;
    private PathPlanner pathPlanner;
    private PathController pathController;
    private PathPlacer pathPlacer;
    private TopUpdateReceiver topUpdateReceiver;
    private ExecutorService threadWorker;
    private int RedundantPathCount = DEFAULT_REDUNDANT_PATH_COUNT;
    private int PathCheckInterval = DEFAULT_PATH_CHECK_INTERVAL;
    private int BackupPathLifetime = DEFAULT_BACKUP_PATH_LIFETIME;



    private final Logger log = LoggerFactory.getLogger(getClass());

    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected ComponentConfigService cfgService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected CoreService coreService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected DeviceService deviceService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected LinkService linkService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected PacketService packetService;
    @Reference(cardinality  = ReferenceCardinality.MANDATORY)
    protected HostService hostService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected FlowRuleService flowruleService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected PathService pathService;
    @Reference(cardinality = ReferenceCardinality.MANDATORY)
    protected TopologyService topologyService;



    @Activate
    protected void activate(ComponentContext context) {
        log.info("Initiating Monitoring Service");
        coreInit(context);
        log.info("initialisation success");

        log.info("starting {}", applicationId);
        workerInit();
        log.info("successfully started, {}", applicationId);
        
    }

    @Deactivate
    protected void deactivate() {
        log.info("stopping {}", applicationId);
        taskStopper();
        unRegisterProperties();
        log.info("{} stopped successfully", applicationId);
    }

    @Modified
    public void modified(ComponentContext context) {
        Dictionary<?, ?> properties = context.getProperties();

        BackupPathLifetime = Tools.getIntegerProperty(properties, BACKUP_PATH_LIFETIME, DEFAULT_BACKUP_PATH_LIFETIME);
        log.info("Reconfigured: Backup path lifetime is set to {} ms", BackupPathLifetime);

        PathCheckInterval = Tools.getIntegerProperty(properties, PATH_CHECK_INTERVAL, DEFAULT_PATH_CHECK_INTERVAL);
        log.info("Reconfigured: Interval to check backup paths is set to {} ms", PathCheckInterval);

        RedundantPathCount = Tools.getIntegerProperty(properties, REDUNDANT_PATH_COUNT, DEFAULT_REDUNDANT_PATH_COUNT);
        log.info("Reconfigured: Redundant path count is set to {}", RedundantPathCount);
    }

    private ApplicationId getApplicationId() {
        return coreService.registerApplication("org.student.MonitoringApp");
    }

    private void workerInit() {
        TaskStarter();
        threadInit();
    }

    private void threadInit() {
        threadWorker = Executors.newCachedThreadPool();
        threadWorker.submit(topUpdateReceiver);
        threadWorker.submit(pathPlanner);
        threadWorker.submit(pathController);
        threadWorker.submit(pathPlacer);
    }

    private void TaskStarter() {
        topUpdateReceiver = new TopUpdateReceiver(this);
        pathPlanner = new PathPlanner(this);
        pathController = new PathController(this);
        pathPlacer = new PathPlacer(this);

        pushPacketRequest();
    }



    private void workerShutdown() {
        pathController.shutdown();
        pathPlacer.shutdown();
        threadWorker.shutdown();
        threadPoolTermination();
    }

    private void taskStopper() {
        workerShutdown();
        PushPacketCancel();
    }

    private void coreInit(ComponentContext context) {
        registerProperties();

        modified(context);

        applicationId = getApplicationId();
    }

    private void pushPacketRequest() {
        /**
         * packetService.requestPackets(trafficSelector, PacketPriority.HIGH, applicationId);
         */
            }

    private void PushPacketCancel() {

        /**
         * packetService.cancelPackets(trafficSelector, PacketPriority.HIGH, applicationId);
         */
    }

    private void threadPoolTermination() {
        try {
            log.info("awaiting threadpool termination");
            threadWorker.awaitTermination(3, TimeUnit.SECONDS);
            log.info("threadpool termination successful");
        } catch (InterruptedException e) {
            e.printStackTrace();
            log.info("threadpool termination timeout");
        }
    }



    private void registerProperties() {
        cfgService.registerProperties(getClass());
    }

    private void unRegisterProperties() {
        cfgService.unregisterProperties(getClass(), false);
    }


    @Override
    public void checkPaths() {

    }


}
