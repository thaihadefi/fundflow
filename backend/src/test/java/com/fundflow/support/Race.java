package com.fundflow.support;

import com.fundflow.common.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs tasks at the same moment and collects what each returned, or the name of the rule that refused it. */
public final class Race {

    private Race() {
    }

    public static List<String> run(List<Callable<String>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService threads = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<String>> futures = new ArrayList<>();
            for (Callable<String> task : tasks) {
                futures.add(threads.submit(() -> {
                    start.await();
                    try {
                        return task.call();
                    } catch (BusinessException e) {
                        return e.code().name();
                    }
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get()); // any other exception fails the test
            }
            return results;
        }
    }
}
