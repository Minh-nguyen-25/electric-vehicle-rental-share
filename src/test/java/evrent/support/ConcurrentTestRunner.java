package evrent.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class ConcurrentTestRunner {

    private ConcurrentTestRunner() {
    }

    public static <T> List<TaskResult<T>> runConcurrently(int threadCount, Callable<T> task) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<TaskResult<T>>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    return new TaskResult<>(task.call(), null);
                } catch (Throwable ex) {
                    return new TaskResult<>(null, ex);
                }
            }));
        }

        ready.await(10, TimeUnit.SECONDS);
        start.countDown();

        List<TaskResult<T>> results = new ArrayList<>(threadCount);
        for (Future<TaskResult<T>> future : futures) {
            try {
                results.add(future.get(30, TimeUnit.SECONDS));
            } catch (Exception ex) {
                results.add(new TaskResult<>(null, ex));
            }
        }
        executor.shutdownNow();
        return results;
    }

    public record TaskResult<T>(T value, Throwable error) {
        public boolean isSuccess() {
            return error == null;
        }
    }
}
