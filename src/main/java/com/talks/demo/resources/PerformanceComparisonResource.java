package com.talks.demo.resources;

import com.talks.demo.service.SimulatedBackendService;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.common.annotation.RunOnVirtualThread;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.logging.Logger;

/**
 * Resource providing endpoints for performance testing.
 */
@Path("/perf")
public class PerformanceComparisonResource {

    private static final Logger LOG = Logger.getLogger(PerformanceComparisonResource.class);

    @Inject
    SimulatedBackendService service;

    /**
     * Endpoint using pure reactive approach with Mutiny.
     */
    @GET
    @Path("/reactive")
    @Produces(MediaType.TEXT_PLAIN)
    public Uni<String> reactiveEndpoint() {
        return service.performReactiveOperation()
                .onItem().transform(result -> "REACTIVE: " + result);
    }

    /**
     * Endpoint using @Blocking annotation with reactive code.
     */
    @GET
    @Path("/blocking")
    @Produces(MediaType.TEXT_PLAIN)
    @Blocking
    public String blockingEndpoint() {
        return service.performBlockingOperation();
    }

    /**
     * Endpoint using @RunOnVirtualThread annotation.
     */
    @GET
    @Path("/virtual")
    @Produces(MediaType.TEXT_PLAIN)
    @RunOnVirtualThread
    public String virtualThreadEndpoint() {
        return service.performBlockingOperation();
    }
}
