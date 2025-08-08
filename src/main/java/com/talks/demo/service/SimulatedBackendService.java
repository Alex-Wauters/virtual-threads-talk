package com.talks.demo.service;

import com.talks.demo.util.ContextHolder;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * Service that simulates slow backend operations for demo purposes.
 */
@ApplicationScoped
public class SimulatedBackendService {

    private final ContextHolder contextHolder;

    public SimulatedBackendService(ContextHolder contextHolder) {this.contextHolder = contextHolder;}

    /**
     * Simulates a blocking database operation with artificial delay.
     */
    public String performBlockingOperation() {
        try {
            Thread.sleep(200);
            return "Data from blocking operation on thread: " + Thread.currentThread().getName() + " with user " + contextHolder.getRequestContext().userId();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Operation interrupted";
        }
    }

    /**
     * Reactive version using Mutiny.
     */
    public Uni<String> performReactiveOperation() {
        return Uni.createFrom().item("hi")
            .onItem().delayIt().by(Duration.ofMillis(200))
            .replaceWith("Data from reactive operation on thread: " + Thread.currentThread().getName());
    }

    /**
     * CompletableFuture version for virtual threads.
     */
    public CompletableFuture<String> performAsyncOperation() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Thread.sleep(200);
                return "Data from async operation on thread: " + Thread.currentThread().getName();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "Operation interrupted";
            }
        });
    }
}
