package main

// An AI generated script for a simple load test on three types of endpoints defined in VirtualThreadResource.java
// which perform a thread.sleep of 200 ms
// The endpoints:
// - /perf/virtual - backed by virtual threads
// - /perf/blocking - synchronous code run in a quarkus worker thread, similar to JVM platform threads
// - /perf/reactive - reactive mutiny code run on the event-loop

import (
	"flag"
	"fmt"
	"io"
	"net/http"
	"os"
	"sync"
	"time"
)

const (
	BaseURL = "http://localhost:8080"
)

// Endpoints to test
var endpoints = map[string]string{
	"reactive": "/perf/reactive",
	"blocking": "/perf/blocking",
	"virtual":  "/perf/virtual",
}

// RequestResult holds the outcome of a single HTTP request.
type RequestResult struct {
	Success bool
	Latency time.Duration
	Status  int // HTTP status code
}

func main() {
	// --- 1. Test Configuration ---
	startConnsPtr := flag.Int("start", 50, "Starting number of concurrent requests for each step")
	maxConnsPtr := flag.Int("max", 1050, "Maximum number of concurrent requests to test up to")
	stepConnsPtr := flag.Int("step", 100, "How many requests to add in each iteration")
	thresholdMsPtr := flag.Int("threshold", 350, "Average latency (ms) threshold that indicates failure")
	cooldownPtr := flag.Int("cooldown", 10, "Cooldown time in seconds between endpoint tests")
	warmupPtr := flag.Bool("warmup", true, "Perform warmup requests before testing")
	flag.Parse()

	startConns := *startConnsPtr
	maxConns := *maxConnsPtr
	stepConns := *stepConnsPtr
	latencyThreshold := time.Duration(*thresholdMsPtr) * time.Millisecond
	cooldownTime := time.Duration(*cooldownPtr) * time.Second

	// --- 2. Health Check ---
	fmt.Print("Checking if Quarkus application is running at ", BaseURL, "... ")
	if !waitForHealthy(30 * time.Second) {
		fmt.Println("ERROR")
		fmt.Println("Error: Application is not running or not ready.")
		fmt.Println("Please start the Quarkus application first (e.g., 'quarkus dev').")
		os.Exit(1)
	}
	fmt.Println("OK")

	// --- 3. Warmup Phase ---
	if *warmupPtr {
		fmt.Println("\n--- Warming up application ---")
		performWarmup()
		fmt.Println("Warmup complete, waiting 10 seconds for GC...")
		time.Sleep(10 * time.Second)
	}

	// --- 4. Run Breakpoint Test for Each Endpoint ---
	fmt.Println("\n--- Starting Breakpoint Test ---")
	fmt.Printf("Finding the failure point for each endpoint (max %d connections, step %d)\n", maxConns, stepConns)
	fmt.Printf("Failure is defined as any request error OR avg. latency > %s\n\n", latencyThreshold)

	endpointOrder := []string{"blocking", "virtual", "reactive"}

	for i, name := range endpointOrder {
		path := endpoints[name]
		fmt.Printf("--- Testing Endpoint: '%s' (%d/%d) ---\n", name, i+1, len(endpointOrder))

		if !isHealthy() {
			fmt.Printf("WARNING: Application not healthy before testing %s, waiting...\n", name)
			if !waitForHealthy(60 * time.Second) {
				fmt.Printf("ERROR: Application failed to become healthy, skipping %s\n", name)
				continue
			}
		}

		findBreakpoint(name, path, startConns, maxConns, stepConns, latencyThreshold)

		// Longer cooldown between tests
		if i < len(endpointOrder)-1 {
			fmt.Printf(" -> Cooling down for %v before next test...\n", cooldownTime)

			// Force garbage collection by making some requests
			performCooldownRequests()
			time.Sleep(cooldownTime)

			// Verify application is still healthy
			if !waitForHealthy(30 * time.Second) {
				fmt.Println("WARNING: Application became unhealthy during cooldown")
			}
		}
	}

	fmt.Println("\n--- Test Complete ---")
}

// waitForHealthy waits for the application to become healthy within the timeout
func waitForHealthy(timeout time.Duration) bool {
	start := time.Now()
	for time.Since(start) < timeout {
		if isHealthy() {
			return true
		}
		time.Sleep(2 * time.Second)
	}
	return false
}

// isHealthy checks if the application is healthy
func isHealthy() bool {
	client := http.Client{Timeout: 5 * time.Second}
	resp, err := client.Get(BaseURL + "/q/dev-ui/welcome")
	if err != nil {
		return false
	}
	defer resp.Body.Close()
	return resp.StatusCode == http.StatusOK
}

// performWarmup warms up the JVM and thread pools
func performWarmup() {
	client := http.Client{Timeout: 10 * time.Second}

	// Warm up each endpoint with light load
	for name, path := range endpoints {
		fmt.Printf("  Warming up %s...", name)

		var wg sync.WaitGroup
		for i := 0; i < 20; i++ {
			wg.Add(1)
			go func() {
				defer wg.Done()
				resp, err := client.Get(BaseURL + path)
				if err == nil {
					resp.Body.Close()
				}
			}()
		}
		wg.Wait()
		fmt.Println(" done")
		time.Sleep(1 * time.Second)
	}
}

// performCooldownRequests makes light requests to help with garbage collection
func performCooldownRequests() {
	client := http.Client{Timeout: 5 * time.Second}

	// Make a few light requests to trigger cleanup
	for i := 0; i < 5; i++ {
		resp, err := client.Get(BaseURL + "/q/health/live")
		if err == nil {
			io.Copy(io.Discard, resp.Body)
			resp.Body.Close()
		}
		time.Sleep(500 * time.Millisecond)
	}
}

// findBreakpoint ramps up concurrent requests to an endpoint until it fails.
func findBreakpoint(name, path string, start, max, step int, threshold time.Duration) {
	for conns := start; conns <= max; conns += step {
		fmt.Printf("  Testing with %d concurrent connections...", conns)

		results := make(chan RequestResult, conns)
		var wg sync.WaitGroup
		wg.Add(conns)

		// Launch all goroutines for this batch
		startTime := time.Now()
		for i := 0; i < conns; i++ {
			go func() {
				defer wg.Done()
				client := http.Client{Timeout: 15 * time.Second}
				url := BaseURL + path

				reqStart := time.Now()
				resp, err := client.Get(url)
				latency := time.Since(reqStart)

				if err != nil {
					results <- RequestResult{Success: false, Latency: latency}
					return
				}
				defer resp.Body.Close()
				io.Copy(io.Discard, resp.Body) // Ensure body is read

				results <- RequestResult{
					Success: resp.StatusCode == http.StatusOK,
					Latency: latency,
					Status:  resp.StatusCode,
				}
			}()
		}

		// Wait for all requests in the batch to complete
		wg.Wait()
		close(results)
		totalTime := time.Since(startTime)

		// --- Analyze the results of the batch ---
		var successCount, failCount int
		var totalLatency time.Duration
		var statusCodes = make(map[int]int)

		for res := range results {
			statusCodes[res.Status]++
			if res.Success {
				successCount++
				totalLatency += res.Latency
			} else {
				failCount++
			}
		}

		avgLatency := time.Duration(0)
		if successCount > 0 {
			avgLatency = totalLatency / time.Duration(successCount)
		}

		// --- Check for failure conditions ---
		if failCount > 0 || (successCount > 0 && avgLatency > threshold) {
			fmt.Println(" FAILED!")
			fmt.Printf("    - Breaking Point: ~%d connections\n", conns)
			fmt.Printf("    - Failures: %d, Successes: %d\n", failCount, successCount)
			fmt.Printf("    - Average Latency: %s\n", avgLatency)
			fmt.Printf("    - Total Test Time: %s\n", totalTime)
			if len(statusCodes) > 1 {
				fmt.Printf("    - Status Codes: %v\n", statusCodes)
			}
			return // End test for this endpoint
		}

		// If we passed, print the status and continue to the next step
		fmt.Printf(" OK (Avg Latency: %s, Total Time: %s)\n", avgLatency, totalTime)

		// Small cooldown between load steps
		time.Sleep(2 * time.Second)
	}

	// If the loop completes without failing
	fmt.Printf("\n  SUCCESS: Endpoint '%s' handled all %d connections without failure.\n", name, max)
}
