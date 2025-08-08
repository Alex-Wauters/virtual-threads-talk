package com.talks.demo.resources;

import com.talks.demo.service.SimulatedBackendService;
import com.talks.demo.util.ContextHolder;
import com.talks.demo.util.RequestContext;

import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriInfo;

import org.jboss.logging.Logger;
import org.jboss.logging.MDC;

import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

@Path("/vthread")
@RequestScoped
public class VirtualThreadResource {

    private static final Logger LOG = Logger.getLogger(VirtualThreadResource.class);
    private final RequestContext requestContext;
    private final ContextHolder contextHolder;

    @Inject
    SimulatedBackendService service;

    public VirtualThreadResource(RequestContext requestContext, ContextHolder contextHolder) {
        this.requestContext = requestContext;
        this.contextHolder = contextHolder;
    }

    @GET
    @Path("/fireforget")
    @Produces(MediaType.TEXT_PLAIN)
    @RunOnVirtualThread
    public String explicitVirtualThreadEndpoint() throws InterruptedException {
        LOG.infof("Starting explicit virtual thread on: %s", Thread.currentThread().getName());
        MDC.put("traceId", "explicit-vthread-trace-%d".formatted(System.currentTimeMillis()));
        requestContext.setContext("MARIO!");
        LOG.infof("User in request context bean: %s", requestContext.getContextData().userId());

        Thread vthread = Thread.ofVirtual()
            .start(() -> {
                try {
                    LOG.infof("The user is %s", contextHolder.getRequestContext().userId());
                    Thread.sleep(10000);
                    LOG.info("Ran code in virtual thread after 10 seconds");
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });

        // vthread.join();
        return "returning immediately";
    }

    /**
     * Endpoint using StructuredTaskScope to launch multiple virtual threads.
     */
    @GET
    @Path("/structured")
    @Produces(MediaType.TEXT_PLAIN)
    public String structuredVirtualThreadEndpoint() throws ExecutionException, InterruptedException {
        LOG.info("Starting structured task scope on: " + Thread.currentThread().getName());
        MDC.put("traceId", "structured-vthread-trace-" + System.currentTimeMillis());
        requestContext.setContext("MARIO!");

        try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
            var task1 = scope.fork(() -> {
                LOG.infof("Subtask 1 running on: %s with user: %s", Thread.currentThread().getName(), contextHolder.getRequestContext().userId());

                return service.performBlockingOperation();
            });

            var task2 = scope.fork(() -> {
                LOG.infof("Subtask 1 running on: %s with user: %s", Thread.currentThread().getName(), contextHolder.getRequestContext().userId());
                return "Result from subtask 2";
            });

            scope.join();
            // scope.joinUntil(Instant.now().plusSeconds(30));
            scope.throwIfFailed();

            return "STRUCTURED-TASK-SCOPE results:\n1: %s\n2: %s\nMain thread MDC traceId: %s".formatted(
                task1.get(),
                task2.get(),
                MDC.get("traceId")
            );
        }
    }

    @GET
    @Path("/scoped")
    @Produces(MediaType.TEXT_PLAIN)
    public String scopedValues() throws Exception {
        MDC.put("traceId", "structured-vthread-trace-" + System.currentTimeMillis());
        requestContext.setContext("MARIO!");

        return ScopedValue.callWhere(
            contextHolder.SCOPED_CONTEXT, contextHolder.getRequestContext(),
            () -> {
                try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
                    var task1 = scope.fork(() -> {
                        LOG.infof("Subtask 1 running on: %s with user: %s", Thread.currentThread().getName(), contextHolder.getRequestContext().userId());
                        return service.performBlockingOperation();
                    });

                    var task2 = scope.fork(() -> {
                        LOG.infof("Subtask 2 running on: %s with user: %s", Thread.currentThread().getName(), contextHolder.getRequestContext().userId());
                        return "Result from subtask 2";
                    });

                    scope.join();
                    // scope.joinUntil(Instant.now().plusSeconds(30));
                    scope.throwIfFailed();

                    return "STRUCTURED-TASK-SCOPE results:\n1: %s\n2: %s\nMain thread MDC traceId: %s".formatted(
                        task1.get(),
                        task2.get(),
                        MDC.get("traceId")
                    );
                }
            }
        );
    }
}
