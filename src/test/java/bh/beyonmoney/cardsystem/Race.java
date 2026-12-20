package bh.beyonmoney.cardsystem;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Starts two actions at the same moment and returns both results in the order given. */
final class Race {

    private Race() {
    }

    static List<String> of(Callable<String> a, Callable<String> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<String> first = pool.submit(() -> { ready.countDown(); go.await(); return a.call(); });
            Future<String> second = pool.submit(() -> { ready.countDown(); go.await(); return b.call(); });
            ready.await();
            go.countDown();
            List<String> results = new ArrayList<>();
            results.add(first.get(30, TimeUnit.SECONDS));
            results.add(second.get(30, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
