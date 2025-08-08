package com.talks.demo.resources;

import com.talks.demo.util.RequestContext;

import io.quarkus.arc.Arc;
import io.smallrye.context.SmallRyeManagedExecutor;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Resource demonstrating context propagation issues with virtual threads and solutions.
 */
@Path("/context")
@RequestScoped
public class ContextPropagationResource {

    private static final Logger LOG = Logger.getLogger(ContextPropagationResource.class);
    private final RequestContext requestContext;

    public ContextPropagationResource(RequestContext requestContext) {this.requestContext = requestContext;}

    @PostConstruct
    void init() {
    }

    /**
     * Demonstrates how virtual threads don't propagate RequestScoped context by default.
     */
    @GET
    @Path("/broken")
    @Produces(MediaType.TEXT_PLAIN)
    public CompletableFuture<String> brokenContextPropagation() {
        MDC.put("traceId", "original-trace-" + System.currentTimeMillis());
        requestContext.setContext("MARIO!");
        LOG.info("Starting request with trace context: " + MDC.get("traceId"));
        LOG.info("User in request context bean: " + requestContext.getContextData().userId());

        return CompletableFuture.supplyAsync(() -> {
            var traceId = MDC.get("traceId");

            LOG.info("Inside virtual thread: " + Thread.currentThread().getName());
            LOG.info("MDC trace context (should be lost): " + traceId);
            LOG.info("User in request context bean: " + requestContext.getContextData().userId());

            return "OK";
        });
    }

    @GET
    @Path("/virtual-fixed")
    @Produces(MediaType.TEXT_PLAIN)
    public CompletableFuture<String> fixedContextPropagation() {
        MDC.put("traceId", "original-trace-" + System.currentTimeMillis());
        requestContext.setContext("MARIO!");
        LOG.info("Starting request with trace context: " + MDC.get("traceId"));
        LOG.info("User in request context bean: " + requestContext.getContextData().userId());

        return CompletableFuture.supplyAsync(() -> {
            var traceId = MDC.get("traceId");

            LOG.info("Inside virtual thread: " + Thread.currentThread().getName());
            LOG.info("MDC trace context (should be lost): " + traceId);
            LOG.info("User in request context bean: " + requestContext.getContextData().userId());

            return "Context propagation check:\n" +
                "- Thread: " + Thread.currentThread().getName() + "\n" +
                "- MDC trace context: " + (traceId != null ? traceId : "LOST") + "\n" +
                "- Request context user: " + requestContext.getContextData().userId();
        });
    }
}
