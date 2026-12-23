package com.tomato.live.dispatch;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.*;

/**
 * Asynchronous dispatch queue backed by worker threads so order dispatch never blocks HTTP requests.
 */
@Component
public class DispatchQueue {

    private static final Logger log = LoggerFactory.getLogger(DispatchQueue.class);

    private final BlockingQueue<String> queue = new LinkedBlockingQueue<>();
    private final Set<String> pendingOrderIds = ConcurrentHashMap.newKeySet();
    private final DispatchService dispatchService;
    private final int workerThreads;
    private ExecutorService workerPool;
    private volatile boolean running = true;

    public DispatchQueue(DispatchService dispatchService,
                         @Value("${app.dispatch.worker-threads:4}") int workerThreads) {
        this.dispatchService = dispatchService;
        this.workerThreads = Math.max(1, workerThreads);
    }

    @PostConstruct
    public void startWorkers() {
        this.workerPool = Executors.newFixedThreadPool(workerThreads, r -> {
            Thread t = new Thread(r);
            t.setName("tomato-dispatch-" + t.getId());
            t.setDaemon(true);
            return t;
        });

        for (int i = 0; i < workerThreads; i++) {
            workerPool.submit(this::consumeLoop);
        }
        log.info("Started {} asynchronous dispatch worker threads", workerThreads);
    }

    public boolean enqueue(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return false;
        }
        if (pendingOrderIds.add(orderId)) {
            return queue.offer(orderId);
        }
        return false;
    }

    public int getQueueDepth() {
        return queue.size();
    }

    private void consumeLoop() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                String orderId = queue.take();
                pendingOrderIds.remove(orderId);
                try {
                    dispatchService.dispatchOrder(orderId);
                } catch (Exception ex) {
                    log.error("Dispatch error for order {}: {}", orderId, ex.getMessage(), ex);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        if (workerPool != null) {
            workerPool.shutdownNow();
        }
    }
}
